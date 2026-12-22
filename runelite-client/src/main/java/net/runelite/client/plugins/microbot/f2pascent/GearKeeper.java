package net.runelite.client.plugins.microbot.f2pascent;

import static net.runelite.client.plugins.microbot.util.Global.sleepUntil;

import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import net.runelite.client.plugins.microbot.util.bank.Rs2Bank;
import net.runelite.client.plugins.microbot.util.equipment.Rs2Equipment;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;

/**
 * Puts carried gear back on when its slot is empty. A quest that has the player wield something
 * leaves the own weapon in the inventory: after Misthalin Mystery's knife the melee training was
 * fought with bare hands (run 2026-12-22). A filled slot is left alone. After
 * {@value #MAX_FAILED_ATTEMPTS} wears in a row that do not land it gives up for that step.
 */
@Slf4j
final class GearKeeper implements Prep {
    static final int MAX_FAILED_ATTEMPTS = 3;
    private static final int TIMEOUT_MS = 3000;

    private final Loadout gear;
    private int failedAttempts;
    private String failedStepId;
    private boolean missed;

    GearKeeper(Loadout gear) {
        this.gear = gear;
    }

    @Override
    public boolean due(Step step, AccountState account) {
        return !step.getId().equals(failedStepId) && next().isPresent();
    }

    @Override
    public String make(Step step, AccountState account) {
        missed = false;
        Optional<Loadout.Wear> next = next();
        if (next.isEmpty()) {
            return "Gear is on";
        }
        Loadout.Wear wear = next.get();
        if (Rs2Bank.isOpen()) {
            Rs2Bank.closeBank();
        }
        boolean worn = Rs2Inventory.wield(ids(wear))
                && sleepUntil(() -> Rs2Equipment.isWearing(wear.getSlot()), TIMEOUT_MS);
        log.info(F2paLog.format("gear", "step", step.getId(), "item", wear.getName(), "worn", worn));
        if (worn) {
            failedAttempts = 0;
            return "Put the " + wear.getName() + " back on";
        }
        missed = true;
        if (++failedAttempts >= MAX_FAILED_ATTEMPTS) {
            failedAttempts = 0;
            failedStepId = step.getId();
        }
        return "Could not put the " + wear.getName() + " back on";
    }

    @Override
    public boolean missed() {
        return missed;
    }

    /** The first empty slot whose gear is carried. */
    private Optional<Loadout.Wear> next() {
        return gear.getWear().stream()
                .filter(wear -> !Rs2Equipment.isWearing(wear.getSlot()) && Rs2Inventory.hasItem(ids(wear)))
                .findFirst();
    }

    private static int[] ids(Loadout.Wear wear) {
        return wear.getItemIds().stream().mapToInt(Integer::intValue).toArray();
    }
}
