package net.runelite.client.plugins.microbot.f2pascent;

import java.time.Instant;
import lombok.extern.slf4j.Slf4j;
import net.runelite.client.plugins.microbot.util.death.Rs2Death;

/**
 * After a death, empties the grave before the route goes on: coins and loot lie there for about
 * fifteen minutes. Goes before everything else, also in the middle of a quest. Only what is free to
 * take back (items under 100,000 coins each) is taken. The grave is left after
 * {@value #MAX_FAILED_ATTEMPTS} failed tries, or when the player died again on the way to it: what
 * killed them twice would do so a third time.
 */
@Slf4j
final class GraveCollector implements Prep {
    static final int MAX_FAILED_ATTEMPTS = 3;
    private static final int FREE_ITEMS_ONLY = 0;

    /** The death whose grave is being collected; null when there is none. */
    private Instant death;
    private boolean givenUp;
    private int failedAttempts;
    private boolean missed;

    @Override
    public boolean due(Step step, AccountState account) {
        Instant last = Rs2Death.getLastDeathTime();
        if (last == null || !Rs2Death.hasGrave()) {
            death = null;
            return false;
        }
        if (death == null) {
            death = last;
            givenUp = false;
            failedAttempts = 0;
            log.info(F2paLog.format("death", "step", step.getId(), "at", Rs2Death.getLastDeathLocation()));
        } else if (!death.equals(last)) {
            death = last;
            givenUp = true;
            log.warn(F2paLog.format("grave", "result", "left", "reason", "died again before it was emptied",
                    "at", Rs2Death.getLastDeathLocation()));
        }
        return !givenUp && Rs2Death.getDeathWildernessLevel() == 0;
    }

    @Override
    public String make(Step step, AccountState account) {
        missed = false;
        if (Rs2Death.isInDeathsOffice()) {
            // The first death of an account starts here; Microbot's DeathEvent talks the player out.
            return "Waiting to leave Death's Domain";
        }
        boolean handled = Rs2Death.recoverItems(FREE_ITEMS_ONLY);
        // An emptied grave is gone; recoverItems can still call that a failure when nothing had a fee.
        if (handled || !Rs2Death.hasGrave()) {
            Rs2Death.clearDeathState();
            death = null;
            log.info(F2paLog.format("grave", "result", "emptied", "step", step.getId()));
            return "Emptied the grave";
        }
        missed = true;
        failedAttempts++;
        String reason = "Could not empty the grave (" + failedAttempts + "/" + MAX_FAILED_ATTEMPTS + ")";
        if (failedAttempts >= MAX_FAILED_ATTEMPTS) {
            givenUp = true;
            log.warn(F2paLog.format("grave", "result", "left", "reason", reason));
        }
        return reason;
    }

    @Override
    public boolean missed() {
        return missed;
    }

    @Override
    public boolean interruptsStep() {
        return true;
    }
}
