package net.runelite.client.plugins.microbot.f2pascent;

import static net.runelite.client.plugins.microbot.util.Global.sleepUntil;

import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.plugins.microbot.util.bank.Rs2Bank;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;

/**
 * Takes a step's kit ({@link Ledger#KITS}) out of the bank before the step acts: the Quest Helper
 * runs with its own item fetching off, so a quest whose items are banked would stall. For a step that
 * pays ({@link Ledger#PURCHASES}) the bank's coins are part of the kit. Only items
 * the bank cache holds are fetched; one short in the bank is left for the step to report. One
 * action per call: open the nearest bank, take one item, close the bank once the kit is carried.
 * A quest's kit is settled once, when the quest step comes up: what the quest used up since is not
 * fetched again. After {@value #MAX_FAILED_ATTEMPTS} actions in a row that do not land it gives up for that step.
 */
@Slf4j
public class KitFetcher implements Prep {
    static final int MAX_FAILED_ATTEMPTS = 3;
    private static final int BANK_TIMEOUT_MS = 3000;

    /** Quest steps whose kit was settled when they came up. */
    private final Set<String> settled = new HashSet<>();
    private boolean bankOpenedHere;
    private int failedAttempts;
    private boolean missed;
    private String failedStepId;

    @Override
    public boolean due(Step step, AccountState account) {
        if (bankOpenedHere) {
            return true;
        }
        if (step.getId().equals(failedStepId) || settled.contains(step.getId())) {
            return false;
        }
        boolean due = missing(step).isPresent();
        if (!due && step.getKind() == Step.Kind.QUEST) {
            settled.add(step.getId());
        }
        return due;
    }

    @Override
    public boolean missed() {
        return missed;
    }

    @Override
    public String make(Step step, AccountState account) {
        missed = false;
        Optional<Map.Entry<Integer, Integer>> next = missing(step);
        if (next.isEmpty()) {
            bankOpenedHere = false;
            if (Rs2Bank.isOpen()) {
                Rs2Bank.closeBank();
            }
            return "Kit carried for " + step.getTitle();
        }
        if (Rs2Inventory.isFull()) {
            return failed(step, "Inventory full while taking the kit");
        }
        if (!Rs2Bank.isOpen()) {
            if (!Rs2Bank.walkToBankAndUseBank() || !Rs2Bank.isOpen()) {
                return failed(step, "Could not reach a bank for the kit");
            }
            bankOpenedHere = true;
            failedAttempts = 0;
            return "Bank opened for the kit of " + step.getTitle();
        }
        bankOpenedHere = true;
        int id = next.get().getKey();
        int carried = carried(id);
        int amount = Math.min(next.get().getValue() - carried, Rs2Bank.count(id));
        if (!Rs2Bank.withdrawX(id, amount) || !sleepUntil(() -> carried(id) > carried, BANK_TIMEOUT_MS)) {
            return failed(step, "Could not take item " + id + " out of the bank");
        }
        failedAttempts = 0;
        log.info(F2paLog.format("kit", "step", step.getId(), "item", id, "amount", amount));
        return "Took item " + id + " out of the bank";
    }

    /** The first kit item short in the inventory that the bank holds. */
    private static Optional<Map.Entry<Integer, Integer>> missing(Step step) {
        if (Ledger.PURCHASES.contains(step.getId()) && Rs2Bank.count(ItemID.COINS) > 0) {
            return Optional.of(Map.entry(ItemID.COINS, Integer.MAX_VALUE));
        }
        return Ledger.KITS.getOrDefault(step.getId(), Map.of()).entrySet().stream()
                .filter(e -> Rs2Inventory.count(e.getKey()) < e.getValue() && Rs2Bank.count(e.getKey()) > 0)
                .sorted(Map.Entry.comparingByKey())
                .findFirst();
    }

    /** Coins are one slot, however many there are. */
    private static int carried(int id) {
        return id == ItemID.COINS ? Rs2Inventory.itemQuantity(id) : Rs2Inventory.count(id);
    }

    private String failed(Step step, String reason) {
        failedAttempts++;
        missed = true;
        if (failedAttempts < MAX_FAILED_ATTEMPTS) {
            return reason + " (" + failedAttempts + "/" + MAX_FAILED_ATTEMPTS + ")";
        }
        failedAttempts = 0;
        failedStepId = step.getId();
        bankOpenedHere = false;
        if (Rs2Bank.isOpen()) {
            Rs2Bank.closeBank();
        }
        return reason + ": the step goes on without it";
    }
}
