package net.runelite.client.plugins.microbot.f2pascent;

import static net.runelite.client.plugins.microbot.util.Global.sleepUntil;

import lombok.extern.slf4j.Slf4j;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.plugins.microbot.util.bank.Rs2Bank;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import net.runelite.client.plugins.microbot.util.inventory.Rs2ItemModel;
import net.runelite.client.plugins.microbot.util.shop.Rs2Shop;
import net.runelite.client.plugins.microbot.util.walker.WalkerState;

/**
 * Buys items from a shop, one game action per call: walk to the shop, open it, buy one, and close
 * it once the inventory holds the wanted quantity. An open shop that does not list the item is
 * closed rather than bought from. Each buy counts only when the count goes up; {@value #MAX_FAILED_ATTEMPTS} failed attempts in
 * a row (no route, shop did not open, nothing bought, for example out of coins) end it as FAILED.
 */
@Slf4j
public class ShopBuyExecutor extends AttemptExecutor {
    static final int MAX_FAILED_ATTEMPTS = 3;
    private static final int ARRIVE_DISTANCE = 4;
    private static final int BUY_TIMEOUT_MS = 3000;

    private final WorldPoint shop;
    private final String shopkeeper;
    private final int itemId;
    private final int quantity;
    private final String itemName;
    private int wrongShopCloses;
    private boolean walkUpToCounter;

    public ShopBuyExecutor(WorldPoint shop, String shopkeeper, int itemId, String itemName) {
        this(shop, shopkeeper, itemId, 1, itemName);
    }

    /** Buys one at a time until the inventory holds {@code quantity}. */
    public ShopBuyExecutor(WorldPoint shop, String shopkeeper, int itemId, int quantity, String itemName) {
        super(MAX_FAILED_ATTEMPTS);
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
            Rs2Shop.closeShop();
            return done(quantity == 1 ? "Bought a " + itemName : "Bought " + quantity + " " + itemName);
        }
        if (!Rs2Shop.isOpen()) {
            boolean inSight = !walkUpToCounter && Reach.shopkeeper(shop, shopkeeper);
            if (!inSight) {
                WalkerState walk = approach.step(shop, ARRIVE_DISTANCE);
                if (walk == WalkerState.MOVING) {
                    return walking("the shop for a " + itemName);
                }
                if (walk != WalkerState.ARRIVED) {
                    return failedAttempt("No route to the shop (" + walk + ")");
                }
            }
            if (!Rs2Shop.openShop(shopkeeper) || !Rs2Shop.isOpen()) {
                // In sight but not to be traded with from here (through a window): walk all the way.
                walkUpToCounter = true;
                return failedAttempt("Could not open the shop of " + shopkeeper);
            }
            walkUpToCounter = false;
            return working("Shop opened");
        }
        int stock = Rs2Shop.shopItems.stream().filter(item -> item.getId() == itemId)
                .mapToInt(Rs2ItemModel::getQuantity).max().orElse(-1);
        if (stock < 0) {
            // Another shop is open (a human click, or a quest step left one open): buying here can
            // only fail, so close it and walk on. Counted apart from the other failures because the
            // walk-and-open ticks in between reset those, and a shop that never lists the item must
            // still end the step.
            Rs2Shop.closeShop();
            wrongShopCloses++;
            String closed = "Closed a shop that does not sell a " + itemName
                    + (wrongShopCloses > 1 ? " (" + wrongShopCloses + "/" + MAX_FAILED_ATTEMPTS + ")" : "");
            return wrongShopCloses < MAX_FAILED_ATTEMPTS ? waiting(closed) : failed(closed);
        }
        if (stock == 0) {
            return failedAttempt("The shop is out of " + itemName);
        }
        if (!Rs2Shop.buyItem(itemId, "1") || !sleepUntil(() -> Rs2Inventory.count(itemId) > before, BUY_TIMEOUT_MS)) {
            log.warn(F2paLog.format("buy", "item", itemName, "stock", stock, "coins", Rs2Inventory.itemQuantity(ItemID.COINS),
                    "bankCoins", Rs2Bank.count(ItemID.COINS)));
            return failedAttempt("Could not buy a " + itemName + " (out of stock or coins?)");
        }
        return working("Bought a " + itemName);
    }
}
