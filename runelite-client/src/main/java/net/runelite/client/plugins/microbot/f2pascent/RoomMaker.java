package net.runelite.client.plugins.microbot.f2pascent;

import static net.runelite.client.plugins.microbot.util.Global.sleepUntil;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.plugins.microbot.util.bank.Rs2Bank;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import net.runelite.client.plugins.microbot.util.inventory.Rs2ItemModel;

/**
 * Makes room before a step that needs more free slots than the inventory has. One action per call,
 * cheapest first: drop a piece of {@link Ledger#JUNK}; else, at the nearest bank, bank a ledger
 * item this stretch of the route does not use ({@link Ledger#keep}); else bank a tradeable,
 * unstackable item no step knows (a drop such as a cow hide). Untradeable items are quest items and
 * stay carried, never dropped or destroyed; stackables (coins, runes) take one slot and stay too.
 * Every quest step gets at least {@value #QUEST_ROOM} free slots, as quests hand out items the
 * ledger does not list. The bank is closed once there is room. After {@value #MAX_FAILED_ATTEMPTS} actions in a row that
 * do not land it gives up for that step, so the step runs and reports the full inventory itself.
 */
@Slf4j
public class RoomMaker implements Prep {
    static final int MAX_FAILED_ATTEMPTS = 3;
    /** Free slots every quest step starts with, for the items quests hand out on the way. */
    static final int QUEST_ROOM = 4;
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
        return isShort(step) && (toDrop().isPresent() || toBank(step).isPresent());
    }

    @Override
    public String make(Step step) {
        if (!isShort(step) || toDrop().isEmpty() && toBank(step).isEmpty()) {
            return closeBank("Room made for " + step.getTitle());
        }
        Optional<Integer> junk = toDrop();
        if (junk.isPresent() && !Rs2Bank.isOpen()) {
            return drop(step, junk.get());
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
        int id = junk.or(() -> toBank(step)).orElseThrow();
        if (!Rs2Bank.depositAll(id) || !sleepUntil(() -> !Rs2Inventory.hasItem(id), BANK_TIMEOUT_MS)) {
            return failed(step, "Could not bank item " + id + " to make room");
        }
        failedAttempts = 0;
        log.info(F2paLog.format("room", "step", step.getId(), "banked", id, "free", Rs2Inventory.emptySlotCount()));
        return "Banked item " + id + " to make room";
    }

    private boolean isShort(Step step) {
        int own = Ledger.slotsNeeded(step.getId(), Rs2Inventory::count);
        return (step.getKind() == Step.Kind.QUEST ? Math.max(QUEST_ROOM, own) : own)
                + Ledger.kitSlotsNeeded(step.getId(), Rs2Inventory::count, Rs2Bank::count)
                > Rs2Inventory.emptySlotCount();
    }

    private String drop(Step step, int id) {
        int before = Rs2Inventory.count(id);
        if (!Rs2Inventory.drop(id) || !sleepUntil(() -> Rs2Inventory.count(id) < before, BANK_TIMEOUT_MS)) {
            return failed(step, "Could not drop item " + id + " to make room");
        }
        failedAttempts = 0;
        log.info(F2paLog.format("room", "step", step.getId(), "dropped", id, "free", Rs2Inventory.emptySlotCount()));
        return "Dropped item " + id + " to make room";
    }

    private static Optional<Integer> toDrop() {
        return Rs2Inventory.items().map(Rs2ItemModel::getId).filter(Ledger.JUNK::contains).sorted().findFirst();
    }

    /**
     * The first carried ledger item this stretch of the route does not use; failing that, the first
     * tradeable, unstackable item the ledger does not know.
     */
    private Optional<Integer> toBank(Step step) {
        Set<Integer> keep = Ledger.keep(route, step.getId());
        Optional<Integer> ledger = Rs2Inventory.items().map(Rs2ItemModel::getId)
                .filter(Ledger.ITEMS::contains)
                .filter(id -> !keep.contains(id))
                .sorted()
                .findFirst();
        if (ledger.isPresent()) {
            return ledger;
        }
        return Rs2Inventory.items()
                .filter(item -> !Ledger.ITEMS.contains(item.getId()) && item.getId() != ItemID.COINS)
                .filter(item -> item.isTradeable() && !item.isStackable())
                .map(Rs2ItemModel::getId)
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
