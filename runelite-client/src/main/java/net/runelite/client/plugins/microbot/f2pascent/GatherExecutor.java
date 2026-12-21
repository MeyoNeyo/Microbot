package net.runelite.client.plugins.microbot.f2pascent;

import static net.runelite.client.plugins.microbot.util.Global.sleepUntil;

import java.util.List;
import java.util.Set;
import java.util.function.LongSupplier;
import lombok.Value;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import net.runelite.client.plugins.microbot.util.player.Rs2Player;
import net.runelite.client.plugins.microbot.util.tile.Rs2Tile;
import net.runelite.client.plugins.microbot.util.security.LoginManager;
import net.runelite.client.plugins.microbot.util.walker.Rs2Walker;
import net.runelite.client.plugins.microbot.util.walker.WalkerState;

/**
 * Gathers an item until the inventory holds {@code quantity} of it, one game action per call:
 * walk to the spot, then interact with the nearest source there (shear a sheep, pick an onion,
 * search a cupboard, take a ground spawn). An action counts only when the item count is seen to
 * go up; {@value #MAX_FAILED_ATTEMPTS} actions in a row without that end the step as FAILED. A spot
 * picked clean is waited on briefly, then left for another F2P world (at most {@value #MAX_HOPS}
 * hops), and only then waited on until the respawn patience runs out.
 */
public class GatherExecutor implements StepExecutor {
    private final Approach approach = new Approach();
    static final int MAX_FAILED_ATTEMPTS = 5;
    static final int ARRIVE_DISTANCE = 6;
    /** How close to the spot the full walker takes the player when a shut gate or door is in the way. */
    static final int THROUGH_GATE_DISTANCE = 2;
    /** How far from the spot a source may be. */
    static final int SEARCH_RADIUS = 15;
    private static final int GAIN_TIMEOUT_MS = 6000;
    /** How long to wait for picked onions, berries or sheared sheep to grow back. */
    static final long RESPAWN_PATIENCE_MS = 90_000;
    /** An empty spot is waited on this long, then the account hops: another world's spot is full. */
    static final long HOP_AFTER_MS = 10_000;
    static final int MAX_HOPS = 3;

    /** Starts a hop to another free-to-play world; true if the hop began. */
    @FunctionalInterface
    interface WorldHopper {
        boolean hop();
    }

    /** A random F2P world the account may use (no PvP, high-risk, skill-total or members worlds). */
    static final WorldHopper F2P_HOPPER = () -> otherF2pWorld().map(Microbot::hopToWorld).orElse(false);

    /** A few draws so a pick of the current world (a hop that would do nothing) is drawn again. */
    private static java.util.Optional<Integer> otherF2pWorld() {
        int current = Microbot.getClient().getWorld();
        for (int draw = 0; draw < 5; draw++) {
            int world = LoginManager.getRandomWorld(false);
            if (world != current) {
                return java.util.Optional.of(world);
            }
        }
        return java.util.Optional.empty();
    }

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
        /** NPC or object ids to accept (unsheared sheep, bushes with berries left); empty accepts any id. */
        Set<Integer> ids;
        List<String> actions;

        public static Source npc(String name, Set<Integer> ids, String action) {
            return new Source(Kind.NPC, name, ids, List.of(action));
        }

        /** Actions in order of preference, for example "Search" before "Open" on a cupboard. */
        public static Source object(String name, String... actions) {
            return new Source(Kind.OBJECT, name, Set.of(), List.of(actions));
        }

        /** Objects of these ids only, for a source whose spent form keeps its name and action. */
        public static Source object(String name, Set<Integer> ids, String... actions) {
            return new Source(Kind.OBJECT, name, Set.copyOf(ids), List.of(actions));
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
    private final LongSupplier clock;
    private final WorldHopper hopper;
    private int hops;
    private int failedAttempts;
    /** When the spot was first seen without a source to use; 0 while sources are there. */
    private long emptySince;
    private String status = "Not started";

    public GatherExecutor(WorldPoint spot, Source source, int itemId, int quantity, String itemName) {
        this(spot, source, itemId, quantity, itemName, System::currentTimeMillis, F2P_HOPPER);
    }

    GatherExecutor(WorldPoint spot, Source source, int itemId, int quantity, String itemName, LongSupplier clock,
            WorldHopper hopper) {
        this.clock = clock;
        this.hopper = hopper;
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
            WalkerState walk = approach.step(spot, ARRIVE_DISTANCE);
            if (walk == WalkerState.MOVING) {
                failedAttempts = 0;
                status = "Walking to the " + itemName;
                return Result.WORKING;
            }
            // ARRIVED while still away from the spot (another floor, say) counts as a failure too.
            return failedAttempt("Could not get to the " + itemName + " (" + walk + ")");
        }
        if (!Rs2Tile.isTileReachable(spot)) {
            // Near, but a shut gate or door is in the way: a click on a source behind it goes
            // nowhere, so the full walker, which opens gates, takes the player in first.
            if (!Rs2Walker.walkTo(spot, THROUGH_GATE_DISTANCE)) {
                return failedAttempt("Could not get past the gate to the " + itemName);
            }
        }
        if (!interact()) {
            // Picked clean (onions, berries) or every sheep sheared: they grow back in time.
            long now = clock.getAsLong();
            if (emptySince == 0) {
                emptySince = now;
            }
            long waited = now - emptySince;
            if (waited >= HOP_AFTER_MS && hops < MAX_HOPS && hopper.hop()) {
                hops++;
                emptySince = 0;
                status = "No " + describe() + " left here, hopping world (" + hops + "/" + MAX_HOPS + ")";
                return Result.WORKING;
            }
            if (waited >= RESPAWN_PATIENCE_MS) {
                status = "No " + describe() + " near the spot for " + waited / 1000 + " s";
                return Result.FAILED;
            }
            status = "Waiting for a " + describe() + " to grow back (" + waited / 1000 + " s)";
            return Result.WORKING;
        }
        emptySince = 0;
        if (!sleepUntil(() -> Rs2Inventory.count(itemId) > before, GAIN_TIMEOUT_MS)) {
            return failedAttempt("Got no " + itemName + " from the " + describe());
        }
        failedAttempts = 0;
        status = itemName + " " + Rs2Inventory.count(itemId) + "/" + quantity;
        return Result.WORKING;
    }

    @Override
    public void stop() {
        approach.reset();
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
                        .where(object -> source.getIds().isEmpty() || source.getIds().contains(object.getId()))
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
