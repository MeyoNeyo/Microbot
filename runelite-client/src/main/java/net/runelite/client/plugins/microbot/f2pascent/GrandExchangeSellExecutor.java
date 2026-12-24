package net.runelite.client.plugins.microbot.f2pascent;

import static net.runelite.client.plugins.microbot.util.Global.sleepUntil;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.plugins.microbot.util.grandexchange.Rs2GrandExchange;
import net.runelite.client.plugins.microbot.util.grandexchange.models.WikiPrice;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;

/**
 * Sells what is carried of a list of items on the Grand Exchange: an offer for each a little below the live
 * price, as many at once as there are slots, then the coins are collected. An item without a live price is
 * not sold. FAILED after {@value #MAX_FAILED_ATTEMPTS} actions in a row that did not land, or when nothing
 * sells for {@link #OFFER_PATIENCE_MS}.
 */
public class GrandExchangeSellExecutor extends ExchangeExecutor {
    private static final long NOT_WAITING = -1;

    /** Item id to its exact name. */
    private final Map<Integer, String> items;
    private final LongSupplier clock;
    private final Supplier<Set<Integer>> offers;
    /** The last offer placed or collected. */
    private long offerSince = NOT_WAITING;

    public GrandExchangeSellExecutor(Map<Integer, String> items) {
        this(items, System::currentTimeMillis, AccountStateReader::sellOffers);
    }

    GrandExchangeSellExecutor(Map<Integer, String> items, LongSupplier clock, Supplier<Set<Integer>> offers) {
        super();
        this.items = Map.copyOf(items);
        this.clock = clock;
        this.offers = offers;
    }

    @Override
    public Result execute(Step step) {
        Set<Integer> offered = offers.get();
        Optional<Integer> next = items.keySet().stream().sorted().filter(id -> Rs2Inventory.count(id) > 0).findFirst();
        if (next.isEmpty() && offered.isEmpty()) {
            offerSince = NOT_WAITING;
            return close("Sold everything there was to sell");
        }
        Optional<Result> opening = open("to sell");
        if (opening.isPresent()) {
            return opening.get();
        }
        if (next.isPresent() && offered.size() < SLOTS) {
            return offer(next.get());
        }
        if (Rs2GrandExchange.hasSoldOffer()) {
            int before = Rs2Inventory.itemQuantity(ItemID.COINS);
            if (!Rs2GrandExchange.collectAllToInventory()
                    || !sleepUntil(() -> Rs2Inventory.itemQuantity(ItemID.COINS) > before, COLLECT_TIMEOUT_MS)) {
                return failedAttempt("Could not collect the coins");
            }
            sleepUntil(() -> !Rs2GrandExchange.hasSoldOffer(), COLLECT_TIMEOUT_MS);
            offerSince = clock.getAsLong();
            return working("Collected " + (Rs2Inventory.itemQuantity(ItemID.COINS) - before) + " coins");
        }
        if (offerSince == NOT_WAITING) {
            offerSince = clock.getAsLong();
        }
        long waited = clock.getAsLong() - offerSince;
        return waited >= OFFER_PATIENCE_MS ? failed("No one bought in " + waited / 1000 + " s")
                : waiting("Waiting for buyers (" + waited / 1000 + " s)");
    }

    private Result offer(int id) {
        String name = items.get(id);
        WikiPrice now = Rs2GrandExchange.getRealTimePrices(id);
        if (now == null || now.sellPrice <= 0) {
            return failedAttempt("No live price for the " + name);
        }
        int price = Math.max(1, now.sellPrice - now.sellPrice * PAST_PRICE_PERCENT / 100);
        int quantity = Rs2Inventory.count(id);
        // Seen in its slot before anything else, as when buying.
        if (!Rs2GrandExchange.sellItem(name, quantity, price)
                || !sleepUntil(() -> offers.get().contains(id), COLLECT_TIMEOUT_MS)) {
            return failedAttempt("Could not offer the " + name + " for sale");
        }
        offerSince = clock.getAsLong();
        return working("Offered " + quantity + " " + name + " for " + price + " gp each");
    }

    @Override
    public void stop() {
        super.stop();
        offerSince = NOT_WAITING;
    }
}
