package net.runelite.client.plugins.microbot.f2pascent;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.runelite.api.Quest;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.ObjectID;

/** Which executor carries out which route step, by step id. A step without one is shown, not run. */
public final class StepExecutors {
    /** Offer ceiling per bead; the exchange charges the seller's lower price. */
    static final int BEAD_MAX_PRICE = 1000;

    private StepExecutors() {
    }

    /**
     * New executors each time, so a restarted runner starts with clean attempt counts. Every quest
     * step and quest part whose quest has a built-in Quest Helper runs through it.
     */
    public static Map<String, StepExecutor> create() {
        Map<String, StepExecutor> executors = new HashMap<>();
        executors.put(F2pRoute.BANK_SNAPSHOT, new BankSnapshotExecutor());
        executors.put(F2pRoute.STARTER_KIT, new LoadoutExecutor(F2pRoute.STARTER_LOADOUT));
        executors.put(F2pRoute.BUY_SPADE,
                new ShopBuyExecutor(F2pRoute.LUMBRIDGE_GENERAL_STORE, "Shop keeper", ItemID.SPADE, "spade"));
        executors.put(F2pRoute.GATHER_WOOL, new GatherExecutor(F2pRoute.FRED_SHEEP_FIELD,
                GatherExecutor.Source.npc("Sheep", F2pRoute.UNSHEARED_SHEEP, "Shear"), ItemID.WOOL, 3, "wool"));
        executors.put(F2pRoute.GATHER_ONIONS, new GatherExecutor(F2pRoute.FRED_ONION_FIELD,
                GatherExecutor.Source.object("Onion", "Pick"), ItemID.ONION, 5, "onion"));
        executors.put(F2pRoute.DROP_SHEARS, new DropExecutor(ItemID.SHEARS, "shears"));
        // After Cook's took the starter pot's flour: three for the ledger.
        executors.put(F2pRoute.BUY_POTS,
                new ShopBuyExecutor(F2pRoute.LUMBRIDGE_GENERAL_STORE, "Shop keeper", ItemID.POT_EMPTY, 3, "pot"));
        executors.put(F2pRoute.MILL_FLOUR, new MillFlourExecutor(3));
        executors.put(F2pRoute.SPIN_WOOL, new MakeAtObjectExecutor(F2pRoute.LUMBRIDGE_SPINNING_WHEEL,
                "Spinning wheel", "Spin", ItemID.WOOL, ItemID.BALL_OF_WOOL, 3, "Ball of wool"));
        executors.put(F2pRoute.BANK_FOR_CLAY, new BankItemsExecutor(F2pRoute.VARROCK_DEPOSIT,
                Map.of(ItemID.BRONZE_PICKAXE, 1), "ledger items banked, pickaxe taken"));
        executors.put(F2pRoute.GATHER_CLAY, new GatherExecutor(F2pRoute.VARROCK_SW_MINE,
                GatherExecutor.Source.object("Clay rocks", "Mine"), ItemID.CLAY, 7, "clay"));
        executors.put(F2pRoute.GATHER_GARLIC, new GatherExecutor(F2pRoute.MORGAN_GARLIC_CUPBOARD,
                GatherExecutor.Source.object("Cupboard", "Search", "Open"), ItemID.GARLIC, 1, "garlic"));
        executors.put(F2pRoute.GATHER_REDBERRIES, new GatherExecutor(F2pRoute.VARROCK_REDBERRY_BUSHES,
                GatherExecutor.Source.object("Redberry bush", "Pick-from", "Pick"), ItemID.REDBERRIES, 5, "redberries"));
        executors.put(F2pRoute.BUY_PINK_SKIRT,
                new ShopBuyExecutor(F2pRoute.THESSALIA, "Thessalia", ItemID.PINK_SKIRT, "pink skirt"));
        executors.put(F2pRoute.BUY_BEERS, new TalkBuyExecutor(F2pRoute.BLUE_MOON_INN, "Bartender",
                List.of("A glass of your finest ale please."), ItemID.BEER, 3, "beer"));
        executors.put(F2pRoute.GATHER_BUCKETS, new GatherExecutor(F2pRoute.VARROCK_PALACE_BUCKET,
                GatherExecutor.Source.groundItem(), ItemID.BUCKET_EMPTY, 2, "bucket"));
        executors.put(F2pRoute.FILL_BUCKETS, new UseItemOnObjectExecutor(F2pRoute.VARROCK_PALACE_SINK,
                ObjectID.FAI_VARROCK_POSH_SINK, "sink", ItemID.BUCKET_EMPTY, ItemID.BUCKET_WATER, 2, "bucket of water"));
        executors.put(F2pRoute.GATHER_PIE_DISH, new GatherExecutor(F2pRoute.VARROCK_PALACE_KITCHEN,
                GatherExecutor.Source.groundItem(), ItemID.PIEDISH, 1, "pie dish"));
        executors.put(F2pRoute.MAKE_SOFT_CLAY,
                new CombineExecutor(ItemID.BUCKET_WATER, ItemID.CLAY, ItemID.SOFTCLAY, 1, "Soft clay"));
        executors.put(F2pRoute.MAKE_YELLOW_DYE, new TalkBuyExecutor(F2pRoute.AGGIE, "Aggie",
                List.of("Can you make dyes for me please?", "What do you need to make yellow dye?",
                        "Okay, make me some yellow dye please."),
                ItemID.YELLOWDYE, 2, "yellow dye", Map.of(ItemID.ONION, 2)));
        executors.put(F2pRoute.MAKE_RED_DYE, new TalkBuyExecutor(F2pRoute.AGGIE, "Aggie",
                List.of("Can you make dyes for me please?", "What do you need to make red dye?",
                        "Okay, make me some red dye please."),
                ItemID.REDDYE, 1, "red dye", Map.of(ItemID.REDBERRIES, 3)));
        executors.put(F2pRoute.BUY_ROPE, new ShopBuyExecutor(F2pRoute.NED, "Ned", ItemID.ROPE, "rope"));
        executors.put(F2pRoute.BUY_BEADS, new GrandExchangeBuyExecutor(List.of(
                new GrandExchangeBuyExecutor.Purchase(ItemID.RED_BEAD, "Red bead"),
                new GrandExchangeBuyExecutor.Purchase(ItemID.YELLOW_BEAD, "Yellow bead"),
                new GrandExchangeBuyExecutor.Purchase(ItemID.BLACK_BEAD, "Black bead"),
                new GrandExchangeBuyExecutor.Purchase(ItemID.WHITE_BEAD, "White bead")), BEAD_MAX_PRICE));
        for (Step step : F2pRoute.build()) {
            questOf(step).filter(quest -> QuestHelpers.of(quest).isPresent())
                    .ifPresent(quest -> executors.put(step.getId(), new QuestHelperExecutor(quest)));
        }
        return Map.copyOf(executors);
    }

    /** The quest a quest step or quest part runs through the Quest Helper. */
    static Optional<Quest> questOf(Step step) {
        return Optional.ofNullable(step.getQuest());
    }
}
