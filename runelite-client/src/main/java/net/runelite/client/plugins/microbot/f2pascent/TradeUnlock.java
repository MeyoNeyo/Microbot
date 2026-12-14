package net.runelite.client.plugins.microbot.f2pascent;

import java.util.List;
import java.util.Locale;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.stream.Collectors;
import lombok.Value;

/**
 * The wiki's trade restriction for new accounts: free trading and the Grand Exchange need all of
 * 10 quest points, total level 100 and 20 hours played. The user's manual confirmation wins.
 */
public final class TradeUnlock {
    static final int QUEST_POINTS = 10;
    static final int TOTAL_LEVEL = 100;
    static final int HOURS_PLAYED = 20;

    private TradeUnlock() {
    }

    @Value
    public static class Result {
        Check check;
        /** True when the check comes from the user's "Trading unlocked" tick, not the rules. */
        boolean manual;
        /** One outcome per rule, in the order QP, total level, hours. */
        List<Outcome> rules;
    }

    public static Result evaluate(AccountState state) {
        List<Outcome> rules = List.of(
                new Outcome(Check.of(state.getQuestPoints() >= QUEST_POINTS),
                        "QP " + state.getQuestPoints() + "/" + QUEST_POINTS),
                new Outcome(Check.of(state.getTotalLevel() >= TOTAL_LEVEL),
                        "Total level " + state.getTotalLevel() + "/" + TOTAL_LEVEL),
                hoursRule(state));
        if (state.isTradeConfirmedManually()) {
            return new Result(Check.MET, true, rules);
        }
        Check check = Check.all(rules.stream().map(Outcome::getCheck).collect(Collectors.toList()));
        return new Result(check, false, rules);
    }

    /**
     * Hours played, ASSUMING the ACCOUNT_SUMMARY_PLAYTIME counter is in minutes. The unit is not
     * confirmed; compare with the Account summary tab before trusting it.
     */
    public static OptionalDouble assumedHoursPlayed(AccountState state) {
        OptionalInt raw = state.getPlaytimeRaw();
        return raw.isPresent() ? OptionalDouble.of(raw.getAsInt() / 60.0) : OptionalDouble.empty();
    }

    private static Outcome hoursRule(AccountState state) {
        OptionalDouble hours = assumedHoursPlayed(state);
        if (hours.isEmpty()) {
            return new Outcome(Check.UNKNOWN,
                    "Hours unknown - open Account summary > Time played");
        }
        double h = hours.getAsDouble();
        return new Outcome(Check.of(h >= HOURS_PLAYED),
                String.format(Locale.ROOT, "Hours %.1f/%d (assumed minutes)", h, HOURS_PLAYED));
    }
}
