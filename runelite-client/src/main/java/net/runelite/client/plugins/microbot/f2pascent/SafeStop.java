package net.runelite.client.plugins.microbot.f2pascent;

import java.io.File;
import java.util.function.BooleanSupplier;
import lombok.extern.slf4j.Slf4j;
import net.runelite.client.RuneLite;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.util.Global;
import net.runelite.client.plugins.microbot.util.player.Rs2Player;

/**
 * Logs out before the test harness closes the client. A client that is killed leaves the player standing in the
 * game for a while: beside the lesser demon in Melzar's Maze that was a death (run 2026-12-26T17-59-34). The
 * harness in scripts/fork asks for it with a file and closes the client at
 * {@code event=safestop result=loggedout}. The game refuses a logout until ten seconds after the last hit, so a
 * fight is ended first; the runner goes on eating meanwhile.
 */
@Slf4j
class SafeStop {
    /** The harness writes the same path: SAFE_STOP_FILE in scripts/fork/f2pa-events.mjs. */
    static final File REQUEST = new File(RuneLite.RUNELITE_DIR, "f2pascent-stop-request");
    private static final int LOGOUT_MS = 3_000;

    private final BooleanSupplier requested;
    private final BooleanSupplier loggedIn;
    private final BooleanSupplier inCombat;
    private final Runnable logout;
    private boolean told;

    SafeStop() {
        this(REQUEST::exists, Microbot::isLoggedIn, Rs2Player::isInCombat, Rs2Player::logout);
    }

    SafeStop(BooleanSupplier requested, BooleanSupplier loggedIn, BooleanSupplier inCombat, Runnable logout) {
        this.requested = requested;
        this.loggedIn = loggedIn;
        this.inCombat = inCombat;
        this.logout = logout;
    }

    boolean pending() {
        return requested.getAsBoolean();
    }

    /** One look, at most one click on the logout button; what happens, for the status line. */
    String act() {
        if (loggedIn.getAsBoolean()) {
            if (inCombat.getAsBoolean()) {
                return "Stopping: ending the fight first";
            }
            logout.run();
            if (!Global.sleepUntil(() -> !loggedIn.getAsBoolean(), LOGOUT_MS)) {
                return "Stopping: logging out";
            }
        }
        if (!told) {
            told = true;
            log.info(F2paLog.format("safestop", "result", "loggedout"));
        }
        return "Stopping: logged out";
    }
}
