package net.runelite.client.plugins.microbot.f2pascent;

import static net.runelite.client.plugins.microbot.util.Global.sleepUntil;

import java.util.List;
import java.util.Optional;
import java.util.function.LongSupplier;
import lombok.Value;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.plugins.microbot.util.bank.enums.BankLocation;
import net.runelite.client.plugins.microbot.util.equipment.Rs2Equipment;
import net.runelite.client.plugins.microbot.util.grandexchange.Rs2GrandExchange;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;

/**
 * Buys a list of items on the Grand Exchange (Imp Catcher's beads, The Knight's Sword's iron bars),
 * one game action per call: walk to the exchange, open it, place a buy offer for the first item
 * not carried in full, wait for it, and collect it into the inventory. Each item's offer price is
 * a ceiling: the exchange charges the seller's lower price. Needs coins carried. FAILED after
 * {@value #MAX_FAILED_ATTEMPTS} actions in a row that did not land, or when an offer stays unfilled
 * for {@link #OFFER_PATIENCE_MS}.
 */
public class GrandExchangeBuyExecutor extends AttemptExecutor {
    static final int MAX_FAILED_ATTEMPTS = 3;
    static final WorldPoint GRAND_EXCHANGE = BankLocation.GRAND_EXCHANGE.getWorldPoint();
    private static final int NEAR = 8;
    private static final int ARRIVE_DISTANCE = 5;
    private static final int OPEN_TIMEOUT_MS = 5000;
    private static final int COLLECT_TIMEOUT_MS = 3000;
    static final long OFFER_PATIENCE_MS = 5 * 60_000;

    /** An item to buy: its id to count, its exact name to search for, how many, and the most to pay for one. */
    @Value
    public static class Purchase {
        int itemId;
        String name;
        int quantity;
        int maxPrice;
    }

    private final List<Purchase> purchases;
    private final LongSupplier clock;
    /** Whether an open offer is waited on, and since when. */
    private boolean waiting;
    private long offerSince;

    public GrandExchangeBuyExecutor(List<Purchase> purchases) {
        this(purchases, System::currentTimeMillis);
    }

    GrandExchangeBuyExecutor(List<Purchase> purchases, LongSupplier clock) {
        super(MAX_FAILED_ATTEMPTS);
        this.purchases = List.copyOf(purchases);
        this.clock = clock;
    }

    @Override
    public Result execute(Step step) {
        Optional<Purchase> next = purchases.stream().filter(p -> owned(p) < p.getQuantity()).findFirst();
        if (next.isEmpty()) {
            waiting = false;
            if (Rs2GrandExchange.isOpen()) {
                Rs2GrandExchange.closeExchange();
            }
            return done("Bought all " + purchases.size() + " kinds of item");
        }
        Purchase item = next.get();
        int carried = owned(item);
        if (!Rs2GrandExchange.isOpen()) {
            Optional<Result> walk = walkTo(GRAND_EXCHANGE, NEAR, ARRIVE_DISTANCE,
                    "the Grand Exchange for a " + item.getName());
            if (walk.isPresent()) {
                return walk.get();
            }
            if (!Rs2GrandExchange.openExchange() || !sleepUntil(Rs2GrandExchange::isOpen, OPEN_TIMEOUT_MS)) {
                return failedAttempt("Could not open the Grand Exchange");
            }
            return working("Grand Exchange opened");
        }
        if (Rs2GrandExchange.hasBoughtOffer()) {
            if (!Rs2GrandExchange.collectAllToInventory()
                    || !sleepUntil(() -> owned(item) > carried, COLLECT_TIMEOUT_MS)) {
                return failedAttempt("Could not collect the " + item.getName());
            }
            // The slot clears a moment later; until then it would pass for another open offer.
            sleepUntil(Rs2GrandExchange::isAllSlotsEmpty, COLLECT_TIMEOUT_MS);
            waiting = false;
            return working("Collected a " + item.getName());
        }
        if (!waiting && !Rs2GrandExchange.isAllSlotsEmpty()) {
            // An offer from before a restart (or a human's): wait on it rather than place a second.
            waiting = true;
            offerSince = clock.getAsLong();
        }
        if (waiting) {
            long waited = clock.getAsLong() - offerSince;
            if (waited >= OFFER_PATIENCE_MS) {
                return failed("No one sold a " + item.getName() + " for " + item.getMaxPrice() + " gp in " + waited / 1000 + " s");
            }
            return waiting("Waiting for the offer for a " + item.getName() + " (" + waited / 1000 + " s)");
        }
        int missing = item.getQuantity() - carried;
        if (!Rs2GrandExchange.buyItem(item.getName(), item.getMaxPrice(), missing)) {
            return failedAttempt("Could not place an offer for a " + item.getName() + " (coins? trade unlock?)");
        }
        waiting = true;
        offerSince = clock.getAsLong();
        return working("Offered " + item.getMaxPrice() + " gp each for " + missing + " " + item.getName());
    }

    /** Worn counts: {@link GearKeeper} puts new gear on before the next item is bought. */
    private static int owned(Purchase item) {
        return Rs2Inventory.count(item.getItemId()) + (Rs2Equipment.isWearing(item.getItemId()) ? 1 : 0);
    }

    @Override
    public void stop() {
        super.stop();
        waiting = false;
    }
}
