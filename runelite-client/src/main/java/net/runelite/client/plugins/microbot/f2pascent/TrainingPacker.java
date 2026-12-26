package net.runelite.client.plugins.microbot.f2pascent;

import static net.runelite.client.plugins.microbot.util.Global.sleepUntil;

import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.stream.IntStream;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.plugins.microbot.util.bank.Rs2Bank;
import net.runelite.client.plugins.microbot.util.equipment.Rs2Equipment;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import net.runelite.client.plugins.microbot.util.inventory.Rs2ItemModel;

/**
 * Packs for a melee training step before its first fight: everything the training does not use goes
 * into the bank, and gear for an empty slot comes out of it. A quest with a fight only gets the gear. {@link GearKeeper} runs before this, so
 * carried gear is worn first, and it puts on what this takes out.
 * <p>
 * Coins too: a death while training then costs nothing. The training's own loot stays carried, and so do untradeable items while any quest is in
 * progress: the Quest Helper does not take those out of the bank again. Settled once per step, so
 * loot never sends the training back to the bank. After {@value #MAX_FAILED_ATTEMPTS} deposits in a
 * row that do not land it goes on to the gear; after as many other misses the training goes on as it is.
 */
@Slf4j
final class TrainingPacker implements Prep {
    static final int MAX_FAILED_ATTEMPTS = 3;
    static final Set<String> STEPS = Set.of(F2pRoute.MELEE_20, F2pRoute.SAVE_BONES, F2pRoute.MELEE_30, F2pRoute.MELEE_40, F2pRoute.HITPOINTS_40, F2pRoute.FARM_BIG_BONES);
    /** Quests with a fight that come after a training: its last level may allow gear that is still in the bank. */
    static final Set<String> FIGHTS = Set.of(F2pRoute.questId(Quest.THE_CORSAIR_CURSE), F2pRoute.questId(Quest.BELOW_ICE_MOUNTAIN),
            F2pRoute.questId(Quest.THE_KNIGHTS_SWORD), F2pRoute.questId(Quest.DRAGON_SLAYER_I));
    private static final int BANK_TIMEOUT_MS = 3000;

    private final Loadout gear;
    private final Set<String> settled = new HashSet<>();
    /** Steps whose deposit was given up; their gear is still taken out. */
    private final Set<String> depositGivenUp = new HashSet<>();
    /** Gear taken out: one that would not go on must not send the training to the bank again and again. */
    private final Set<Integer> tried = new HashSet<>();
    private boolean bankOpenedHere;
    private int failedAttempts;
    private boolean missed;

    TrainingPacker(Loadout gear) {
        this.gear = gear;
    }

    @Override
    public boolean due(Step step, AccountState account) {
        if (bankOpenedHere) {
            return true;
        }
        if (!wearsGear(step)) {
            return false;
        }
        if (settled.contains(step.getId())) {
            // A level gained in the training may allow gear that waits in the bank.
            if (gearInBank(account).isEmpty()) {
                return false;
            }
            settled.remove(step.getId());
        }
        boolean due = depositDue(step, account) || gearInBank(account).isPresent();
        if (!due) {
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
        boolean toBank = depositDue(step, account);
        Optional<Integer> toWear = wearsGear(step) ? gearInBank(account) : Optional.empty();
        if (!toBank && toWear.isEmpty()) {
            closeBank();
            return "Packed for " + step.getTitle();
        }
        if (!Rs2Bank.isOpen()) {
            if (!Rs2Bank.walkToBankAndUseBank() || !Rs2Bank.isOpen()) {
                return failed(step, "Could not reach a bank to pack for the training");
            }
            bankOpenedHere = true;
            failedAttempts = 0;
            return "Bank opened to pack for the training";
        }
        bankOpenedHere = true;
        if (toBank) {
            if (!Rs2Bank.depositAllExcept((Rs2ItemModel item) -> staysCarried(item, account))
                    || !sleepUntil(() -> !hasItemsToBank(account), BANK_TIMEOUT_MS)) {
                if (failedAttempts + 1 >= MAX_FAILED_ATTEMPTS) {
                    failedAttempts = 0;
                    missed = true;
                    depositGivenUp.add(step.getId());
                    return "Could not bank what the training does not use: it stays carried";
                }
                return failed(step, "Could not bank what the training does not use");
            }
            log.info(F2paLog.format("pack", "step", step.getId(), "free", Rs2Inventory.emptySlotCount()));
            failedAttempts = 0;
            return "Banked what the training does not use";
        }
        // All of it in this one call: GearKeeper gets the next turn, and closes the bank to put on what is carried.
        int taken = 0;
        while (toWear.isPresent() && !Thread.currentThread().isInterrupted()) {
            int id = toWear.get();
            if (!Rs2Bank.withdrawOne(id) || !sleepUntil(() -> Rs2Inventory.hasItem(id), BANK_TIMEOUT_MS)) {
                return failed(step, "Could not take gear " + id + " out of the bank");
            }
            tried.add(id);
            taken++;
            log.info(F2paLog.format("pack", "step", step.getId(), "gear", id));
            failedAttempts = 0;
            toWear = gearInBank(account);
        }
        return "Took " + taken + " pieces of gear out of the bank";
    }

    private static boolean wearsGear(Step step) {
        return STEPS.contains(step.getId()) || FIGHTS.contains(step.getId());
    }

    private boolean depositDue(Step step, AccountState account) {
        return STEPS.contains(step.getId()) && !depositGivenUp.contains(step.getId()) && hasItemsToBank(account);
    }

    private boolean hasItemsToBank(AccountState account) {
        return Rs2Inventory.items().anyMatch(item -> !staysCarried(item, account));
    }

    private boolean staysCarried(Rs2ItemModel item, AccountState account) {
        int id = item.getId();
        return TrainMeleeExecutor.LOOT.containsKey(id) || id == ItemID.BIG_BONES || isGearForEmptySlot(id, account)
                || !item.isTradeable() && account.getQuests().containsValue(QuestState.IN_PROGRESS);
    }

    /** Still carried although {@link GearKeeper} ran first: just taken out, or it would not go on. */
    private boolean isGearForEmptySlot(int id, AccountState account) {
        return GearKeeper.isWearable(id, account) && gear.getWear().stream()
                .anyMatch(wear -> wear.getItemIds().contains(id) && !Rs2Equipment.isWearing(wear.getSlot()));
    }

    /** The best banked item that improves a slot and no carried item does already; each is tried once. */
    private Optional<Integer> gearInBank(AccountState account) {
        return gear.getWear().stream()
                .filter(wear -> wear.getItemIds().stream().anyMatch(id -> !tried.contains(id) && Rs2Bank.count(id) > 0))
                .map(wear -> GearKeeper.better(wear, account))
                .filter(better -> IntStream.of(better).noneMatch(id -> Rs2Inventory.hasItem(id)))
                .flatMap(better -> IntStream.of(better).boxed().filter(id -> !tried.contains(id) && Rs2Bank.count(id) > 0))
                .findFirst();
    }

    private void closeBank() {
        bankOpenedHere = false;
        if (Rs2Bank.isOpen()) {
            Rs2Bank.closeBank();
        }
    }

    private String failed(Step step, String reason) {
        failedAttempts++;
        missed = true;
        if (failedAttempts < MAX_FAILED_ATTEMPTS) {
            return reason + " (" + failedAttempts + "/" + MAX_FAILED_ATTEMPTS + ")";
        }
        failedAttempts = 0;
        settled.add(step.getId());
        closeBank();
        return reason + ": the training goes on without it";
    }
}
