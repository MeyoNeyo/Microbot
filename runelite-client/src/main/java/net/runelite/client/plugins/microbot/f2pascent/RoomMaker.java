package net.runelite.client.plugins.microbot.f2pascent;

import static net.runelite.client.plugins.microbot.util.Global.sleepUntil;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;
import net.runelite.client.plugins.microbot.util.bank.Rs2Bank;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import net.runelite.client.plugins.microbot.util.inventory.Rs2ItemModel;

/**
 * Banks ledger items before a step that needs more free slots than the inventory has, keeping
 * what that step and the next steps use ({@link Ledger#keep}). One action per call: open the
 * nearest bank, bank one item, and close the bank once there is room. Quest items and gear are
 * outside the ledger and stay carried. After {@value #MAX_FAILED_ATTEMPTS} actions in a row that do
 * not land it gives up for that step, so the step runs and reports the full inventory itself.
 */
@Slf4j
public class RoomMaker implements Prep {
    static final int MAX_FAILED_ATTEMPTS = 3;
    private static final int BANK_TIMEOUT_MS = 3000;

    private final List<Step> route;
    private boolean bankOpenedHere;
    private int failedAttempts;
    private String failedStepId;

    public RoomMaker(List<Step> route) {
        this.route = List.copyOf(route);
    }

    @Override
    public boolean due(Step step) {
        if (bankOpenedHere) {
            return true;
        }
        if (step.getId().equals(failedStepId)) {
            return false;
        }
        return isShort(step) && toBank(step).isPresent();
    }

    @Override
    public String make(Step step) {
        if (!isShort(step) || toBank(step).isEmpty()) {
            return closeBank("Room made for " + step.getTitle());
        }
        if (!Rs2Bank.isOpen()) {
            if (!Rs2Bank.walkToBankAndUseBank() || !Rs2Bank.isOpen()) {
                return failed(step, "Could not reach a bank to make inventory room");
            }
            bankOpenedHere = true;
            failedAttempts = 0;
            return "Bank opened to make inventory room";
        }
        bankOpenedHere = true;
        int id = toBank(step).orElseThrow();
        if (!Rs2Bank.depositAll(id) || !sleepUntil(() -> !Rs2Inventory.hasItem(id), BANK_TIMEOUT_MS)) {
            return failed(step, "Could not bank item " + id + " to make room");
        }
        failedAttempts = 0;
        log.info(F2paLog.format("room", "step", step.getId(), "banked", id, "free", Rs2Inventory.emptySlotCount()));
        return "Banked item " + id + " to make room";
    }

    private boolean isShort(Step step) {
        return Ledger.slotsNeeded(step.getId(), Rs2Inventory::count)
                + Ledger.kitSlotsNeeded(step.getId(), Rs2Inventory::count, Rs2Bank::count)
                > Rs2Inventory.emptySlotCount();
    }

    /** The first carried ledger item this stretch of the route does not use. */
    private Optional<Integer> toBank(Step step) {
        Set<Integer> keep = Ledger.keep(route, step.getId());
        return Rs2Inventory.items().map(Rs2ItemModel::getId)
                .filter(Ledger.ITEMS::contains)
                .filter(id -> !keep.contains(id))
                .sorted()
                .findFirst();
    }

    private String closeBank(String done) {
        bankOpenedHere = false;
        if (Rs2Bank.isOpen()) {
            Rs2Bank.closeBank();
        }
        return done;
    }

    private String failed(Step step, String reason) {
        failedAttempts++;
        if (failedAttempts < MAX_FAILED_ATTEMPTS) {
            return reason + " (" + failedAttempts + "/" + MAX_FAILED_ATTEMPTS + ")";
        }
        failedAttempts = 0;
        failedStepId = step.getId();
        return closeBank(reason + ": the step goes on without it");
    }
}
