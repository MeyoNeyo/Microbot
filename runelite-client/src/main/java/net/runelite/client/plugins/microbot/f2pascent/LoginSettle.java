package net.runelite.client.plugins.microbot.f2pascent;

/**
 * Holds back the first account reads after a login: the quest, inventory and bank caches fill
 * over the first ticks, so an early read plans from a half-loaded account (a run on 2026-12-21
 * saw 12/51 steps done, then 19/51 a second later) and the runner would act on the wrong step.
 */
final class LoginSettle {
    /** With the reader's one-second tick, about two seconds of waiting after login. */
    static final int READS_TO_SETTLE = 3;

    private int readsSinceLogin;

    /** Called once per read; true once the account has been logged in for enough reads. */
    boolean settled(boolean loggedIn) {
        if (!loggedIn) {
            readsSinceLogin = 0;
            return false;
        }
        if (readsSinceLogin < READS_TO_SETTLE) {
            readsSinceLogin++;
        }
        return readsSinceLogin >= READS_TO_SETTLE;
    }
}
