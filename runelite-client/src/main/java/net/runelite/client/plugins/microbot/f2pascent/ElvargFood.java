package net.runelite.client.plugins.microbot.f2pascent;

import static net.runelite.client.plugins.microbot.util.Global.sleepUntil;

import java.util.List;
import java.util.function.IntFunction;
import java.util.function.IntSupplier;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Quest;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.util.bank.Rs2Bank;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;

/**
 * Keeps Dragon Slayer I supplied with lobsters outside Melzar's Maze and Crandor: before the lesser demon (who
 * took four, run 2026-12-26T17-59-34), before Elvarg, and after a death. The inventory is filled out of the bank,
 * the most just before the voyage, when the ship's planks and nails are gone. When the bank cannot fill it, the
 * Grand Exchange brings the stock back to {@link F2pRoute#LOBSTERS}, with what Wormbrain and the boat leave over;
 * without the coins the quest goes on with the food there is.
 */
@Slf4j
final class ElvargFood implements Prep {
    /** Fewer than this carried is too few: for the lesser demon, once out of the maze, and for the voyage. */
    static final int FOR_THE_MAZE = 8;
    static final int AFTER_THE_MAZE = 14;
    static final int FOR_ELVARG = 18;
    /** Slots left for keys, map pieces and the anti-dragon shield. */
    static final int FREE_SLOTS = 3;
    /** Not worth the walk to a bank for fewer. */
    private static final int WORTH_A_TRIP = 4;
    /** Klarense's price. */
    static final int BOAT = 2000;
    /** Wormbrain's price. */
    static final int MAP_PIECE = 10_000;
    static final int MAX_FAILED_ATTEMPTS = 5;
    private static final String QUEST = F2pRoute.questId(Quest.DRAGON_SLAYER_I);
    /** From here on the boat is paid and Ned is the captain. */
    private static final int READY_TO_SAIL = 7;
    /** From here on Elvarg is dead. */
    private static final int ELVARG_KILLED = 9;
    private static final int BANK_MS = 3_000;

    /** Buys until so many are carried. */
    private final IntFunction<StepExecutor> buyer;
    private final IntSupplier questStage;
    private StepExecutor buying;
    private boolean stocking;
    private boolean givenUp;
    private boolean missed;
    private int failedAttempts;

    ElvargFood() {
        this(quantity -> new GrandExchangeBuyExecutor(List.of(
                new GrandExchangeBuyExecutor.Purchase(ItemID.LOBSTER, "Lobster", quantity, F2pRoute.LOBSTER_PRICE))),
                () -> Microbot.getVarbitPlayerValue(VarPlayerID.DRAGONQUEST));
    }

    ElvargFood(IntFunction<StepExecutor> buyer, IntSupplier questStage) {
        this.buyer = buyer;
        this.questStage = questStage;
    }

    @Override
    public boolean due(Step step, AccountState account) {
        if (!step.getId().equals(QUEST) || givenUp) {
            return false;
        }
        return stocking || carried() < needed() && room() >= WORTH_A_TRIP && questStage.getAsInt() < ELVARG_KILLED
                && (Rs2Bank.count(ItemID.LOBSTER) > 0 || canPay());
    }

    @Override
    public String make(Step step, AccountState account) {
        missed = false;
        if (!stocking) {
            stocking = true;
            log.info(F2paLog.format("elvargfood", "carried", carried(), "bank", Rs2Bank.count(ItemID.LOBSTER)));
        }
        if (buying != null && stock() < F2pRoute.LOBSTERS) {
            return buy(step);
        }
        if (Rs2Inventory.itemQuantity(ItemID.Cert.LOBSTER) > 0) {
            return bankNotes();
        }
        if (room() <= 0) {
            return done("Food for Dragon Slayer I carried");
        }
        int banked = Rs2Bank.count(ItemID.LOBSTER);
        if (banked < room() && buying == null && canPay()) {
            // The buyer counts what is carried, not the bank.
            buying = buyer.apply(F2pRoute.LOBSTERS - banked);
            return buy(step);
        }
        return banked > 0 ? withdraw(Math.min(room(), banked)) : done("All the lobsters there are carried");
    }

    private String buy(Step step) {
        StepExecutor.Result result = buying.execute(step);
        missed = buying.missed();
        if (result == StepExecutor.Result.FAILED) {
            givenUp = true;
            return done("No lobsters for sale: " + buying.status());
        }
        return "Lobsters for Dragon Slayer I: " + buying.status();
    }

    private String bankNotes() {
        if (!Rs2Bank.isOpen()) {
            return openBank();
        }
        return Rs2Bank.depositAll(ItemID.Cert.LOBSTER)
                && sleepUntil(() -> Rs2Inventory.itemQuantity(ItemID.Cert.LOBSTER) == 0, BANK_MS)
                ? landed("Banked the notes for lobsters") : failed("Could not bank the notes for lobsters");
    }

    private String withdraw(int amount) {
        if (!Rs2Bank.isOpen()) {
            return openBank();
        }
        int before = carried();
        return Rs2Bank.withdrawX(ItemID.LOBSTER, amount) && sleepUntil(() -> carried() > before, BANK_MS)
                ? landed("Took lobsters out of the bank") : failed("Could not take the lobsters out of the bank");
    }

    private String openBank() {
        return Rs2Bank.walkToBankAndUseBank() && Rs2Bank.isOpen() ? landed("Bank opened for the lobsters")
                : failed("Could not reach a bank for the lobsters");
    }

    private String landed(String what) {
        failedAttempts = 0;
        return what;
    }

    private String failed(String what) {
        missed = true;
        if (++failedAttempts >= MAX_FAILED_ATTEMPTS) {
            givenUp = true;
            return done(what);
        }
        return what;
    }

    private String done(String what) {
        stocking = false;
        failedAttempts = 0;
        if (buying != null) {
            buying.stop();
            buying = null;
        }
        if (Rs2Bank.isOpen()) {
            Rs2Bank.closeBank();
        }
        log.info(F2paLog.format("elvargfood", "done", what, "carried", carried(), "bank", Rs2Bank.count(ItemID.LOBSTER)));
        return what;
    }

    private static int carried() {
        return Rs2Inventory.itemQuantity(ItemID.LOBSTER);
    }

    private static int stock() {
        return carried() + Rs2Inventory.itemQuantity(ItemID.Cert.LOBSTER) + Rs2Bank.count(ItemID.LOBSTER);
    }

    /** How many more lobsters fit. */
    private static int room() {
        return Rs2Inventory.emptySlotCount() - FREE_SLOTS;
    }

    /** Melzar's piece is the last of the three; the joined map replaces them once the ship is repaired. */
    private static int needed() {
        return carries(ItemID.DRAGONMAP) ? FOR_ELVARG : carries(ItemID.MAPPART1) ? AFTER_THE_MAZE : FOR_THE_MAZE;
    }

    private boolean canPay() {
        int owed = questStage.getAsInt() >= READY_TO_SAIL ? 0
                : BOAT + (carries(ItemID.MAPPART2) || carries(ItemID.DRAGONMAP) ? 0 : MAP_PIECE);
        return Rs2Inventory.itemQuantity(ItemID.COINS) >= owed + (F2pRoute.LOBSTERS - stock()) * F2pRoute.LOBSTER_PRICE;
    }

    private static boolean carries(int id) {
        return Rs2Inventory.itemQuantity(id) > 0;
    }

    /** The Quest Helper goes on without food. */
    @Override
    public boolean interruptsStep() {
        return true;
    }

    @Override
    public boolean missed() {
        return missed;
    }
}
