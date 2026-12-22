package net.runelite.client.plugins.microbot.f2pascent;

import java.util.List;
import java.util.Locale;
import java.util.OptionalInt;
import java.util.stream.Collectors;
import lombok.Value;

/**
 * The wiki's trade restriction for new accounts: free trading and the Grand Exchange need all of
 * 10 quest points, total level 100 and 20 hours played. The user's manual confirmation wins, and once
 * all were met they stay met.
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
        if (state.isTradeUnlockedBefore()) {
            return new Result(Check.MET, false, rules);
        }
        Check check = Check.all(rules.stream().map(Outcome::getCheck).collect(Collectors.toList()));
        return new Result(check, false, rules);
    }

    /** "5:07" for 307 minutes. */
    static String hoursAndMinutes(int minutes) {
        return String.format(Locale.ROOT, "%d:%02d", minutes / 60, minutes % 60);
    }

    private static Outcome hoursRule(AccountState state) {
        OptionalInt played = state.getPlaytimeMinutes();
        if (played.isEmpty()) {
            return new Outcome(Check.UNKNOWN, "Hours played not read yet");
        }
        int minutes = played.getAsInt();
        return new Outcome(Check.of(minutes >= HOURS_PLAYED * 60),
                "Hours " + hoursAndMinutes(minutes) + "/" + HOURS_PLAYED);
    }
}
