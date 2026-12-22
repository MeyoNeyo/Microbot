package net.runelite.client.plugins.microbot.f2pascent;

import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.LongSupplier;
import lombok.Getter;

/**
 * One game action that was clicked and whose outcome is watched, instead of waited out: it is
 * {@link State#BUSY} until the game shows that it {@link State#LANDED} or that there is nothing left
 * to land on ({@link State#GONE}, someone else was first). The time limit is only the safety net for
 * an action the game shows nothing of.
 */
final class PendingAction {
    enum State {
        BUSY,
        LANDED,
        GONE,
        TIMED_OUT
    }

    /** An item leaves the ground a moment before it shows in the inventory: only then is it really gone. */
    static final long GONE_HOLDS_MS = 150;

    /** Status while busy ("Picking up the bones"). */
    @Getter
    private final String doing;
    /** What to log and to report when it did not land ("pick up the bones"). */
    @Getter
    private final String goal;
    private final BooleanSupplier landed;
    private final BooleanSupplier gone;
    private final long timeoutMs;
    private final LongSupplier nanos;
    private final long startedAt;
    private long clickedAt;
    private boolean seenGone;
    private long goneSince;

    /** Made before the click, so {@link #tookMs()} counts the click too; the time limit starts after it. */
    PendingAction(String doing, String goal, BooleanSupplier landed, BooleanSupplier gone, long timeoutMs,
            LongSupplier nanos) {
        this.doing = doing;
        this.goal = goal;
        this.landed = landed;
        this.gone = gone;
        this.timeoutMs = timeoutMs;
        this.nanos = nanos;
        this.startedAt = nanos.getAsLong();
        this.clickedAt = startedAt;
    }

    void clicked() {
        clickedAt = nanos.getAsLong();
    }

    State poll() {
        if (landed.getAsBoolean()) {
            return State.LANDED;
        }
        long now = nanos.getAsLong();
        if (!gone.getAsBoolean()) {
            seenGone = false;
        } else if (!seenGone) {
            seenGone = true;
            goneSince = now;
        } else if (now - goneSince >= TimeUnit.MILLISECONDS.toNanos(GONE_HOLDS_MS)) {
            return State.GONE;
        }
        return now - clickedAt >= TimeUnit.MILLISECONDS.toNanos(timeoutMs) ? State.TIMED_OUT : State.BUSY;
    }

    long clickMs() {
        return TimeUnit.NANOSECONDS.toMillis(clickedAt - startedAt);
    }

    long tookMs() {
        return TimeUnit.NANOSECONDS.toMillis(nanos.getAsLong() - startedAt);
    }
}
