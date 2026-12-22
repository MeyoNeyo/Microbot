package net.runelite.client.plugins.microbot.f2pascent;

import static net.runelite.client.plugins.microbot.util.Global.sleepUntil;

import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;

/**
 * Drops an item that has no use left on the route (the ledger's "drop after" column), one drop per
 * call. Done once the inventory no longer holds it; {@value #MAX_FAILED_ATTEMPTS} drops in a row
 * that are not seen to land end the step as FAILED.
 */
public class DropExecutor extends AttemptExecutor {
    static final int MAX_FAILED_ATTEMPTS = 3;
    private static final int DROP_TIMEOUT_MS = 3000;

    private final int itemId;
    private final String itemName;

    public DropExecutor(int itemId, String itemName) {
        super(MAX_FAILED_ATTEMPTS);
        this.itemId = itemId;
        this.itemName = itemName;
    }

    @Override
    public Result execute(Step step) {
        int before = Rs2Inventory.count(itemId);
        if (before == 0) {
            return done("Dropped the " + itemName);
        }
        if (!Rs2Inventory.drop(itemId) || !sleepUntil(() -> Rs2Inventory.count(itemId) < before, DROP_TIMEOUT_MS)) {
            return failedAttempt("Could not drop the " + itemName);
        }
        return working("Dropping the " + itemName);
    }
}
