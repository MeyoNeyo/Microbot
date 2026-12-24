package net.runelite.client.plugins.microbot.f2pascent;

import static net.runelite.client.plugins.microbot.util.Global.sleepUntil;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.LongSupplier;
import lombok.Value;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.api.tileobject.Rs2TileObjectQueryable;
import net.runelite.client.plugins.microbot.api.tileobject.models.Rs2TileObjectModel;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import net.runelite.client.plugins.microbot.util.player.Rs2Player;
import net.runelite.client.plugins.microbot.util.tile.Rs2Tile;
import net.runelite.client.plugins.microbot.util.security.LoginManager;
import net.runelite.client.plugins.microbot.util.walker.Rs2Walker;

/**
 * Gathers an item until the inventory holds {@code quantity} of it, one game action per call:
 * walk to the spot, then interact with the nearest source there (shear a sheep, pick an onion,
 * search a cupboard, take a ground spawn). An action counts only when the item count is seen to
 * go up; one whose object goes first (another player mined it) is
 * left for the next at once, and one the player is still seen working on (a low Mining level takes
 * several swings) is waited for without another click, which would start the swing over. {@value #MAX_FAILED_ATTEMPTS} actions in a row without that end the step as FAILED. A spot
 * picked clean is waited on briefly, then left for another F2P world (at most {@value #MAX_HOPS}
 * hops), and only then waited on until the respawn patience runs out.
 */
public class GatherExecutor extends AttemptExecutor {
    static final int MAX_FAILED_ATTEMPTS = 5;
    static final int ARRIVE_DISTANCE = 6;
    /** How close to the spot the full walker takes the player when a shut gate or door is in the way. */
    static final int THROUGH_GATE_DISTANCE = 2;
    /** How far from the spot a source may be. */
    static final int SEARCH_RADIUS = 15;
    private static final int GAIN_TIMEOUT_MS = 6000;
    private static final int LAST_ITEM_MS = 700;
    /** An animation this recent means the player is still at the source: longer than the gap between swings. */
    static final int AT_WORK_MS = 1800;
    /** One source takes far less, also at level 1; longer means the animation says nothing. */
    static final long MAX_ONE_SOURCE_MS = 90_000;
    /** Another player taking the rock is no failure of ours, but many in a row are not normal. */
    static final int MAX_LOST_SOURCES = 20;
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
    private static Optional<Integer> otherF2pWorld() {
        int current = Microbot.getClient().getWorld();
        for (int draw = 0; draw < 5; draw++) {
            int world = LoginManager.getRandomWorld(false);
            if (world != current) {
                return Optional.of(world);
            }
        }
        return Optional.empty();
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

    @Value
    private static class Clicked {
        WorldPoint at;
        String action;
    }

    private final WorldPoint spot;
    private final Source source;
    private final int itemId;
    private final int quantity;
    private final String itemName;
    private final LongSupplier clock;
    private final WorldHopper hopper;
    private int hops;
    /** The object clicked last; null when none was (NPCs, ground items). */
    private Clicked clicked;
    /** The last call left the player working on {@link #clicked}. */
    private boolean atWork;
    private long clickedAt;
    private int heldAtClick;
    /** Sources that went without giving the item, since the last one that did. */
    private int lostSources;
    /** When the spot was first seen without a source to use; 0 while sources are there. */
    private long emptySince;

    public GatherExecutor(WorldPoint spot, Source source, int itemId, int quantity, String itemName) {
        this(spot, source, itemId, quantity, itemName, System::currentTimeMillis, F2P_HOPPER);
    }

    GatherExecutor(WorldPoint spot, Source source, int itemId, int quantity, String itemName, LongSupplier clock,
            WorldHopper hopper) {
        super(MAX_FAILED_ATTEMPTS);
        this.clock = clock;
        this.hopper = hopper;
        this.spot = spot;
        this.source = source;
        this.itemId = itemId;
        this.quantity = quantity;
        this.itemName = itemName;
    }

    @Override
    public void stop() {
        super.stop();
        atWork = false;
    }

    @Override
    public Result execute(Step step) {
        boolean goingOn = atWork;
        atWork = false;
        int before = Rs2Inventory.count(itemId);
        if (before >= quantity) {
            return done("Have " + before + " " + itemName);
        }
        if (Rs2Inventory.isFull()) {
            return failed("Inventory full before " + quantity + " " + itemName);
        }
        Optional<Result> walk = walkTo(spot, SEARCH_RADIUS, ARRIVE_DISTANCE, "the " + itemName);
        if (walk.isPresent()) {
            return walk.get();
        }
        if (!near(spot, SEARCH_RADIUS)) {
            // The walker says it arrived, yet the spot is still away (another floor, say).
            return failedAttempt("Could not get to the " + itemName + " (ARRIVED)");
        }
        if (!Rs2Tile.isTileReachable(spot)) {
            // Near, but a shut gate or door is in the way: a click on a source behind it goes
            // nowhere, so the full walker, which opens gates, takes the player in first.
            if (!Rs2Walker.walkTo(spot, THROUGH_GATE_DISTANCE)) {
                return failedAttempt("Could not get past the gate to the " + itemName);
            }
        }
        if (!goingOn) {
            clicked = null;
            clickedAt = clock.getAsLong();
            heldAtClick = before;
        }
        if (!goingOn && !interact()) {
            // Picked clean (onions, berries) or every sheep sheared: they grow back in time.
            long now = clock.getAsLong();
            if (emptySince == 0) {
                emptySince = now;
            }
            long waited = now - emptySince;
            if (waited >= HOP_AFTER_MS && hops < MAX_HOPS && hopper.hop()) {
                hops++;
                emptySince = 0;
                return waiting("No " + describe() + " left here, hopping world (" + hops + "/" + MAX_HOPS + ")");
            }
            if (waited >= RESPAWN_PATIENCE_MS) {
                return failed("No " + describe() + " near the spot for " + waited / 1000 + " s");
            }
            return waiting("Waiting for a " + describe() + " to grow back (" + waited / 1000 + " s)");
        }
        emptySince = 0;
        BooleanSupplier gained = () -> Rs2Inventory.count(itemId) > heldAtClick;
        sleepUntil(() -> gained.getAsBoolean() || spent(), GAIN_TIMEOUT_MS);
        // The source goes as the item comes, so a spent one gets a moment more.
        if (!sleepUntil(gained, LAST_ITEM_MS)) {
            if (spent() && ++lostSources < MAX_LOST_SOURCES) {
                return waiting("The " + describe() + " was used up or changed, on to the next");
            }
            if (clicked != null && !spent() && Rs2Player.isAnimating(AT_WORK_MS)
                    && clock.getAsLong() - clickedAt < MAX_ONE_SOURCE_MS) {
                atWork = true;
                return waiting("Still working on the " + describe());
            }
            return failedAttempt("Got no " + itemName + " from the " + describe());
        }
        lostSources = 0;
        return working(itemName + " " + Rs2Inventory.count(itemId) + (quantity == Integer.MAX_VALUE ? "" : "/" + quantity));
    }

    /** Whether the clicked object no longer offers what it was clicked for: mined out, picked, or opened. */
    private boolean spent() {
        Clicked last = clicked;
        return last != null && Microbot.getRs2TileObjectCache().query()
                .where(object -> last.at.equals(object.getWorldLocation()))
                .withName(source.getName())
                .where(object -> source.getIds().isEmpty() || source.getIds().contains(object.getId()))
                .withAction(last.action)
                .firstOnClientThread() == null;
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
                Rs2TileObjectModel object = objects(action).nearestReachableOnClientThread();
                if (object == null) {
                    return objects(action).interact(action);
                }
                clicked = new Clicked(object.getWorldLocation(), action);
                return object.click(action);
            case GROUND_ITEM:
                return Microbot.getRs2TileItemCache().query()
                        .withId(itemId)
                        .within(spot, SEARCH_RADIUS)
                        .interact(action);
            default:
                return false;
        }
    }

    private Rs2TileObjectQueryable objects(String action) {
        return Microbot.getRs2TileObjectCache().query()
                .withName(source.getName())
                .where(object -> source.getIds().isEmpty() || source.getIds().contains(object.getId()))
                .withAction(action)
                .within(spot, SEARCH_RADIUS);
    }

    private String describe() {
        return source.getKind() == Source.Kind.GROUND_ITEM ? itemName + " spawn" : source.getName();
    }
}
