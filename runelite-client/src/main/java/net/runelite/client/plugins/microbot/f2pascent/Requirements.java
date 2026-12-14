package net.runelite.client.plugins.microbot.f2pascent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.Value;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import net.runelite.api.Skill;

/** The requirement kinds the route uses. */
public final class Requirements {
    private Requirements() {
    }

    public static Requirement questDone(Quest quest) {
        return new QuestDone(quest);
    }

    public static Requirement skillAtLeast(Skill skill, int level) {
        return new SkillAtLeast(skill, level);
    }

    public static Requirement questPointsAtLeast(int points) {
        return new QuestPointsAtLeast(points);
    }

    public static Requirement itemOwned(int itemId, int quantity, String name) {
        return new ItemOwned(itemId, quantity, name);
    }

    public static Requirement tradeUnlocked() {
        return new TradeUnlocked();
    }

    public static Requirement bankKnown() {
        return new BankKnown();
    }

    public static Requirement allOf(Requirement... parts) {
        return new AllOf(List.of(parts));
    }

    public static Requirement anyOf(Requirement... options) {
        return new AnyOf(List.of(options));
    }

    @Value
    public static class QuestDone implements Requirement {
        Quest quest;

        @Override
        public Outcome check(AccountState state) {
            QuestState questState = state.getQuests().get(quest);
            if (questState == null) {
                return new Outcome(Check.UNKNOWN, quest.getName() + " (quest state not loaded)");
            }
            return new Outcome(Check.of(questState == QuestState.FINISHED), quest.getName());
        }
    }

    @Value
    public static class SkillAtLeast implements Requirement {
        Skill skill;
        int level;

        @Override
        public Outcome check(AccountState state) {
            Integer current = state.getLevels().get(skill);
            if (current == null) {
                return new Outcome(Check.UNKNOWN, skill.getName() + " ?/" + level);
            }
            return new Outcome(Check.of(current >= level), skill.getName() + " " + current + "/" + level);
        }
    }

    @Value
    public static class QuestPointsAtLeast implements Requirement {
        int points;

        @Override
        public Outcome check(AccountState state) {
            int current = state.getQuestPoints();
            return new Outcome(Check.of(current >= points), "QP " + current + "/" + points);
        }
    }

    /** Counts inventory plus bank. While the bank is unknown a shortfall is UNKNOWN, not MISSING. */
    @Value
    public static class ItemOwned implements Requirement {
        int itemId;
        int quantity;
        String name;

        @Override
        public Outcome check(AccountState state) {
            int owned = state.getInventory().getOrDefault(itemId, 0);
            if (state.isBankKnown()) {
                owned += state.getBank().getOrDefault(itemId, 0);
            }
            String detail = name + " " + owned + "/" + quantity;
            if (owned >= quantity) {
                return new Outcome(Check.MET, detail);
            }
            if (!state.isBankKnown()) {
                return new Outcome(Check.UNKNOWN, detail + " (bank not loaded yet)");
            }
            return new Outcome(Check.MISSING, detail);
        }
    }

    @Value
    public static class TradeUnlocked implements Requirement {
        @Override
        public Outcome check(AccountState state) {
            return new Outcome(TradeUnlock.evaluate(state).getCheck(), "Trading unlocked");
        }
    }

    /** MET once the bank mirror holds a snapshot, live or restored from an earlier session. */
    @Value
    public static class BankKnown implements Requirement {
        @Override
        public Outcome check(AccountState state) {
            return state.isBankKnown()
                    ? new Outcome(Check.MET, "Bank opened")
                    : new Outcome(Check.MISSING, "Bank never opened in this client");
        }
    }

    /** Detail lists the parts not yet met, or all parts once everything is met. */
    @Value
    public static class AllOf implements Requirement {
        List<Requirement> parts;

        @Override
        public Outcome check(AccountState state) {
            List<Outcome> outcomes = checkAll(parts, state);
            Check check = Check.all(map(outcomes, Outcome::getCheck));
            return new Outcome(check, join(outcomes, check, ", "));
        }
    }

    /** Detail lists the options joined with "or" until one is met. */
    @Value
    public static class AnyOf implements Requirement {
        List<Requirement> options;

        @Override
        public Outcome check(AccountState state) {
            List<Outcome> outcomes = checkAll(options, state);
            Check check = Check.any(map(outcomes, Outcome::getCheck));
            if (check == Check.MET) {
                return outcomes.stream().filter(o -> o.getCheck() == Check.MET).findFirst().orElseThrow();
            }
            return new Outcome(check, join(outcomes, Check.MET, " or "));
        }
    }

    private static List<Outcome> checkAll(List<Requirement> requirements, AccountState state) {
        return map(requirements, r -> r.check(state));
    }

    private static <A, B> List<B> map(List<A> items, Function<A, B> f) {
        List<B> out = new ArrayList<>(items.size());
        for (A item : items) {
            out.add(f.apply(item));
        }
        return out;
    }

    /** When {@code overall} is MET every detail is shown; otherwise only the ones not met. */
    private static String join(List<Outcome> outcomes, Check overall, String separator) {
        return outcomes.stream()
                .filter(o -> overall == Check.MET || o.getCheck() != Check.MET)
                .map(Outcome::getDetail)
                .collect(Collectors.joining(separator));
    }
}
