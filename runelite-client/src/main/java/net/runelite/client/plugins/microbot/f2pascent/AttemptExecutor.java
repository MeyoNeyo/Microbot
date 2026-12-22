package net.runelite.client.plugins.microbot.f2pascent;

import java.util.Optional;
import java.util.function.BooleanSupplier;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.plugins.microbot.util.player.Rs2Player;
import net.runelite.client.plugins.microbot.util.walker.WalkerState;

/**
 * What every executor that acts in game itself shares: its status text, the count of actions in a
 * row that did not land (at most {@code maxFailedAttempts}, then the step is FAILED), and the walk to
 * a spot. After an action that did not land it reports {@link #missed()}, so the runner gives the
 * game a moment before the next try.
 */
abstract class AttemptExecutor implements StepExecutor {
    protected final Approach approach = new Approach();
    private final int maxFailedAttempts;
    private int failedAttempts;
    private boolean missed;
    private String status = "Not started";

    protected AttemptExecutor(int maxFailedAttempts) {
        this.maxFailedAttempts = maxFailedAttempts;
    }

    /** The action landed: the failure count starts again. */
    protected final Result working(String what) {
        failedAttempts = 0;
        return waiting(what);
    }

    /** Neither progress nor a failure (waiting for something to grow back): the failure count stays. */
    protected final Result waiting(String what) {
        missed = false;
        status = what;
        return Result.WORKING;
    }

    protected final Result done(String what) {
        failedAttempts = 0;
        missed = false;
        status = what;
        return Result.DONE;
    }

    /** Trying again cannot help. */
    protected final Result failed(String reason) {
        missed = false;
        status = reason;
        onGiveUp();
        return Result.FAILED;
    }

    protected final Result failedAttempt(String reason) {
        failedAttempts++;
        String counted = reason + " (" + failedAttempts + "/" + maxFailedAttempts + ")";
        if (failedAttempts >= maxFailedAttempts) {
            return failed(counted);
        }
        missed = true;
        status = counted;
        return Result.WORKING;
    }

    /** Cleans up before the step ends as FAILED, for example closes the bank. */
    protected void onGiveUp() {
    }

    /**
     * One tick of the walk to {@code spot}; empty once the player is within {@code within} tiles or
     * the walker says it arrived, so the caller goes on to its action.
     */
    protected final Optional<Result> walkTo(WorldPoint spot, int within, int arriveDistance, String what) {
        if (near(spot, within)) {
            return Optional.empty();
        }
        WalkerState walk = approach.step(spot, arriveDistance);
        if (walk == WalkerState.MOVING) {
            return Optional.of(working("Walking to " + what));
        }
        if (walk == WalkerState.ARRIVED) {
            return Optional.empty();
        }
        return Optional.of(failedAttempt("Could not get to " + what + " (" + walk + ")"));
    }

    /** As above, but the walk also ends once the target can be clicked from here. */
    protected final Optional<Result> walkTo(WorldPoint spot, int within, int arriveDistance, String what,
            BooleanSupplier clickable) {
        return near(spot, within) || clickable.getAsBoolean() ? Optional.empty()
                : walkTo(spot, within, arriveDistance, what);
    }

    /** What an executor this one uses for a part of its work reported; the part being DONE is not the end. */
    protected final Result part(String prefix, StepExecutor executor, Result result) {
        missed = executor.missed();
        status = prefix + executor.status();
        return result == Result.FAILED ? Result.FAILED : Result.WORKING;
    }

    protected static boolean near(WorldPoint spot, int within) {
        WorldPoint here = Rs2Player.getWorldLocation();
        return here != null && here.getPlane() == spot.getPlane() && here.distanceTo(spot) <= within;
    }

    @Override
    public boolean missed() {
        return missed;
    }

    @Override
    public void stop() {
        approach.reset();
    }

    @Override
    public String status() {
        return status;
    }
}
