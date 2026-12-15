package net.runelite.client.plugins.microbot.f2pascent;

import static net.runelite.client.plugins.microbot.util.Global.sleepUntil;

import java.util.List;
import java.util.Set;
import lombok.Value;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import net.runelite.client.plugins.microbot.util.player.Rs2Player;
import net.runelite.client.plugins.microbot.util.walker.Rs2Walker;
import net.runelite.client.plugins.microbot.util.walker.WalkerState;

/**
 * Gathers an item until the inventory holds {@code quantity} of it, one game action per call:
 * walk to the spot, then interact with the nearest source there (shear a sheep, pick an onion,
 * search a cupboard, take a ground spawn). An action counts only when the item count is seen to
 * go up; {@value #MAX_FAILED_ATTEMPTS} actions in a row without that end the step as FAILED.
 */
public class GatherExecutor implements StepExecutor {
    static final int MAX_FAILED_ATTEMPTS = 5;
    static final int ARRIVE_DISTANCE = 6;
    /** How far from the spot a source may be. */
    static final int SEARCH_RADIUS = 15;
    private static final int GAIN_TIMEOUT_MS = 6000;

    /** Where an item comes from. Actions are tried in order; the first the source offers is used. */
    @Value
    public static class Source {
        enum Kind {
            NPC,
            OBJECT,
            GROUND_ITEM
        }

        Kind kind;
        /** NPC or object name; unused for ground items. */
        String name;
        /** NPC ids to accept (for example unsheared sheep only); empty accepts any id. */
        Set<Integer> ids;
        List<String> actions;

        public static Source npc(String name, Set<Integer> ids, String action) {
            return new Source(Kind.NPC, name, ids, List.of(action));
        }

        /** Actions in order of preference, for example "Search" before "Open" on a cupboard. */
        public static Source object(String name, String... actions) {
            return new Source(Kind.OBJECT, name, Set.of(), List.of(actions));
        }

        public static Source groundItem() {
            return new Source(Kind.GROUND_ITEM, null, Set.of(), List.of("Take"));
        }
    }

    private final WorldPoint spot;
    private final Source source;
    private final int itemId;
    private final int quantity;
    private final String itemName;
    private int failedAttempts;
    private String status = "Not started";

    public GatherExecutor(WorldPoint spot, Source source, int itemId, int quantity, String itemName) {
        this.spot = spot;
        this.source = source;
        this.itemId = itemId;
        this.quantity = quantity;
        this.itemName = itemName;
    }

    @Override
    public Result execute(Step step) {
        int before = Rs2Inventory.count(itemId);
        if (before >= quantity) {
            failedAttempts = 0;
            status = "Have " + before + " " + itemName;
            return Result.DONE;
        }
        if (Rs2Inventory.isFull()) {
            status = "Inventory full before " + quantity + " " + itemName;
            return Result.FAILED;
        }
        WorldPoint here = Rs2Player.getWorldLocation();
        if (here == null || here.getPlane() != spot.getPlane() || here.distanceTo(spot) > SEARCH_RADIUS) {
            WalkerState walk = Rs2Walker.walkStep(spot, ARRIVE_DISTANCE);
            if (walk == WalkerState.MOVING) {
                failedAttempts = 0;
                status = "Walking to the " + itemName;
                return Result.WORKING;
            }
            // ARRIVED while still away from the spot (another floor, say) counts as a failure too.
            return failedAttempt("Could not get to the " + itemName + " (" + walk + ")");
        }
        if (!interact()) {
            return failedAttempt("No " + describe() + " to use near the spot");
        }
        if (!sleepUntil(() -> Rs2Inventory.count(itemId) > before, GAIN_TIMEOUT_MS)) {
            return failedAttempt("Got no " + itemName + " from the " + describe());
        }
        failedAttempts = 0;
        status = itemName + " " + Rs2Inventory.count(itemId) + "/" + quantity;
        return Result.WORKING;
    }

    @Override
    public String status() {
        return status;
    }

    private boolean interact() {
        for (String action : source.getActions()) {
            if (interact(action)) {
                return true;
            }
        }
        return false;
    }

    private boolean interact(String action) {
        switch (source.getKind()) {
            case NPC:
                return Microbot.getRs2NpcCache().query()
                        .withName(source.getName())
                        .where(npc -> source.getIds().isEmpty() || source.getIds().contains(npc.getId()))
                        .within(spot, SEARCH_RADIUS)
                        .interact(action);
            case OBJECT:
                return Microbot.getRs2TileObjectCache().query()
                        .withName(source.getName())
                        .withAction(action)
                        .within(spot, SEARCH_RADIUS)
                        .interact(action);
            case GROUND_ITEM:
                return Microbot.getRs2TileItemCache().query()
                        .withId(itemId)
                        .within(spot, SEARCH_RADIUS)
                        .interact(action);
            default:
                return false;
        }
    }

    private String describe() {
        return source.getKind() == Source.Kind.GROUND_ITEM ? itemName + " spawn" : source.getName();
    }

    private Result failedAttempt(String reason) {
        failedAttempts++;
        status = reason + " (" + failedAttempts + "/" + MAX_FAILED_ATTEMPTS + ")";
        return failedAttempts < MAX_FAILED_ATTEMPTS ? Result.WORKING : Result.FAILED;
    }
}
