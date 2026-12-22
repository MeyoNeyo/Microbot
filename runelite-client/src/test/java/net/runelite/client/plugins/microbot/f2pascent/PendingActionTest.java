package net.runelite.client.plugins.microbot.f2pascent;

import static org.junit.Assert.assertEquals;

import java.util.concurrent.TimeUnit;
import org.junit.Test;

public class PendingActionTest {
    private long nanos;
    private boolean landed;
    private boolean gone;
    private final PendingAction action = new PendingAction("Picking up the bones", "pick up the bones",
            () -> landed, () -> gone, 3000, () -> nanos);

    private PendingAction.State after(long ms) {
        nanos += TimeUnit.MILLISECONDS.toNanos(ms);
        return action.poll();
    }

    @Test
    public void isBusyUntilTheGameShowsItLanded() {
        assertEquals(PendingAction.State.BUSY, after(1000));
        landed = true;
        assertEquals(PendingAction.State.LANDED, after(1));
        assertEquals(1001, action.tookMs());
    }

    @Test
    public void theTimeLimitStartsAfterTheClick() {
        after(500);
        action.clicked();
        assertEquals(500, action.clickMs());
        assertEquals(PendingAction.State.BUSY, after(2999));
        assertEquals(PendingAction.State.TIMED_OUT, after(1));
    }

    /** The item leaves the ground a moment before it shows in the inventory: that pick-up did land. */
    @Test
    public void goneCountsOnlyWhenItHolds() {
        gone = true;
        assertEquals(PendingAction.State.BUSY, after(0));
        assertEquals(PendingAction.State.BUSY, after(PendingAction.GONE_HOLDS_MS - 1));
        gone = false;
        assertEquals(PendingAction.State.BUSY, after(0));
        gone = true;
        assertEquals("the wait starts again", PendingAction.State.BUSY, after(PendingAction.GONE_HOLDS_MS));
        assertEquals(PendingAction.State.GONE, after(PendingAction.GONE_HOLDS_MS));
    }

    @Test
    public void landedWinsFromGone() {
        gone = true;
        after(0);
        landed = true;
        assertEquals(PendingAction.State.LANDED, after(PendingAction.GONE_HOLDS_MS));
    }
}
