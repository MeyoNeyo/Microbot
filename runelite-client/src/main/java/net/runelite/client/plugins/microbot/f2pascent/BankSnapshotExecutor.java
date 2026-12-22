package net.runelite.client.plugins.microbot.f2pascent;

import static net.runelite.client.plugins.microbot.util.Global.sleepUntil;

import net.runelite.client.plugins.microbot.util.bank.Rs2Bank;

/**
 * Opens the nearest bank so the bank mirror saves a snapshot, then closes it. Done only once the
 * snapshot is observed; gives up after {@value #MAX_FAILED_ATTEMPTS} failed attempts in a row.
 */
public class BankSnapshotExecutor extends AttemptExecutor {
    static final int MAX_FAILED_ATTEMPTS = 3;
    private static final int SNAPSHOT_TIMEOUT_MS = 5000;

    public BankSnapshotExecutor() {
        super(MAX_FAILED_ATTEMPTS);
    }

    @Override
    public Result execute(Step step) {
        if (Rs2Bank.hasBankMirrorSnapshot()) {
            return saved();
        }
        if (!Rs2Bank.isOpen()) {
            if (!Rs2Bank.walkToBankAndUseBank()) {
                return failedAttempt("Could not reach or open the nearest bank");
            }
            return working("Bank opened");
        }
        if (!sleepUntil(Rs2Bank::hasBankMirrorSnapshot, SNAPSHOT_TIMEOUT_MS)) {
            return failedAttempt("Bank is open but no snapshot was saved");
        }
        return saved();
    }

    private Result saved() {
        return done(Rs2Bank.closeBank() ? "Bank saved" : "Bank saved, but closing it failed");
    }

    /** Leaves no bank open behind. */
    @Override
    protected void onGiveUp() {
        if (Rs2Bank.isOpen()) {
            Rs2Bank.closeBank();
        }
    }
}
