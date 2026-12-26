package net.runelite.client.plugins.microbot.f2pascent;

import static net.runelite.client.plugins.microbot.util.Global.sleepUntil;

import java.util.List;
import java.util.function.IntSupplier;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Quest;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.util.bank.Rs2Bank;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;

/**
 * Stocks up on lobsters when Dragon Slayer I runs low on them outside Melzar's Maze and Crandor: before the
 * lesser demon (who took four, run 2026-12-26T17-59-34), before Elvarg, and after a death. Bought on the Grand
 * Exchange with what Wormbrain and the boat leave over; without the coins the quest goes on with the food there is.
 */
@Slf4j
final class ElvargFood implements Prep {
    /** Fewer than this is too few for the lesser demon or Elvarg. */
    static final int ENOUGH = 8;
    static final int STOCK = 15;
    /** Klarense's price. */
    static final int BOAT = 2000;
    /** Wormbrain's price. */
    static final int MAP_PIECE = 10_000;
    static final int MAX_FAILED_ATTEMPTS = 5;
    private static final String QUEST = F2pRoute.questId(Quest.DRAGON_SLAYER_I);
    /** From here on Elvarg is dead. */
    private static final int ELVARG_KILLED = 9;
    private static final int BANK_MS = 3_000;

    private final StepExecutor buy;
    private final IntSupplier questStage;
    private boolean stocking;
    private boolean givenUp;
    private boolean missed;
    private int failedAttempts;

    ElvargFood() {
        this(new GrandExchangeBuyExecutor(List.of(
                new GrandExchangeBuyExecutor.Purchase(ItemID.LOBSTER, "Lobster", STOCK, F2pRoute.LOBSTER_PRICE))),
                () -> Microbot.getVarbitPlayerValue(VarPlayerID.DRAGONQUEST));
    }

    ElvargFood(StepExecutor buy, IntSupplier questStage) {
        this.buy = buy;
        this.questStage = questStage;
    }

    @Override
    public boolean due(Step step, AccountState account) {
        if (!step.getId().equals(QUEST) || givenUp) {
            return false;
        }
        return stocking || lobsters() < ENOUGH && questStage.getAsInt() < ELVARG_KILLED
                && (Rs2Bank.count(ItemID.LOBSTER) > 0
                || Rs2Inventory.itemQuantity(ItemID.COINS) >= stillToPay() + STOCK * F2pRoute.LOBSTER_PRICE);
    }

    @Override
    public String make(Step step, AccountState account) {
        missed = false;
        if (!stocking) {
            stocking = true;
            log.info(F2paLog.format("elvargfood", "lobsters", lobsters()));
        }
        if (lobsters() >= STOCK) {
            return done("Food for Elvarg carried");
        }
        // The exchange hands over a stack as notes, and the buyer counts only what is carried: change them first.
        if (Rs2Inventory.itemQuantity(ItemID.Cert.LOBSTER) > 0 || Rs2Bank.count(ItemID.LOBSTER) > 0) {
            return outOfTheBank();
        }
        StepExecutor.Result result = buy.execute(step);
        missed = buy.missed();
        if (result == StepExecutor.Result.FAILED) {
            givenUp = true;
            return done("No lobsters for sale: " + buy.status());
        }
        return "Lobsters for Elvarg: " + buy.status();
    }

    private String outOfTheBank() {
        if (!Rs2Bank.isOpen()) {
            return Rs2Bank.walkToBankAndUseBank() && Rs2Bank.isOpen() ? landed("Bank opened for the lobsters")
                    : failed("Could not reach a bank for the lobsters");
        }
        if (Rs2Inventory.itemQuantity(ItemID.Cert.LOBSTER) > 0) {
            return Rs2Bank.depositAll(ItemID.Cert.LOBSTER)
                    && sleepUntil(() -> Rs2Inventory.itemQuantity(ItemID.Cert.LOBSTER) == 0, BANK_MS)
                    ? landed("Banked the notes for lobsters") : failed("Could not bank the notes for lobsters");
        }
        int before = lobsters();
        return Rs2Bank.withdrawX(ItemID.LOBSTER, Math.min(STOCK - before, Rs2Bank.count(ItemID.LOBSTER)))
                && sleepUntil(() -> lobsters() > before, BANK_MS)
                ? landed("Took lobsters out of the bank") : failed("Could not take the lobsters out of the bank");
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
        buy.stop();
        if (Rs2Bank.isOpen()) {
            Rs2Bank.closeBank();
        }
        log.info(F2paLog.format("elvargfood", "done", what, "lobsters", lobsters()));
        return what;
    }

    private static int lobsters() {
        return Rs2Inventory.itemQuantity(ItemID.LOBSTER);
    }

    /** The joined map replaces the three pieces. */
    private static int stillToPay() {
        boolean paidWormbrain = Rs2Inventory.itemQuantity(ItemID.MAPPART2) > 0 || Rs2Inventory.itemQuantity(ItemID.DRAGONMAP) > 0;
        return BOAT + (paidWormbrain ? 0 : MAP_PIECE);
    }

    /** The Quest Helper sails without food. */
    @Override
    public boolean interruptsStep() {
        return true;
    }

    @Override
    public boolean missed() {
        return missed;
    }
}
