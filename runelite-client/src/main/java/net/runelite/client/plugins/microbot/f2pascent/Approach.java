package net.runelite.client.plugins.microbot.f2pascent;

import lombok.extern.slf4j.Slf4j;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.plugins.microbot.util.player.Rs2Player;
import net.runelite.client.plugins.microbot.util.walker.Rs2Walker;
import net.runelite.client.plugins.microbot.util.walker.WalkerState;

/**
 * One executor's walk toward a spot, one {@link Rs2Walker#walkStep} every {@value #WALK_TICKS} ticks. walkStep issues no
 * click on a route it cannot drive (a door, stairs, a transport) yet keeps answering MOVING, so a
 * walk that has not got closer for about nine seconds ({@link #STALL_TICKS}) is handed to the blocking
 * {@link Rs2Walker#walkTo}, which can. Its answer becomes ARRIVED or UNREACHABLE; after a failed
 * hand-over every tick answers UNREACHABLE until the player gets closer, so the executor's own
 * failure count (which a MOVING tick resets) ends a walk that cannot be made.
 *
 * <p>The aggressive dark wizards in the stone circle south of Varrock are kept away from (run of
 * 2026-12-22: the walk from the clay mine to the redberries went straight through them). A walk
 * between two spots south of Varrock that would pass them goes by {@link #SOUTH_OF_WIZARDS}
 * first. Any other walk past them (through Varrock's south gate) waits out of their reach until
 * run energy is at {@value #RUN_ENERGY_TO_PASS}%, then runs through.
 */
@Slf4j
final class Approach {
    /** Path computation takes far less. */
    static final int STALL_TICKS = Ticks.in(9000);
    /** Each walkStep clicks the minimap: more often than once per game tick gains nothing. */
    static final int WALK_TICKS = Ticks.in(600);
    /** A walk logs where it is this often, so a test run shows a player that stands still. */
    static final int PROGRESS_TICKS = Ticks.in(20_000);
    /** The dark wizards' stone circle (the Quest Helper's Delrith spot). */
    static final WorldPoint DARK_WIZARDS = new WorldPoint(3227, 3370, 0);
    /** Tiles from the circle's centre within which they attack. */
    static final int WIZARD_REACH = 12;
    /** A walk that must pass them waits for run energy before it gets this close. */
    static final int WAIT_DISTANCE = 18;
    static final int RUN_ENERGY_TO_PASS = 50;
    /** Open ground well south of the circle, between the Champions' Guild and the Lumbridge road. */
    static final WorldPoint SOUTH_OF_WIZARDS = new WorldPoint(3227, 3343, 0);
    /** Both ends south of this line: the detour south serves the walk. */
    private static final int SOUTH_OF_VARROCK_Y = 3385;
    private static final int DETOUR_ARRIVE = 4;
    /** Farther apart than the surface map is wide: an island or cave, left only by a boat, ladder or teleport. */
    private static final int OTHER_MAP_DISTANCE = 1200;

    private WorldPoint target;
    private int closest = Integer.MAX_VALUE;
    private int stalledTicks;
    private boolean handOverFailed;
    /** Whether this walk already went by the detour south of the wizards. */
    private boolean detoured;
    /** walkStep calls on this walk; the first two (set the goal, first click) follow at once. */
    private int walkSteps;
    private int ticksToNextWalkStep;
    private int ticksUnderWay;
    private boolean savingEnergy;

    WalkerState step(WorldPoint spot, int distance) {
        if (!spot.equals(target)) {
            restart(spot);
        }
        WorldPoint here = Rs2Player.getWorldLocation();
        if (++ticksUnderWay % PROGRESS_TICKS == 0) {
            log.info(F2paLog.format("walk", "at", here, "target", spot, "energy", Rs2Player.getRunEnergy(),
                    "savingEnergy", savingEnergy));
        }
        savingEnergy = false;
        if (here != null && passesWizards(here, spot)) {
            if (!detoured && here.getY() < SOUTH_OF_VARROCK_Y && spot.getY() < SOUTH_OF_VARROCK_Y
                    && here.distanceTo(DARK_WIZARDS) > WIZARD_REACH) {
                if (here.distanceTo(SOUTH_OF_WIZARDS) <= DETOUR_ARRIVE) {
                    detoured = true;
                } else {
                    WalkerState leg = walkStep(SOUTH_OF_WIZARDS, DETOUR_ARRIVE, here);
                    if (leg == WalkerState.ARRIVED) {
                        detoured = true;
                    } else if (leg == WalkerState.MOVING) {
                        return WalkerState.MOVING;
                    } else {
                        log.info(F2paLog.format("walk", "detour", "unreachable", "target", spot, "from", here));
                        detoured = true;
                    }
                }
            }
            if (passesWizards(here, spot) && !readyToPassWizards(here)) {
                savingEnergy = true;
                return WalkerState.MOVING;
            }
        }
        WalkerState walk = walkStep(spot, distance, here);
        if (walk != WalkerState.MOVING) {
            restart(spot);
            return walk;
        }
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
        // From another map walkStep cannot get here, so there is nothing to wait for.
        boolean otherMap = here != null && Math.abs(here.getY() - spot.getY()) > OTHER_MAP_DISTANCE;
        if (++stalledTicks < STALL_TICKS && !otherMap) {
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

    /** Within arriving distance every tick asks, so an arrival is seen at once. */
    private WalkerState walkStep(WorldPoint spot, int distance, WorldPoint here) {
        boolean close = here != null && here.getPlane() == spot.getPlane() && here.distanceTo(spot) <= distance;
        if (!close && ticksToNextWalkStep > 0) {
            ticksToNextWalkStep--;
            return WalkerState.MOVING;
        }
        ticksToNextWalkStep = walkSteps++ == 0 ? 0 : WALK_TICKS - 1;
        return Rs2Walker.walkStep(spot, distance);
    }

    /**
     * Whether the way from {@code here} to {@code spot} comes within reach of the wizards: the
     * straight line between them passes the circle, or one end is in it. The walker's path is not
     * straight, so this is a guide, not a guarantee.
     */
    static boolean passesWizards(WorldPoint here, WorldPoint spot) {
        if (here.getPlane() != DARK_WIZARDS.getPlane() || spot.getPlane() != DARK_WIZARDS.getPlane()) {
            return false;
        }
        double ax = here.getX();
        double ay = here.getY();
        double dx = spot.getX() - ax;
        double dy = spot.getY() - ay;
        double length = dx * dx + dy * dy;
        double t = length == 0 ? 0 : ((DARK_WIZARDS.getX() - ax) * dx + (DARK_WIZARDS.getY() - ay) * dy) / length;
        t = Math.max(0, Math.min(1, t));
        double nx = ax + t * dx - DARK_WIZARDS.getX();
        double ny = ay + t * dy - DARK_WIZARDS.getY();
        return Math.sqrt(nx * nx + ny * ny) <= WIZARD_REACH;
    }

    /**
     * Out of their reach but close: wait until run energy reaches {@value #RUN_ENERGY_TO_PASS}%,
     * then turn run on and go. Further away, or already among them, the walk goes on (running if it can).
     */
    private boolean readyToPassWizards(WorldPoint here) {
        int distance = here.distanceTo(DARK_WIZARDS);
        boolean running = Rs2Player.isRunEnabled();
        if (distance > WAIT_DISTANCE) {
            return true;
        }
        int energy = Rs2Player.getRunEnergy();
        if (distance > WIZARD_REACH && energy < RUN_ENERGY_TO_PASS) {
            log.debug("waiting for run energy {} before the dark wizards", energy);
            return false;
        }
        if (!running && energy > 0) {
            Rs2Player.toggleRunEnergy(true);
        }
        return true;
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
        detoured = false;
        walkSteps = 0;
        ticksToNextWalkStep = 0;
        ticksUnderWay = 0;
        savingEnergy = false;
    }
}
