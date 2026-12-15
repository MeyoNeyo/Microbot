package net.runelite.client.plugins.microbot.f2pascent;

import static net.runelite.client.plugins.microbot.util.Global.sleepUntil;

import java.util.Optional;
import net.runelite.client.plugins.microbot.util.bank.Rs2Bank;
import net.runelite.client.plugins.microbot.util.equipment.Rs2Equipment;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;

/**
 * Brings the account to a {@link Loadout}, one game action per call: first fill each empty slot
 * from the inventory, then bank everything that is not carried. Gear goes on before the bank
 * opens, so the deposit cannot take the sword away. Each action counts only once its effect is
 * observed; {@value #MAX_FAILED_ATTEMPTS} failed attempts in a row end the step as FAILED.
 */
public class LoadoutExecutor implements StepExecutor {
    static final int MAX_FAILED_ATTEMPTS = 3;
    private static final int EQUIP_TIMEOUT_MS = 3000;
    private static final int DEPOSIT_TIMEOUT_MS = 5000;

    private final Loadout loadout;
    private int failedAttempts;
    private String status = "Not started";

    public LoadoutExecutor(Loadout loadout) {
        this.loadout = loadout;
    }

    @Override
    public Result execute(Step step) {
        Optional<Loadout.Wear> empty = loadout.getWear().stream()
                .filter(wear -> !Rs2Equipment.isWearing(wear.getSlot()))
                .findFirst();
        if (empty.isPresent()) {
            return equip(empty.get());
        }
        if (hasItemsToBank()) {
            return bank();
        }
        failedAttempts = 0;
        if (Rs2Bank.isOpen() && !Rs2Bank.closeBank()) {
            status = "Ready, but closing the bank failed";
        } else {
            status = "Wearing gear, carrying " + loadout.getCarryName();
        }
        return Result.DONE;
    }

    @Override
    public String status() {
        return status;
    }

    private Result equip(Loadout.Wear wear) {
        int[] ids = wear.getItemIds().stream().mapToInt(Integer::intValue).toArray();
        if (!Rs2Inventory.hasItem(ids)) {
            // Nothing to try again with: waiting does not put a sword in the inventory.
            status = "No " + wear.getName() + " in the inventory to wear";
            closeBankIfOpen();
            return Result.FAILED;
        }
        if (Rs2Bank.isOpen()) {
            if (!Rs2Bank.closeBank()) {
                return failedAttempt("Could not close the bank to wear the " + wear.getName());
            }
            return working("Closed the bank");
        }
        if (!Rs2Inventory.wield(ids) || !sleepUntil(() -> Rs2Equipment.isWearing(wear.getSlot()), EQUIP_TIMEOUT_MS)) {
            return failedAttempt("Could not wear the " + wear.getName());
        }
        return working("Wearing the " + wear.getName());
    }

    private Result bank() {
        if (!Rs2Bank.isOpen()) {
            if (!Rs2Bank.walkToBankAndUseBank()) {
                return failedAttempt("Could not reach or open the nearest bank");
            }
            return working("Bank opened");
        }
        Integer[] keep = loadout.getCarry().toArray(new Integer[0]);
        if (!Rs2Bank.depositAllExcept(keep) || !sleepUntil(() -> !hasItemsToBank(), DEPOSIT_TIMEOUT_MS)) {
            return failedAttempt("Could not bank the items that are not carried");
        }
        return working("Banked everything except " + loadout.getCarryName());
    }

    private boolean hasItemsToBank() {
        return Rs2Inventory.items().anyMatch(item -> !loadout.getCarry().contains(item.getId()));
    }

    private Result working(String what) {
        failedAttempts = 0;
        status = what;
        return Result.WORKING;
    }

    private Result failedAttempt(String reason) {
        failedAttempts++;
        status = reason + " (" + failedAttempts + "/" + MAX_FAILED_ATTEMPTS + ")";
        if (failedAttempts < MAX_FAILED_ATTEMPTS) {
            return Result.WORKING;
        }
        closeBankIfOpen();
        return Result.FAILED;
    }

    private static void closeBankIfOpen() {
        if (Rs2Bank.isOpen()) {
            Rs2Bank.closeBank();
        }
    }
}
