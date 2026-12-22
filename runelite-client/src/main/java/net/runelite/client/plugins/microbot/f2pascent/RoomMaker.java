package net.runelite.client.plugins.microbot.f2pascent;

import static net.runelite.client.plugins.microbot.util.Global.sleepUntil;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.plugins.microbot.util.bank.Rs2Bank;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import net.runelite.client.plugins.microbot.util.inventory.Rs2ItemModel;

/**
 * Makes room before a step that needs more free slots than the inventory has; with room enough the
 * step goes on at once. One action per call, cheapest first, and only until there is room:
 * <ol>
 * <li>drop worthless items: {@link Ledger#JUNK}, and {@link Ledger#DROP_AFTER} leftovers of a
 * finished quest; when that alone makes room, no bank is visited;</li>
 * <li>at the nearest bank, bank a ledger item this stretch of the route does not use
 * ({@link Ledger#keep}) or an unused reward;</li>
 * <li>bank a {@link Ledger#BANK_AFTER} item of a finished quest;</li>
 * <li>bank a tradeable, unstackable item no step knows (a drop such as a cow hide).</li>
 * </ol>
 * Any other untradeable item is a quest item and stays carried, never dropped or destroyed;
 * stackables (coins, runes) take one slot and stay too.
 * <p>
 * Every quest step starts with at least {@value #QUEST_ROOM} free slots, as quests hand out items
 * the ledger does not list; some reserve more ({@link Ledger#CARRY}). That is settled once, when
 * the quest step comes up: a quest filling the inventory as it goes is not walked away from to a
 * bank (Misthalin Mystery's island has none). The bank is closed once there is room. After
 * {@value #MAX_FAILED_ATTEMPTS} actions in a row that do not land it gives up for that step, so the
 * step runs and reports the full inventory itself.
 */
@Slf4j
public class RoomMaker implements Prep {
    static final int MAX_FAILED_ATTEMPTS = 3;
    /** Free slots every quest step starts with, for the items quests hand out on the way. */
    static final int QUEST_ROOM = 4;
    private static final int BANK_TIMEOUT_MS = 3000;

    private final List<Step> route;
    /** Quest steps whose room was settled when they came up. */
    private final Set<String> settled = new HashSet<>();
    private boolean bankOpenedHere;
    private int failedAttempts;
    private boolean missed;
    private String failedStepId;

    public RoomMaker(List<Step> route) {
        this.route = List.copyOf(route);
    }

    @Override
    public boolean due(Step step, AccountState account) {
        if (bankOpenedHere) {
            return true;
        }
        if (step.getId().equals(failedStepId) || settled.contains(step.getId())) {
            return false;
        }
        boolean due = isShort(step) && (toDrop(account).isPresent() || toBank(step, account).isPresent());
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
        if (!isShort(step) || toDrop(account).isEmpty() && toBank(step, account).isEmpty()) {
            if (Ledger.kitSlotsNeeded(step.getId(), Rs2Inventory::count, Rs2Bank::count) > 0) {
                // The kit comes out of this same bank next: the KitFetcher closes it.
                bankOpenedHere = false;
                return "Room made for " + step.getTitle();
            }
            return closeBank("Room made for " + step.getTitle());
        }
        Optional<Integer> worthless = toDrop(account);
        if (worthless.isPresent() && !Rs2Bank.isOpen()) {
            return drop(step, worthless.get());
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
        int id = worthless.or(() -> toBank(step, account)).orElseThrow();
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

    private static boolean finished(Quest quest, AccountState account) {
        return account.getQuests().get(quest) == QuestState.FINISHED;
    }

    private static Optional<Integer> toDrop(AccountState account) {
        return Rs2Inventory.items().map(Rs2ItemModel::getId)
                .filter(id -> Ledger.JUNK.contains(id)
                        || Ledger.DROP_AFTER.containsKey(id) && finished(Ledger.DROP_AFTER.get(id), account))
                .sorted()
                .findFirst();
    }

    /** The first carried item to bank, in the order the class comment gives. */
    private Optional<Integer> toBank(Step step, AccountState account) {
        Set<Integer> keep = Ledger.keep(route, step.getId());
        Optional<Integer> ledger = Rs2Inventory.items().map(Rs2ItemModel::getId)
                .filter(Ledger.ITEMS::contains)
                .filter(id -> !keep.contains(id))
                .sorted()
                .findFirst();
        if (ledger.isPresent()) {
            return ledger;
        }
        Optional<Integer> questDone = Rs2Inventory.items().map(Rs2ItemModel::getId)
                .filter(id -> Ledger.BANK_AFTER.containsKey(id) && finished(Ledger.BANK_AFTER.get(id), account))
                .sorted()
                .findFirst();
        if (questDone.isPresent()) {
            return questDone;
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
        missed = true;
        if (failedAttempts < MAX_FAILED_ATTEMPTS) {
            return reason + " (" + failedAttempts + "/" + MAX_FAILED_ATTEMPTS + ")";
        }
        failedAttempts = 0;
        failedStepId = step.getId();
        return closeBank(reason + ": the step goes on without it");
    }
}
