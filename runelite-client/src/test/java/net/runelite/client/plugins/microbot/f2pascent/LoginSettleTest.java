package net.runelite.client.plugins.microbot.f2pascent;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class LoginSettleTest {
    /**
     * Run of 2026-12-21: the first read after login planned 12/51 steps done (caches still
     * filling) and the runner walked one tick toward the general store; a second later it was 19/51.
     */
    @Test
    public void theFirstReadsAfterLoginAreNotPublished() {
        LoginSettle settle = new LoginSettle();

        for (int read = 1; read < LoginSettle.READS_TO_SETTLE; read++) {
            assertFalse("read " + read, settle.settled(true));
        }
        assertTrue(settle.settled(true));
        assertTrue(settle.settled(true));
    }

    @Test
    public void aLogoutStartsTheWaitAgain() {
        LoginSettle settle = new LoginSettle();
        for (int read = 0; read < LoginSettle.READS_TO_SETTLE; read++) {
            settle.settled(true);
        }

        assertFalse(settle.settled(false));
        assertFalse(settle.settled(true));
    }
}
