package net.runelite.client.plugins.microbot.f2pascent;

import static net.runelite.client.plugins.microbot.util.Global.sleepUntil;

import net.runelite.client.plugins.microbot.util.bank.Rs2Bank;

/**
 * Opens the nearest bank so the bank mirror saves a snapshot, then closes it. Done only once the
 * snapshot is observed; gives up after {@value #MAX_FAILED_ATTEMPTS} failed attempts in a row.
 */
public class BankSnapshotExecutor implements StepExecutor {
    static final int MAX_FAILED_ATTEMPTS = 3;
    private static final int SNAPSHOT_TIMEOUT_MS = 5000;

    private int failedAttempts;
    private String status = "Not started";

    @Override
    public Result execute(Step step) {
        if (Rs2Bank.hasBankMirrorSnapshot()) {
            return done();
        }
        if (!Rs2Bank.isOpen()) {
            if (!Rs2Bank.walkToBankAndUseBank()) {
                return failedAttempt("Could not reach or open the nearest bank");
            }
            failedAttempts = 0;
            status = "Bank opened";
            return Result.WORKING;
        }
        if (!sleepUntil(Rs2Bank::hasBankMirrorSnapshot, SNAPSHOT_TIMEOUT_MS)) {
            return failedAttempt("Bank is open but no snapshot was saved");
        }
        return done();
    }

    @Override
    public String status() {
        return status;
    }

    private Result done() {
        failedAttempts = 0;
        status = Rs2Bank.closeBank() ? "Bank saved" : "Bank saved, but closing it failed";
        return Result.DONE;
    }

    private Result failedAttempt(String reason) {
        failedAttempts++;
        status = reason + " (" + failedAttempts + "/" + MAX_FAILED_ATTEMPTS + ")";
        if (failedAttempts < MAX_FAILED_ATTEMPTS) {
            return Result.WORKING;
        }
        if (Rs2Bank.isOpen()) {
            Rs2Bank.closeBank();
        }
        return Result.FAILED;
    }
}
