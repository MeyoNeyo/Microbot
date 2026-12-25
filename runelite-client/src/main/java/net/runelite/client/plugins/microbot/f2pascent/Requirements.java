package net.runelite.client.plugins.microbot.f2pascent;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.Value;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import net.runelite.api.Skill;
import net.runelite.api.gameval.ItemID;

/** The requirement kinds the route uses. */
public final class Requirements {
    private Requirements() {
    }

    public static Requirement questDone(Quest quest) {
        return new QuestDone(quest);
    }

    /** MET once the quest is in progress or finished. */
    public static Requirement questStarted(Quest quest) {
        return new QuestStarted(quest);
    }

    /** MET once the quest's progress value reached {@code stage}, or the quest is finished. */
    public static Requirement questStage(Quest quest, int stage, String what) {
        return new QuestStage(quest, stage, what);
    }

    public static Requirement loadoutReady(Loadout loadout) {
        return new LoadoutReady(loadout);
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

    /** In the inventory itself, for items a step uses on the spot (a spade to dig). */
    public static Requirement itemCarried(int itemId, String name) {
        return itemCarried(itemId, 1, name);
    }

    public static Requirement itemCarried(int itemId, int quantity, String name) {
        return new ItemCarried(itemId, quantity, name);
    }

    /**
     * The summed inventory count of several ids, for an item that changes form while a quest
     * uses it (wool spun into balls, a pot filled with flour).
     */
    public static Requirement itemsCarried(Set<Integer> itemIds, int quantity, String name) {
        return new ItemsCarried(itemIds, quantity, name);
    }

    /** {@link #itemsCarried} counting the bank too, like {@link #itemOwned}. */
    public static Requirement itemsOwned(Set<Integer> itemIds, int quantity, String name) {
        return new ItemsOwned(itemIds, quantity, name);
    }

    /**
     * Owned items counted with a weight each, for an item that may already have been turned into
     * something else: onions count 1, a yellow dye made from two counts 2.
     */
    public static Requirement weightedOwned(Map<Integer, Integer> weights, int quantity, String name) {
        return new WeightedOwned(Map.copyOf(weights), quantity, name);
    }

    /** Not in the inventory, for an item that was dropped once it had no use left. */
    public static Requirement itemNotCarried(int itemId, String name) {
        return new ItemNotCarried(itemId, name);
    }

    /** Worn in any equipment slot, for gear a quest needs on (Black Knights' Fortress's disguise). */
    public static Requirement itemWorn(int itemId, String name) {
        return new ItemWorn(itemId, name);
    }

    public static Requirement tradeUnlocked() {
        return new TradeUnlocked();
    }

    public static Requirement bankKnown() {
        return new BankKnown();
    }

    /** For food: what is eaten during the fight it was made for does not send the route back to cook. */
    public static Requirement inInstance() {
        return new InInstance();
    }

    /** For a purchase made as soon as it can be: MET, so nothing to do, while the coins or the levels are not there. */
    public static Requirement cannotBuyYet(Map<Integer, Integer> prices, int coinsLeftOver, int level) {
        return new CannotBuyYet(Map.copyOf(prices), coinsLeftOver, level);
    }

    /** Coins for what is still missing of these; also MET with an offer open, whose coins are in it already. */
    public static Requirement canPay(Map<Integer, Integer> prices) {
        return new CanPay(Map.copyOf(prices));
    }

    public static Requirement forSale(int itemId) {
        return new ForSale(itemId);
    }

    /** At most this many left in inventory and bank, and none for sale any more. */
    public static Requirement soldDownTo(Set<Integer> itemIds, int left) {
        return new SoldDownTo(Set.copyOf(itemIds), left);
    }

    /** None left in inventory or bank, and none for sale any more. */
    public static Requirement sold(Set<Integer> itemIds) {
        return new Sold(Set.copyOf(itemIds));
    }

    public static Requirement allOf(Requirement... parts) {
        return new AllOf(List.of(parts));
    }

    public static Requirement anyOf(Requirement... options) {
        return new AnyOf(List.of(options));
    }

    @Value
    public static class InInstance implements Requirement {
        @Override
        public Outcome check(AccountState state) {
            return new Outcome(Check.of(state.isInInstance()), "in a fight's own area");
        }
    }

    @Value
    public static class CannotBuyYet implements Requirement {
        Map<Integer, Integer> prices;
        int coinsLeftOver;
        int level;

        @Override
        public Outcome check(AccountState state) {
            int needed = coinsLeftOver + priceOfMissing(prices, state);
            int coins = coins(state);
            String detail = "Coins " + coins + "/" + needed;
            Integer attack = state.getLevels().get(Skill.ATTACK);
            Integer defence = state.getLevels().get(Skill.DEFENCE);
            if (attack == null || defence == null || !state.isBankKnown()) {
                return new Outcome(Check.UNKNOWN, detail + " (not loaded yet)");
            }
            if (prices.keySet().stream().anyMatch(state.getBuyOffers()::contains)) {
                return new Outcome(Check.MISSING, "Offer on the Grand Exchange");
            }
            return new Outcome(Check.of(attack < level || defence < level || coins < needed), detail);
        }
    }

    private static int priceOfMissing(Map<Integer, Integer> prices, AccountState state) {
        return prices.entrySet().stream()
                .filter(item -> !state.getInventory().containsKey(item.getKey()) && !state.getBank().containsKey(item.getKey())
                        && !state.getEquipment().containsValue(item.getKey()))
                .mapToInt(Map.Entry::getValue).sum();
    }

    private static int coins(AccountState state) {
        return state.getInventory().getOrDefault(ItemID.COINS, 0) + state.getBank().getOrDefault(ItemID.COINS, 0);
    }

    @Value
    public static class CanPay implements Requirement {
        Map<Integer, Integer> prices;

        @Override
        public Outcome check(AccountState state) {
            String detail = "Coins " + coins(state) + "/" + priceOfMissing(prices, state);
            if (!state.isBankKnown()) {
                return new Outcome(Check.UNKNOWN, detail + " (bank not loaded yet)");
            }
            return new Outcome(Check.of(prices.keySet().stream().anyMatch(state.getBuyOffers()::contains)
                    || coins(state) >= priceOfMissing(prices, state)), detail);
        }
    }

    @Value
    public static class ForSale implements Requirement {
        int itemId;

        @Override
        public Outcome check(AccountState state) {
            return new Outcome(Check.of(state.getSellOffers().contains(itemId)), "Offered for sale");
        }
    }

    @Value
    public static class SoldDownTo implements Requirement {
        Set<Integer> itemIds;
        int left;

        @Override
        public Outcome check(AccountState state) {
            int owned = sum(state.getInventory(), itemIds) + sum(state.getBank(), itemIds);
            String detail = "To sell " + owned;
            if (!state.isBankKnown()) {
                return new Outcome(Check.UNKNOWN, detail + " (bank not loaded yet)");
            }
            return new Outcome(Check.of(owned <= left && itemIds.stream().noneMatch(state.getSellOffers()::contains)), detail);
        }
    }

    @Value
    public static class Sold implements Requirement {
        Set<Integer> itemIds;

        @Override
        public Outcome check(AccountState state) {
            if (!state.isBankKnown()) {
                return new Outcome(Check.UNKNOWN, "Items to sell (bank not loaded yet)");
            }
            long left = itemIds.stream().filter(id -> state.getInventory().containsKey(id) || state.getBank().containsKey(id)
                    || state.getSellOffers().contains(id)).count();
            return new Outcome(Check.of(left == 0), "Items to sell " + left);
        }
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
    public static class QuestStarted implements Requirement {
        Quest quest;

        @Override
        public Outcome check(AccountState state) {
            QuestState questState = state.getQuests().get(quest);
            if (questState == null) {
                return new Outcome(Check.UNKNOWN, quest.getName() + " (quest state not loaded)");
            }
            return new Outcome(Check.of(questState != QuestState.NOT_STARTED), quest.getName() + " started");
        }
    }

    /**
     * {@code stage} is the Quest Helper's step key for the quest (its varp or varbit value), and
     * {@code what} names the part of the quest that reaching it means is done.
     */
    @Value
    public static class QuestStage implements Requirement {
        Quest quest;
        int stage;
        String what;

        @Override
        public Outcome check(AccountState state) {
            String detail = quest.getName() + ": " + what;
            if (state.getQuests().get(quest) == QuestState.FINISHED) {
                return new Outcome(Check.MET, detail);
            }
            Integer current = state.getQuestStages().get(quest);
            if (current == null) {
                return new Outcome(Check.UNKNOWN, detail + " (stage not loaded)");
            }
            return new Outcome(Check.of(current >= stage), detail + " (stage " + current + "/" + stage + ")");
        }
    }

    /** Every listed slot is filled and the inventory holds only the loadout's carry items. */
    @Value
    public static class LoadoutReady implements Requirement {
        Loadout loadout;

        @Override
        public Outcome check(AccountState state) {
            List<String> missing = new ArrayList<>();
            for (Loadout.Wear wear : loadout.getWear()) {
                if (!state.getEquipment().containsKey(wear.getSlot())) {
                    missing.add("wear " + wear.getName());
                }
            }
            long toBank = state.getInventory().keySet().stream()
                    .filter(id -> !loadout.getCarry().contains(id))
                    .count();
            if (toBank > 0) {
                missing.add("bank " + toBank + " item" + (toBank == 1 ? "" : "s"));
            }
            if (missing.isEmpty()) {
                return new Outcome(Check.MET, "Wearing gear, carrying " + loadout.getCarryName());
            }
            return new Outcome(Check.MISSING, String.join(", ", missing));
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
    public static class ItemWorn implements Requirement {
        int itemId;
        String name;

        @Override
        public Outcome check(AccountState state) {
            return new Outcome(Check.of(state.getEquipment().containsValue(itemId)), name + " worn");
        }
    }

    @Value
    public static class ItemCarried implements Requirement {
        int itemId;
        int quantity;
        String name;

        @Override
        public Outcome check(AccountState state) {
            int carried = state.getInventory().getOrDefault(itemId, 0);
            String detail = quantity == 1 ? name + " carried" : name + " " + carried + "/" + quantity + " carried";
            return new Outcome(Check.of(carried >= quantity), detail);
        }
    }

    @Value
    public static class ItemsCarried implements Requirement {
        Set<Integer> itemIds;
        int quantity;
        String name;

        @Override
        public Outcome check(AccountState state) {
            int carried = sum(state.getInventory(), itemIds);
            return new Outcome(Check.of(carried >= quantity), name + " " + carried + "/" + quantity + " carried");
        }
    }

    /** Like {@link ItemOwned}: while the bank is unknown a shortfall is UNKNOWN. */
    @Value
    public static class ItemsOwned implements Requirement {
        Set<Integer> itemIds;
        int quantity;
        String name;

        @Override
        public Outcome check(AccountState state) {
            int owned = sum(state.getInventory(), itemIds) + (state.isBankKnown() ? sum(state.getBank(), itemIds) : 0);
            String detail = name + " " + owned + "/" + quantity;
            if (owned >= quantity) {
                return new Outcome(Check.MET, detail);
            }
            return new Outcome(state.isBankKnown() ? Check.MISSING : Check.UNKNOWN, detail);
        }
    }

    /** Like {@link ItemsOwned}, each item counted {@code weight} times. */
    @Value
    public static class WeightedOwned implements Requirement {
        Map<Integer, Integer> weights;
        int quantity;
        String name;

        @Override
        public Outcome check(AccountState state) {
            int owned = weights.entrySet().stream().mapToInt(e -> e.getValue()
                    * (state.getInventory().getOrDefault(e.getKey(), 0)
                    + (state.isBankKnown() ? state.getBank().getOrDefault(e.getKey(), 0) : 0))).sum();
            String detail = name + " " + owned + "/" + quantity;
            if (owned >= quantity) {
                return new Outcome(Check.MET, detail);
            }
            return new Outcome(state.isBankKnown() ? Check.MISSING : Check.UNKNOWN, detail);
        }
    }

    private static int sum(Map<Integer, Integer> counts, Set<Integer> itemIds) {
        return itemIds.stream().mapToInt(id -> counts.getOrDefault(id, 0)).sum();
    }

    @Value
    public static class ItemNotCarried implements Requirement {
        int itemId;
        String name;

        @Override
        public Outcome check(AccountState state) {
            return new Outcome(Check.of(!state.getInventory().containsKey(itemId)), name + " dropped");
        }
    }

    @Value
    public static class TradeUnlocked implements Requirement {
        @Override
        public Outcome check(AccountState state) {
            TradeUnlock.Result trade = TradeUnlock.evaluate(state);
            if (trade.getCheck() == Check.MISSING) {
                return new Outcome(Check.MISSING, "trade: " + trade.getRules().stream()
                        .filter(rule -> rule.getCheck() == Check.MISSING)
                        .map(Outcome::getDetail)
                        .collect(Collectors.joining(", ")));
            }
            return new Outcome(trade.getCheck(),
                    trade.getCheck() == Check.MET ? "Trading unlocked" : "Time played: not read yet");
        }
    }

    /** MET once the bank mirror holds a snapshot, live or restored from an earlier session. */
    @Value
    public static class BankKnown implements Requirement {
        @Override
        public Outcome check(AccountState state) {
            return state.isBankKnown()
                    ? new Outcome(Check.MET, "Bank opened")
                    : new Outcome(Check.MISSING, "Bank not opened");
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
