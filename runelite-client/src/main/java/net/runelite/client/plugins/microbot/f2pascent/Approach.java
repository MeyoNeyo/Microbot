package net.runelite.client.plugins.microbot.f2pascent;

import lombok.extern.slf4j.Slf4j;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.plugins.microbot.util.player.Rs2Player;
import net.runelite.client.plugins.microbot.util.walker.Rs2Walker;
import net.runelite.client.plugins.microbot.util.walker.WalkerState;

/**
 * One executor's walk toward a spot, one {@link Rs2Walker#walkStep} per tick. walkStep issues no
 * click on a route it cannot drive (a door, stairs, a transport) yet keeps answering MOVING, so a
 * walk that has not got closer for {@value #STALL_TICKS} ticks is handed to the blocking
 * {@link Rs2Walker#walkTo}, which can. Its answer becomes ARRIVED or UNREACHABLE; after a failed
 * hand-over every tick answers UNREACHABLE until the player gets closer, so the executor's own
 * failure count (which a MOVING tick resets) ends a walk that cannot be made.
 */
@Slf4j
final class Approach {
    /** About nine seconds at the runner's 600 ms tick; path computation takes far less. */
    static final int STALL_TICKS = 15;

    private WorldPoint target;
    private int closest = Integer.MAX_VALUE;
    private int stalledTicks;
    private boolean handOverFailed;

    WalkerState step(WorldPoint spot, int distance) {
        if (!spot.equals(target)) {
            restart(spot);
        }
        WalkerState walk = Rs2Walker.walkStep(spot, distance);
        if (walk != WalkerState.MOVING) {
            restart(spot);
            return walk;
        }
        WorldPoint here = Rs2Player.getWorldLocation();
        int away = here == null || here.getPlane() != spot.getPlane() ? Integer.MAX_VALUE : here.distanceTo(spot);
        if (away < closest) {
            closest = away;
            stalledTicks = 0;
            handOverFailed = false;
            return WalkerState.MOVING;
        }
        if (handOverFailed) {
            return WalkerState.UNREACHABLE;
        }
        if (++stalledTicks < STALL_TICKS) {
            return WalkerState.MOVING;
        }
        stalledTicks = 0;
        boolean arrived = Rs2Walker.walkTo(spot, distance);
        log.info(F2paLog.format("walk", "fallback", "walkTo", "target", spot, "from", here, "arrived", arrived));
        if (arrived) {
            restart(spot);
            return WalkerState.ARRIVED;
        }
        handOverFailed = true;
        return WalkerState.UNREACHABLE;
    }

    /** Forgets the walk, so a step that becomes current again starts it fresh. */
    void reset() {
        restart(null);
    }

    private void restart(WorldPoint spot) {
        target = spot;
        closest = Integer.MAX_VALUE;
        stalledTicks = 0;
        handOverFailed = false;
    }
}
