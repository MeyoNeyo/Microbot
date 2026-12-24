package net.runelite.client.plugins.microbot.f2pascent;

import java.util.Optional;
import java.util.function.BooleanSupplier;
import java.util.function.LongSupplier;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.plugins.microbot.util.player.Rs2Player;
import net.runelite.client.plugins.microbot.util.walker.WalkerState;

/**
 * What every executor that acts in game itself shares: its status text, the count of actions in a
 * row that did not land (at most {@code maxFailedAttempts}, then the step is FAILED), and the walk to
 * a spot. After an action that did not land it reports {@link #missed()}, so the runner gives the
 * game a moment before the next try. An action is either waited for within its call, or handed to
 * {@link #begin} and watched with {@link #settle}, so the next one follows as soon as it lands.
 */
@Slf4j
abstract class AttemptExecutor implements StepExecutor {
    protected final Approach approach = new Approach();
    private final int maxFailedAttempts;
    private int failedAttempts;
    private boolean missed;
    private String status = "Not started";
    private final LongSupplier nanos;
    /** Clicked, its outcome not seen yet. */
    private PendingAction pending;
    /** Where the last tick of a walk found the player. */
    private WorldPoint walkedFrom;

    protected AttemptExecutor(int maxFailedAttempts) {
        this(maxFailedAttempts, System::nanoTime);
    }

    protected AttemptExecutor(int maxFailedAttempts, LongSupplier nanos) {
        this.maxFailedAttempts = maxFailedAttempts;
        this.nanos = nanos;
    }

    protected final long now() {
        return nanos.getAsLong();
    }

    /**
     * Clicks, and leaves the outcome to {@link #settle}: {@code landed} is seen in game, or the target
     * is {@code gone} before it could. {@code doing} is the status meanwhile, {@code goal} names it.
     */
    protected final Result begin(String doing, String goal, BooleanSupplier click, BooleanSupplier landed,
            BooleanSupplier gone, long timeoutMs) {
        return clickAndWatch(doing, goal, click, landed, gone, timeoutMs) ? waiting(doing)
                : failedAttempt("Could not " + goal);
    }

    /** As {@link #begin}, but leaves it to the caller what a click that was not possible means. */
    protected final boolean clickAndWatch(String doing, String goal, BooleanSupplier click, BooleanSupplier landed,
            BooleanSupplier gone, long timeoutMs) {
        PendingAction action = new PendingAction(doing, goal, landed, gone, timeoutMs, nanos);
        if (!click.getAsBoolean()) {
            return false;
        }
        action.clicked();
        pending = action;
        return true;
    }

    /**
     * Looks at the action under way. Empty when there is none (any more), so the caller goes on to the
     * next one in the same tick; an action whose target was gone is no failure.
     */
    protected final Optional<Result> settle() {
        if (pending == null) {
            return Optional.empty();
        }
        PendingAction action = pending;
        PendingAction.State state = action.poll();
        if (state == PendingAction.State.BUSY) {
            return Optional.of(waiting(action.getDoing()));
        }
        pending = null;
        log.info(F2paLog.format("action", "what", action.getGoal(), "result", state,
                "clickMs", action.clickMs(), "tookMs", action.tookMs()));
        if (state == PendingAction.State.TIMED_OUT) {
            return Optional.of(failedAttempt("Could not " + action.getGoal()));
        }
        if (state == PendingAction.State.LANDED) {
            failedAttempts = 0;
        }
        return Optional.empty();
    }

    @Override
    public boolean busy() {
        return pending != null;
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
            return Optional.of(walking(what));
        }
        if (walk == WalkerState.ARRIVED) {
            return Optional.empty();
        }
        return Optional.of(failedAttempt("Could not get to " + what + " (" + walk + ")"));
    }

    /**
     * A walk under way. Only a step made is progress: a walk that is refused again and again also
     * answers MOVING in between (run of 2026-12-24), so standing still keeps the failure count.
     */
    protected final Result walking(String what) {
        WorldPoint here = Rs2Player.getWorldLocation();
        boolean moved = walkedFrom != null && !walkedFrom.equals(here);
        walkedFrom = here;
        return moved ? working("Walking to " + what) : waiting("Walking to " + what);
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
        pending = null;
        walkedFrom = null;
        approach.reset();
    }

    @Override
    public String status() {
        return status;
    }
}
