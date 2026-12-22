package net.runelite.client.plugins.microbot.f2pascent;

import static net.runelite.client.plugins.microbot.util.Global.sleepUntil;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.runelite.client.plugins.microbot.util.bank.Rs2Bank;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;

/**
 * Banks named items and takes named items out, one game action per call, at the nearest bank.
 * Unlike {@link LoadoutExecutor} it leaves everything else carried, so quest items in the middle
 * of a quest stay in the inventory. FAILED at once when an item to take is not in the bank, and
 * after {@value #MAX_FAILED_ATTEMPTS} actions in a row that are not seen to land.
 */
public class BankItemsExecutor extends AttemptExecutor {
    static final int MAX_FAILED_ATTEMPTS = 3;
    private static final int BANK_TIMEOUT_MS = 3000;

    private final Set<Integer> deposit;
    /** Item id to the quantity wanted in the inventory. */
    private final Map<Integer, Integer> withdraw;
    private final String what;

    public BankItemsExecutor(Set<Integer> deposit, Map<Integer, Integer> withdraw, String what) {
        super(MAX_FAILED_ATTEMPTS);
        this.deposit = Set.copyOf(deposit);
        this.withdraw = Map.copyOf(withdraw);
        this.what = what;
    }

    @Override
    public Result execute(Step step) {
        Optional<Integer> toDeposit = deposit.stream().filter(id -> Rs2Inventory.hasItem(id)).sorted().findFirst();
        Optional<Map.Entry<Integer, Integer>> toWithdraw = withdraw.entrySet().stream()
                .filter(e -> Rs2Inventory.count(e.getKey()) < e.getValue())
                .sorted(Map.Entry.comparingByKey())
                .findFirst();
        if (toDeposit.isEmpty() && toWithdraw.isEmpty()) {
            return done(Rs2Bank.isOpen() && !Rs2Bank.closeBank() ? "Done, but closing the bank failed" : "Done: " + what);
        }
        if (!Rs2Bank.isOpen()) {
            if (!Rs2Bank.walkToBankAndUseBank() || !Rs2Bank.isOpen()) {
                return failedAttempt("Could not reach or open the nearest bank");
            }
            return working("Bank opened");
        }
        if (toDeposit.isPresent()) {
            int id = toDeposit.get();
            if (!Rs2Bank.depositAll(id) || !sleepUntil(() -> !Rs2Inventory.hasItem(id), BANK_TIMEOUT_MS)) {
                return failedAttempt("Could not bank item " + id);
            }
            return working("Banked item " + id);
        }
        int id = toWithdraw.get().getKey();
        int wanted = toWithdraw.get().getValue();
        int carried = Rs2Inventory.count(id);
        if (Rs2Bank.count(id) < wanted - carried) {
            return failed("Not enough of item " + id + " in the bank for: " + what);
        }
        if (!Rs2Bank.withdrawX(id, wanted - carried) || !sleepUntil(() -> Rs2Inventory.count(id) >= wanted, BANK_TIMEOUT_MS)) {
            return failedAttempt("Could not take item " + id + " out of the bank");
        }
        return working("Took item " + id + " out of the bank");
    }

    /** Leaves no bank open behind. */
    @Override
    protected void onGiveUp() {
        if (Rs2Bank.isOpen()) {
            Rs2Bank.closeBank();
        }
    }
}
