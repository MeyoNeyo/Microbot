package net.runelite.client.plugins.microbot.f2pascent;

import static net.runelite.client.plugins.microbot.util.Global.sleepUntil;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import lombok.AllArgsConstructor;
import lombok.Value;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.plugins.microbot.util.bank.Rs2Bank;
import net.runelite.client.plugins.microbot.util.equipment.Rs2Equipment;
import net.runelite.client.plugins.microbot.util.grandexchange.Rs2GrandExchange;
import net.runelite.client.plugins.microbot.util.grandexchange.models.WikiPrice;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;

/**
 * Buys a list of items on the Grand Exchange (Imp Catcher's beads, The Knight's Sword's iron bars),
 * one game action per call: walk to the exchange, open it, place a buy offer for every item not carried in
 * full, as many at once as there are slots, then wait and collect each into the inventory. An offer is a
 * little above the live price and never above the item's ceiling. Needs coins carried. FAILED after
 * {@value #MAX_FAILED_ATTEMPTS} actions in a row that did not land, or when nothing fills
 * for {@link #OFFER_PATIENCE_MS}.
 */
public class GrandExchangeBuyExecutor extends ExchangeExecutor {
    private static final long NOT_WAITING = -1;

    /** An item to buy: its id to count, its exact name to search for, how many, and the most to pay for one. */
    @Value
    @AllArgsConstructor
    public static class Purchase {
        int itemId;
        String name;
        int quantity;
        int maxPrice;
        /** Hardly traded: the most is offered right away, the exchange takes the cheapest seller anyway. */
        boolean thin;

        public Purchase(int itemId, String name, int quantity, int maxPrice) {
            this(itemId, name, quantity, maxPrice, false);
        }
    }

    /** The exchange may hand over more than one of an item as a note, of no use until a bank changed it. */
    private static final Map<Integer, Integer> NOTES = Map.of(ItemID.IRON_BAR, ItemID.Cert.IRON_BAR,
            ItemID.COOKED_MEAT, ItemID.Cert.COOKED_MEAT, ItemID.WOODPLANK, ItemID.Cert.WOODPLANK,
            ItemID.LOBSTER, ItemID.Cert.LOBSTER);

    private final List<Purchase> purchases;
    private final LongSupplier clock;
    private final Supplier<Set<Integer>> offers;
    /** The last offer placed or collected. */
    private long offerSince = NOT_WAITING;

    public GrandExchangeBuyExecutor(List<Purchase> purchases) {
        this(purchases, System::currentTimeMillis, AccountStateReader::buyOffers);
    }

    GrandExchangeBuyExecutor(List<Purchase> purchases, LongSupplier clock, Supplier<Set<Integer>> offers) {
        super();
        this.purchases = List.copyOf(purchases);
        this.clock = clock;
        this.offers = offers;
    }

    @Override
    public Result execute(Step step) {
        List<Purchase> missing = purchases.stream().filter(p -> owned(p) < p.getQuantity()).collect(Collectors.toList());
        if (missing.isEmpty()) {
            Optional<Purchase> noted = purchases.stream().filter(p -> notes(p) > 0).findFirst();
            if (noted.isPresent()) {
                return bankNotes(noted.get());
            }
            if (Rs2Bank.isOpen()) {
                Rs2Bank.closeBank();
            }
            offerSince = NOT_WAITING;
            return close("Bought all " + purchases.size() + " kinds of item");
        }
        // The bank remembered from the last session can miss what was banked just before it ended.
        if (Rs2Bank.getBankLiveEpoch() == 0) {
            return Rs2Bank.walkToBankAndUseBank() ? working("Looked in the bank before buying")
                    : failedAttempt("Could not look in the bank before buying");
        }
        if (Rs2Bank.isOpen()) {
            Rs2Bank.closeBank();
        }
        Optional<Result> opening = open("for a " + missing.get(0).getName());
        if (opening.isPresent()) {
            return opening.get();
        }
        // Offers from before a restart (or a human's) count: none is placed twice.
        Set<Integer> offered = offers.get();
        Optional<Purchase> next = missing.stream().filter(p -> !offered.contains(p.getItemId())).findFirst();
        if (next.isPresent() && offered.size() < SLOTS) {
            return offer(next.get());
        }
        if (Rs2GrandExchange.hasBoughtOffer()) {
            int before = ownedOf(missing);
            if (!Rs2GrandExchange.collectAllToInventory()
                    || !sleepUntil(() -> ownedOf(missing) > before, COLLECT_TIMEOUT_MS)) {
                return failedAttempt("Could not collect what was bought");
            }
            // The slot clears a moment later; until then it would pass for another filled offer.
            sleepUntil(() -> !Rs2GrandExchange.hasBoughtOffer(), COLLECT_TIMEOUT_MS);
            offerSince = clock.getAsLong();
            return working("Collected what was bought");
        }
        String names = missing.stream().map(Purchase::getName).collect(Collectors.joining(", "));
        if (offerSince == NOT_WAITING) {
            offerSince = clock.getAsLong();
        }
        long waited = clock.getAsLong() - offerSince;
        if (waited >= OFFER_PATIENCE_MS) {
            return failed("No one sold " + names + " in " + waited / 1000 + " s");
        }
        return waiting("Waiting for the offers for " + names + " (" + waited / 1000 + " s)");
    }

    private Result offer(Purchase item) {
        int quantity = item.getQuantity() - owned(item);
        int price = price(item);
        // Seen in its slot before anything else: an offer that shows late must not be placed again.
        if (!Rs2GrandExchange.buyItem(item.getName(), price, quantity)
                || !sleepUntil(() -> offers.get().contains(item.getItemId()), COLLECT_TIMEOUT_MS)) {
            return failedAttempt("Could not place an offer for a " + item.getName() + " (coins?)");
        }
        offerSince = clock.getAsLong();
        return working("Offered " + price + " gp each for " + quantity + " " + item.getName());
    }

    /** {@value #PAST_PRICE_PERCENT}% above what buyers pay now, so it fills soon; the most to pay when that is not known. */
    private static int price(Purchase item) {
        WikiPrice now = Rs2GrandExchange.getRealTimePrices(item.getItemId());
        return item.isThin() || now == null || now.buyPrice <= 0 ? item.getMaxPrice()
                : Math.min(item.getMaxPrice(), now.buyPrice + Math.max(1, now.buyPrice * PAST_PRICE_PERCENT / 100));
    }

    private static int notes(Purchase item) {
        Integer note = NOTES.get(item.getItemId());
        return note == null ? 0 : Rs2Inventory.itemQuantity(note);
    }

    private Result bankNotes(Purchase item) {
        if (!Rs2Bank.isOpen()) {
            if (Rs2GrandExchange.isOpen()) {
                Rs2GrandExchange.closeExchange();
            }
            return Rs2Bank.walkToBankAndUseBank() && Rs2Bank.isOpen() ? working("Bank opened for the notes")
                    : failedAttempt("Could not reach a bank for the notes");
        }
        return Rs2Bank.depositAll(NOTES.get(item.getItemId())) && sleepUntil(() -> notes(item) == 0, COLLECT_TIMEOUT_MS)
                ? working("Banked the notes for " + item.getName()) : failedAttempt("Could not bank the notes");
    }

    private static int ownedOf(List<Purchase> items) {
        return items.stream().mapToInt(GrandExchangeBuyExecutor::owned).sum();
    }

    /** Worn counts: {@link GearKeeper} puts new gear on before the next item is bought. */
    private static int owned(Purchase item) {
        // The quantity too: a stack (steel nails) is one slot.
        return Math.max(Rs2Inventory.count(item.getItemId()), Rs2Inventory.itemQuantity(item.getItemId())) + notes(item) + (Rs2Equipment.isWearing(item.getItemId()) ? 1 : 0);
    }

    @Override
    public void stop() {
        super.stop();
        offerSince = NOT_WAITING;
    }
}
