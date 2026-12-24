package net.runelite.client.plugins.microbot.f2pascent;

import static net.runelite.client.plugins.microbot.util.Global.sleepUntil;

import java.util.List;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import net.runelite.client.plugins.microbot.util.bank.Rs2Bank;
import net.runelite.client.plugins.microbot.util.equipment.Rs2Equipment;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;

/**
 * Puts carried gear on when its slot is empty, or holds a lesser piece of the same loadout. A quest that has the player wield something
 * leaves the own weapon in the inventory: after Misthalin Mystery's knife the melee training was
 * fought with bare hands (run 2026-12-22). A slot filled with anything else is left alone. After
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
        int[] better = better(wear);
        boolean worn = Rs2Inventory.wield(better)
                && sleepUntil(() -> Rs2Equipment.isWearing(wear.getSlot()) && !Rs2Inventory.hasItem(better(wear)), TIMEOUT_MS);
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
                .filter(wear -> better(wear).length > 0 && Rs2Inventory.hasItem(better(wear)))
                .findFirst();
    }

    /** What would improve the slot, best first: everything when it is empty, nothing when the loadout does not know what is on. */
    private static int[] better(Loadout.Wear wear) {
        List<Integer> ids = wear.getItemIds();
        long count = !Rs2Equipment.isWearing(wear.getSlot()) ? ids.size()
                : ids.stream().filter(Rs2Equipment::isWearing).findFirst().map(ids::indexOf).orElse(0);
        return ids.stream().limit(count).mapToInt(Integer::intValue).toArray();
    }
}
