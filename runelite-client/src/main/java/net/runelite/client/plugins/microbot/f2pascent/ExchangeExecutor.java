package net.runelite.client.plugins.microbot.f2pascent;

import static net.runelite.client.plugins.microbot.util.Global.sleepUntil;

import java.util.Optional;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.plugins.microbot.util.bank.enums.BankLocation;
import net.runelite.client.plugins.microbot.util.grandexchange.Rs2GrandExchange;

/** What buying and selling on the Grand Exchange share: getting there, opening it, and its limits. */
abstract class ExchangeExecutor extends AttemptExecutor {
    static final int MAX_FAILED_ATTEMPTS = 3;
    static final WorldPoint GRAND_EXCHANGE = BankLocation.GRAND_EXCHANGE.getWorldPoint();
    static final long OFFER_PATIENCE_MS = 5 * 60_000;
    /** A free account has three. */
    protected static final int SLOTS = 3;
    /** How far an offer goes past the live price, so it fills soon. */
    protected static final int PAST_PRICE_PERCENT = 5;
    protected static final int COLLECT_TIMEOUT_MS = 3000;
    private static final int NEAR = 8;
    private static final int ARRIVE_DISTANCE = 5;
    private static final int OPEN_TIMEOUT_MS = 5000;

    protected ExchangeExecutor() {
        super(MAX_FAILED_ATTEMPTS);
    }

    /** One action towards an open exchange; empty once it is open. */
    protected final Optional<Result> open(String purpose) {
        if (Rs2GrandExchange.isOpen()) {
            return Optional.empty();
        }
        Optional<Result> walk = walkTo(GRAND_EXCHANGE, NEAR, ARRIVE_DISTANCE, "the Grand Exchange " + purpose);
        if (walk.isPresent()) {
            return walk;
        }
        return Optional.of(Rs2GrandExchange.openExchange() && sleepUntil(Rs2GrandExchange::isOpen, OPEN_TIMEOUT_MS)
                ? working("Grand Exchange opened") : failedAttempt("Could not open the Grand Exchange"));
    }

    protected final Result close(String result) {
        if (Rs2GrandExchange.isOpen()) {
            Rs2GrandExchange.closeExchange();
        }
        return done(result);
    }
}
