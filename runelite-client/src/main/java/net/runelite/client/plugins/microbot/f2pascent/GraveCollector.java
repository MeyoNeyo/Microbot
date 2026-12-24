package net.runelite.client.plugins.microbot.f2pascent;

import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import net.runelite.client.plugins.microbot.util.death.Rs2Death;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import net.runelite.client.plugins.microbot.util.player.Rs2Pvp;
import net.runelite.client.plugins.microbot.util.walker.Rs2Walker;

/**
 * After a death, empties the grave before the route goes on: coins and loot lie there for about
 * fifteen minutes. Goes before the step, also in the middle of a quest, after a failed step and after a
 * restart of the client. Only what is free to take back (items under 100,000 coins each) is taken. The
 * grave is left after {@value #MAX_FAILED_ATTEMPTS} failed tries, in the Wilderness, or when the player
 * died again on the way to it: what killed them twice would do so a third time.
 *
 * <p>Every death ends in one {@code event=grave} line with result {@code emptied}, {@code left} or
 * {@code none}; a test run closes the client only after it (scripts/fork/f2pa-events.mjs).
 */
@Slf4j
final class GraveCollector implements Prep {
    static final int MAX_FAILED_ATTEMPTS = 3;
    /** Far longer than the talk with Death takes. */
    static final int MAX_DOMAIN_TICKS = Ticks.in(300_000);
    /** Longer than dying and respawning takes; the grave shows only after that. */
    static final int NO_GRAVE_TICKS = Ticks.in(15_000);
    private static final int FREE_ITEMS_ONLY = 0;
    /** Close enough that the nearest grave is the player's own. */
    private static final int AT_THE_SPOT = 2;

    private final DeathLog deaths;
    /** The death whose grave is being collected; null when there is none. */
    private DeathLog.Death death;
    private boolean givenUp;
    private int failedAttempts;
    private int domainTicks;
    private int noGraveTicks;
    private boolean missed;

    GraveCollector(DeathLog deaths) {
        this.deaths = deaths;
    }

    @Override
    public boolean due(Step step, AccountState account) {
        Optional<DeathLog.Death> last = deaths.last();
        if (last.isEmpty()) {
            death = null;
            return false;
        }
        if (death == null) {
            death = last.get();
            givenUp = false;
            failedAttempts = 0;
            domainTicks = 0;
            noGraveTicks = 0;
            log.info(F2paLog.format("grave", "result", "pending", "step", step.getId(), "at", death.getSpot()));
            if (Rs2Pvp.getWildernessLevelFrom(death.getSpot()) > 0) {
                giveUp("in the Wilderness");
            }
        } else if (!death.equals(last.get())) {
            death = last.get();
            noGraveTicks = 0;
            giveUp("died again before it was emptied");
        }
        if (!Rs2Death.hasGrave() && !Rs2Death.isInDeathsOffice()) {
            if (++noGraveTicks >= NO_GRAVE_TICKS) {
                // Nothing was dropped, or the grave ran out and Death keeps the items.
                settle(givenUp ? null : "none", step);
            }
            return false;
        }
        noGraveTicks = 0;
        return !givenUp;
    }

    @Override
    public String make(Step step, AccountState account) {
        missed = false;
        if (Rs2Death.isInDeathsOffice()) {
            // The first death of an account starts here; Microbot's DeathEvent talks the player out.
            if (++domainTicks >= MAX_DOMAIN_TICKS) {
                giveUp("still in Death's Domain");
            }
            return "Waiting to leave Death's Domain";
        }
        // Microbot forgets the spot when the client restarts, and then cannot walk there itself.
        boolean there = Rs2Death.getLastDeathLocation() != null || Rs2Walker.walkTo(death.getSpot(), AT_THE_SPOT);
        boolean handled = there && Rs2Death.recoverItems(FREE_ITEMS_ONLY);
        if (deaths.last().filter(last -> !last.equals(death)).isPresent()) {
            // Died on the way: the next look at it leaves the grave, this result is about nothing.
            return "Died again on the way to the grave";
        }
        // An emptied grave is gone; recoverItems can still call that a failure when nothing had a fee.
        if (handled || there && !Rs2Death.hasGrave()) {
            Rs2Death.clearDeathState();
            settle("emptied", step);
            return "Emptied the grave";
        }
        missed = true;
        failedAttempts++;
        String reason = "Could not empty the grave" + (Rs2Inventory.isFull() ? ", inventory full" : "") + " (" + failedAttempts + "/" + MAX_FAILED_ATTEMPTS + ")";
        if (failedAttempts >= MAX_FAILED_ATTEMPTS) {
            giveUp(reason);
        }
        return reason;
    }

    /** Done with this death; {@code result} is null when its outcome was logged before. */
    private void settle(String result, Step step) {
        deaths.forget(death);
        death = null;
        if (result != null) {
            log.info(F2paLog.format("grave", "result", result, "step", step.getId()));
        }
    }

    private void giveUp(String reason) {
        givenUp = true;
        log.warn(F2paLog.format("grave", "result", "left", "reason", reason));
    }

    @Override
    public boolean missed() {
        return missed;
    }

    @Override
    public boolean interruptsStep() {
        return true;
    }

    /** The step may be waiting for the very items that lie in the grave. */
    @Override
    public boolean beforeRequirements() {
        return true;
    }

    @Override
    public boolean afterFailure() {
        return true;
    }
}
