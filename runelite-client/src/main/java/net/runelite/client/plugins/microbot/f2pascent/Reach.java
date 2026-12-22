package net.runelite.client.plugins.microbot.f2pascent;

import net.runelite.api.coords.WorldPoint;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.api.npc.models.Rs2NpcModel;
import net.runelite.client.plugins.microbot.api.tileobject.models.Rs2TileObjectModel;
import net.runelite.client.plugins.microbot.util.tile.Rs2Tile;

/**
 * Whether an object or NPC can be clicked from where the player stands, so a walk ends as soon as
 * the game would take the player the rest of the way itself. A shut door or a wall in between
 * answers no: the walk goes on and the full walker opens the way.
 */
final class Reach {
    /** From this close an object is clicked instead of walked up to. */
    static final int CLICK_DISTANCE = 10;
    /** Shorter for shops: opening one waits a fixed time, which must cover the walk to the counter. */
    static final int SHOP_DISTANCE = 7;
    /** How far from its known spot an object or NPC may be. */
    static final int SPOT_RADIUS = 5;
    /** Covers the walk over {@link #CLICK_DISTANCE} tiles and the action after it. */
    static final int CLICK_TIMEOUT_MS = 9000;

    private Reach() {
    }

    static boolean object(WorldPoint spot, int... ids) {
        return AttemptExecutor.near(spot, CLICK_DISTANCE)
                && reachable(Microbot.getRs2TileObjectCache().query().withIds(ids).within(spot, SPOT_RADIUS)
                        .nearestOnClientThread());
    }

    static boolean object(WorldPoint spot, String name) {
        return AttemptExecutor.near(spot, CLICK_DISTANCE)
                && reachable(Microbot.getRs2TileObjectCache().query().withName(name).within(spot, SPOT_RADIUS)
                        .nearestOnClientThread());
    }

    /**
     * Reads the wall edge between the object and the tiles beside it. Rs2TileObjectModel.isReachable()
     * does not: it accepts a reachable tile beside the object even across a wall (the castle corridor
     * below the spinning wheel).
     */
    static boolean reachable(Rs2TileObjectModel object) {
        return object != null && Rs2Tile.isTileObjectReachable(object.getTileObject());
    }

    /** A shopkeeper in sight; over a counter counts, since the game trades across it. */
    static boolean shopkeeper(WorldPoint shop, String name) {
        if (!AttemptExecutor.near(shop, SHOP_DISTANCE)) {
            return false;
        }
        Rs2NpcModel keeper = Microbot.getRs2NpcCache().query().withNameContains(name).within(shop, SPOT_RADIUS)
                .nearestOnClientThread();
        return keeper != null && keeper.hasLineOfSight();
    }
}
