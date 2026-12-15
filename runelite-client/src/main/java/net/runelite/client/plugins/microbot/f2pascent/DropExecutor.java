package net.runelite.client.plugins.microbot.f2pascent;

import static net.runelite.client.plugins.microbot.util.Global.sleepUntil;

import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;

/**
 * Drops an item that has no use left on the route (the ledger's "drop after" column), one drop per
 * call. Done once the inventory no longer holds it; {@value #MAX_FAILED_ATTEMPTS} drops in a row
 * that are not seen to land end the step as FAILED.
 */
public class DropExecutor implements StepExecutor {
    static final int MAX_FAILED_ATTEMPTS = 3;
    private static final int DROP_TIMEOUT_MS = 3000;

    private final int itemId;
    private final String itemName;
    private int failedAttempts;
    private String status = "Not started";

    public DropExecutor(int itemId, String itemName) {
        this.itemId = itemId;
        this.itemName = itemName;
    }

    @Override
    public Result execute(Step step) {
        int before = Rs2Inventory.count(itemId);
        if (before == 0) {
            failedAttempts = 0;
            status = "Dropped the " + itemName;
            return Result.DONE;
        }
        if (!Rs2Inventory.drop(itemId) || !sleepUntil(() -> Rs2Inventory.count(itemId) < before, DROP_TIMEOUT_MS)) {
            failedAttempts++;
            status = "Could not drop the " + itemName + " (" + failedAttempts + "/" + MAX_FAILED_ATTEMPTS + ")";
            return failedAttempts < MAX_FAILED_ATTEMPTS ? Result.WORKING : Result.FAILED;
        }
        failedAttempts = 0;
        status = "Dropping the " + itemName;
        return Result.WORKING;
    }

    @Override
    public String status() {
        return status;
    }
}
