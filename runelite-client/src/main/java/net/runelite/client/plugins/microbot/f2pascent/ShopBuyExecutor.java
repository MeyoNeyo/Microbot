package net.runelite.client.plugins.microbot.f2pascent;

import static net.runelite.client.plugins.microbot.util.Global.sleepUntil;

import net.runelite.api.coords.WorldPoint;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import net.runelite.client.plugins.microbot.util.shop.Rs2Shop;
import net.runelite.client.plugins.microbot.util.walker.Rs2Walker;
import net.runelite.client.plugins.microbot.util.walker.WalkerState;

/**
 * Buys items from a shop, one game action per call: walk to the shop, open it, buy one, and close
 * it once the inventory holds the wanted quantity. Each buy counts only when the count goes up; {@value #MAX_FAILED_ATTEMPTS} failed attempts in
 * a row (no route, shop did not open, nothing bought, for example out of coins) end it as FAILED.
 */
public class ShopBuyExecutor implements StepExecutor {
    static final int MAX_FAILED_ATTEMPTS = 3;
    private static final int ARRIVE_DISTANCE = 4;
    private static final int BUY_TIMEOUT_MS = 3000;

    private final WorldPoint shop;
    private final String shopkeeper;
    private final int itemId;
    private final int quantity;
    private final String itemName;
    private int failedAttempts;
    private String status = "Not started";

    public ShopBuyExecutor(WorldPoint shop, String shopkeeper, int itemId, String itemName) {
        this(shop, shopkeeper, itemId, 1, itemName);
    }

    /** Buys one at a time until the inventory holds {@code quantity}. */
    public ShopBuyExecutor(WorldPoint shop, String shopkeeper, int itemId, int quantity, String itemName) {
        this.shop = shop;
        this.shopkeeper = shopkeeper;
        this.itemId = itemId;
        this.quantity = quantity;
        this.itemName = itemName;
    }

    @Override
    public Result execute(Step step) {
        int before = Rs2Inventory.count(itemId);
        if (before >= quantity) {
            failedAttempts = 0;
            Rs2Shop.closeShop();
            status = quantity == 1 ? "Bought a " + itemName : "Bought " + quantity + " " + itemName;
            return Result.DONE;
        }
        if (!Rs2Shop.isOpen()) {
            WalkerState walk = Rs2Walker.walkStep(shop, ARRIVE_DISTANCE);
            if (walk == WalkerState.MOVING) {
                return working("Walking to the shop for a " + itemName);
            }
            if (walk != WalkerState.ARRIVED) {
                return failedAttempt("No route to the shop (" + walk + ")");
            }
            if (!Rs2Shop.openShop(shopkeeper) || !Rs2Shop.isOpen()) {
                return failedAttempt("Could not open the shop of " + shopkeeper);
            }
            return working("Shop opened");
        }
        if (!Rs2Shop.buyItem(itemId, "1") || !sleepUntil(() -> Rs2Inventory.count(itemId) > before, BUY_TIMEOUT_MS)) {
            return failedAttempt("Could not buy a " + itemName + " (out of stock or coins?)");
        }
        return working("Bought a " + itemName);
    }

    @Override
    public String status() {
        return status;
    }

    private Result working(String what) {
        failedAttempts = 0;
        status = what;
        return Result.WORKING;
    }

    private Result failedAttempt(String reason) {
        failedAttempts++;
        status = reason + " (" + failedAttempts + "/" + MAX_FAILED_ATTEMPTS + ")";
        return failedAttempts < MAX_FAILED_ATTEMPTS ? Result.WORKING : Result.FAILED;
    }
}
