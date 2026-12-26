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
    /**
     * Offer ceilings per item, well above the going prices: the exchange charges the seller's lower
     * price, but the whole offer's coins must be carried when it is placed.
     */
    static final int IRON_BAR_MAX_PRICE = 500;
    static final int FOOD_MAX_PRICE = 300;
    static final int KNIFE_MAX_PRICE = 300;

    private StepExecutors() {
    }

    /**
     * The words that stay the same however the option is punctuated: sources differ on "Can you make
     * dyes for me(,) please?". Either opening leads to the question about the colour.
     */
    private static GrandExchangeBuyExecutor.Purchase fightGear(int itemId, String name) {
        return new GrandExchangeBuyExecutor.Purchase(itemId, name, 1, F2pRoute.FIGHT_GEAR_PRICES.get(itemId));
    }

    private static TalkBuyExecutor aggieDye(String colour, int dyeId, int quantity, Map<Integer, Integer> perDye) {
        return new TalkBuyExecutor(F2pRoute.AGGIE, "Aggie",
                List.of("make dyes for me", "What could you make for me", "need to make " + colour + " dye",
                        "make me some " + colour + " dye"),
                dyeId, quantity, colour + " dye", perDye);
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
        // After Cook's took the starter pot's flour: one for Prince Ali.
        executors.put(F2pRoute.BUY_POTS,
                new ShopBuyExecutor(F2pRoute.LUMBRIDGE_GENERAL_STORE, "Shop keeper", ItemID.POT_EMPTY, 1, "pot"));
        executors.put(F2pRoute.MILL_FLOUR, new MillFlourExecutor(1));
        executors.put(F2pRoute.SPIN_WOOL, new MakeAtObjectExecutor(F2pRoute.LUMBRIDGE_SPINNING_WHEEL,
                "Spinning wheel", "Spin", ItemID.WOOL, ItemID.BALL_OF_WOOL, 3, "Ball of wool"));
        executors.put(F2pRoute.BANK_FOR_CLAY, new BankItemsExecutor(F2pRoute.VARROCK_DEPOSIT,
                Map.of(ItemID.BRONZE_PICKAXE, 1), "ledger items banked, pickaxe taken"));
        executors.put(F2pRoute.GATHER_CLAY, new GatherExecutor(F2pRoute.VARROCK_SW_MINE,
                GatherExecutor.Source.object("Clay rocks", "Mine"), ItemID.CLAY, 7, "clay"));
        executors.put(F2pRoute.GATHER_GARLIC, new GatherExecutor(F2pRoute.MORGAN_GARLIC_CUPBOARD,
                GatherExecutor.Source.object("Cupboard", "Search", "Open"), ItemID.GARLIC, 1, "garlic"));
        executors.put(F2pRoute.GATHER_REDBERRIES, new GatherExecutor(F2pRoute.VARROCK_REDBERRY_BUSHES,
                GatherExecutor.Source.object("Redberry bush", F2pRoute.REDBERRY_BUSHES_WITH_BERRIES, "Pick-from", "Pick"),
                ItemID.REDBERRIES, 4, "redberries"));
        executors.put(F2pRoute.BUY_PINK_SKIRT,
                new ShopBuyExecutor(F2pRoute.THESSALIA, "Thessalia", ItemID.PINK_SKIRT, "pink skirt"));
        executors.put(F2pRoute.BUY_BEERS, new TalkBuyExecutor(F2pRoute.BLUE_MOON_INN, "Bartender",
                List.of("A glass of your finest ale please."), ItemID.BEER, F2pRoute.BEERS, "beer"));
        executors.put(F2pRoute.GATHER_BUCKETS, new GatherExecutor(F2pRoute.VARROCK_PALACE_BUCKET,
                GatherExecutor.Source.groundItem(), ItemID.BUCKET_EMPTY, 2, "bucket"));
        executors.put(F2pRoute.FILL_BUCKETS, new UseItemOnObjectExecutor(F2pRoute.VARROCK_PALACE_SINK,
                ObjectID.FAI_VARROCK_POSH_SINK, "sink", ItemID.BUCKET_EMPTY, ItemID.BUCKET_WATER, 2, "bucket of water"));
        executors.put(F2pRoute.MAKE_SOFT_CLAY,
                new CombineExecutor(ItemID.BUCKET_WATER, ItemID.CLAY, ItemID.SOFTCLAY, 1, "Soft clay"));
        executors.put(F2pRoute.MAKE_YELLOW_DYE, aggieDye("yellow", ItemID.YELLOWDYE, 2, Map.of(ItemID.ONION, 2)));
        executors.put(F2pRoute.MAKE_RED_DYE, aggieDye("red", ItemID.REDDYE, 1, Map.of(ItemID.REDBERRIES, 3)));
        executors.put(F2pRoute.BUY_ROPE, new ShopBuyExecutor(F2pRoute.NED, "Ned", ItemID.ROPE, "rope"));
        // The shield last: it sells least, and the fights gain the most from the other two.
        executors.put(F2pRoute.BUY_GEAR, new GrandExchangeBuyExecutor(List.of(
                new GrandExchangeBuyExecutor.Purchase(ItemID.MITHRIL_SCIMITAR, "Mithril scimitar", 1, F2pRoute.GEAR_PRICES.get(ItemID.MITHRIL_SCIMITAR)),
                new GrandExchangeBuyExecutor.Purchase(ItemID.AMULET_OF_POWER, "Amulet of power", 1, F2pRoute.GEAR_PRICES.get(ItemID.AMULET_OF_POWER)),
                new GrandExchangeBuyExecutor.Purchase(ItemID.MITHRIL_KITESHIELD, "Mithril kiteshield", 1, F2pRoute.GEAR_PRICES.get(ItemID.MITHRIL_KITESHIELD)))));
        executors.put(F2pRoute.SELL_BONES, new GrandExchangeSellExecutor(F2pRoute.FOR_SALE));
        executors.put(F2pRoute.FARM_BIG_BONES, new FarmLoadsExecutor(F2pRoute.GIANT_FROGS, "Giant frog",
                ItemID.BIG_BONES, F2pRoute.BIG_BONES, "big bones",
                TrainMeleeExecutor.GIANT_FROGS.getLootRadius()));
        executors.put(F2pRoute.BUY_BEADS, new GrandExchangeBuyExecutor(List.of(
                new GrandExchangeBuyExecutor.Purchase(ItemID.RED_BEAD, "Red bead", 1, F2pRoute.BEAD_PRICES.get(ItemID.RED_BEAD)),
                new GrandExchangeBuyExecutor.Purchase(ItemID.YELLOW_BEAD, "Yellow bead", 1, F2pRoute.BEAD_PRICES.get(ItemID.YELLOW_BEAD)),
                new GrandExchangeBuyExecutor.Purchase(ItemID.BLACK_BEAD, "Black bead", 1, F2pRoute.BEAD_PRICES.get(ItemID.BLACK_BEAD)),
                new GrandExchangeBuyExecutor.Purchase(ItemID.WHITE_BEAD, "White bead", 1, F2pRoute.BEAD_PRICES.get(ItemID.WHITE_BEAD)))));
        executors.put(F2pRoute.SELL_TRAINING_BONES, new GrandExchangeSellExecutor(F2pRoute.FOR_SALE));
        executors.put(F2pRoute.BUY_FIGHT_GEAR, new GrandExchangeBuyExecutor(List.of(
                fightGear(ItemID.ADAMANT_SCIMITAR, "Adamant scimitar"), fightGear(ItemID.ADAMANT_PLATEBODY, "Adamant platebody"),
                fightGear(ItemID.ADAMANT_PLATELEGS, "Adamant platelegs"), fightGear(ItemID.ADAMANT_FULL_HELM, "Adamant full helm"),
                fightGear(ItemID.RUNE_SWORD, "Rune shortsword"), fightGear(ItemID.STRENGTH4, "Strength potion(4)"),
                new GrandExchangeBuyExecutor.Purchase(ItemID.LOBSTER, "Lobster", F2pRoute.LOBSTERS, F2pRoute.LOBSTER_PRICE))));
        executors.put(F2pRoute.BUY_MEAT, new GrandExchangeBuyExecutor(List.of(
                new GrandExchangeBuyExecutor.Purchase(ItemID.COOKED_MEAT, "Cooked meat", F2pRoute.MEAT_TO_BUY, F2pRoute.MEAT_PRICE, true))));
        executors.put(F2pRoute.BUY_DRAGON_SLAYER_ITEMS, new GrandExchangeBuyExecutor(List.of(
                new GrandExchangeBuyExecutor.Purchase(ItemID.BOWL_UNFIRED, "Unfired bowl", 1, 500, true),
                new GrandExchangeBuyExecutor.Purchase(ItemID.WIZARDS_MIND_BOMB, "Wizard's mind bomb", 1, 200, true),
                new GrandExchangeBuyExecutor.Purchase(ItemID.LOBSTER_POT, "Lobster pot", 1, 450, true),
                new GrandExchangeBuyExecutor.Purchase(ItemID.SILK, "Silk", 1, 40),
                new GrandExchangeBuyExecutor.Purchase(ItemID.WOODPLANK, "Plank", F2pRoute.PLANKS, 200),
                new GrandExchangeBuyExecutor.Purchase(ItemID.NAILS, "Steel nails", F2pRoute.STEEL_NAILS, 30))));
        executors.put(F2pRoute.BUY_KNIGHTS_SWORD_ITEMS, new GrandExchangeBuyExecutor(List.of(
                new GrandExchangeBuyExecutor.Purchase(ItemID.IRON_BAR, "Iron bar", 2, IRON_BAR_MAX_PRICE),
                new GrandExchangeBuyExecutor.Purchase(ItemID.REDBERRY_PIE, "Redberry pie", 1, FOOD_MAX_PRICE))));
        executors.put(F2pRoute.BUY_SANDWICH_ITEMS, new GrandExchangeBuyExecutor(List.of(
                new GrandExchangeBuyExecutor.Purchase(ItemID.BREAD, "Bread", 1, FOOD_MAX_PRICE),
                new GrandExchangeBuyExecutor.Purchase(ItemID.KNIFE, "Knife", 1, KNIFE_MAX_PRICE))));
        executors.put(F2pRoute.GATHER_COPPER, new GatherExecutor(F2pRoute.VARROCK_SE_MINE,
                GatherExecutor.Source.object("Copper rocks", "Mine"), ItemID.COPPER_ORE, 5, "copper ore"));
        executors.put(F2pRoute.GATHER_TIN, new GatherExecutor(F2pRoute.VARROCK_SE_MINE,
                GatherExecutor.Source.object("Tin rocks", "Mine"), ItemID.TIN_ORE, 1, "tin ore"));
        executors.put(F2pRoute.GATHER_ASHES, new AshesExecutor(F2pRoute.DRAYNOR_BANK_TREES));
        executors.put(F2pRoute.BUY_HAMMER,
                new ShopBuyExecutor(F2pRoute.LUMBRIDGE_GENERAL_STORE, "Shop keeper", ItemID.HAMMER, "hammer"));
        executors.put(F2pRoute.SMELT_BRONZE_BAR, new MakeAtObjectExecutor(F2pRoute.AL_KHARID_FURNACE,
                "Furnace", "Smelt", ItemID.COPPER_ORE, ItemID.BRONZE_BAR, 1, "Bronze bar"));
        executors.put(F2pRoute.TRAIN_COOKING, new CookingTrainer(F2pRoute.COOKING_LEVEL, F2pRoute.FOOD_STOCK, 1));
        executors.put(F2pRoute.COOK_BRUTUS_FOOD, new CookingTrainer(1, F2pRoute.CORSAIR_FOOD, 0));
        executors.put(F2pRoute.COOK_FOOD, new CookingTrainer(1, F2pRoute.CORSAIR_FOOD, 0));
        executors.put(F2pRoute.TRAIN_MINING, new MiningTrainer(F2pRoute.MINING_LEVEL));
        executors.put(F2pRoute.GATHER_IRON, new GatherExecutor(F2pRoute.VARROCK_SE_MINE,
                GatherExecutor.Source.object("Iron rocks", "Mine"), ItemID.IRON_ORE, 2, "iron ore"));
        executors.put(F2pRoute.BUY_MED_HELM,
                new ShopBuyExecutor(F2pRoute.PEKSA, "Peksa", ItemID.BRONZE_MED_HELM, "bronze med helm"));
        executors.put(F2pRoute.BUY_WOAD, new TalkBuyExecutor(F2pRoute.WYSON, "Wyson the gardener",
                List.of("Yes please, I need woad leaves.", "How about 20 coins?"), ItemID.WOADLEAF, 2, "woad leaf"));
        executors.put(F2pRoute.BUY_CHAINBODY,
                new ShopBuyExecutor(F2pRoute.WAYNE, "Wayne", ItemID.IRON_CHAINBODY, "iron chainbody"));
        executors.put(F2pRoute.GATHER_CABBAGE, new GatherExecutor(F2pRoute.FALADOR_CABBAGES,
                GatherExecutor.Source.object("Cabbage", "Pick"), ItemID.CABBAGE, 1, "cabbage"));
        executors.put(F2pRoute.WEAR_BKF_DISGUISE,
                new WearExecutor(List.of(ItemID.BRONZE_MED_HELM, ItemID.IRON_CHAINBODY), "the black knights' disguise"));
        executors.put(F2pRoute.MAKE_BLUE_DYE, aggieDye("blue", ItemID.BLUEDYE, 1, Map.of(ItemID.WOADLEAF, 2)));
        executors.put(F2pRoute.MAKE_ORANGE_DYE,
                new CombineExecutor(ItemID.REDDYE, ItemID.YELLOWDYE, ItemID.ORANGEDYE, 1, "Orange dye"));
        executors.put(F2pRoute.BUY_EYE_OF_NEWT,
                new ShopBuyExecutor(F2pRoute.BETTY, "Betty", ItemID.EYE_OF_NEWT, "eye of newt"));
        // Demon Slayer comes after this training: from Prayer 20 its bones are saved up on the way.
        executors.put(F2pRoute.MELEE_20, new TrainMeleeExecutor(F2pRoute.MELEE_20_TARGETS, F2pRoute.BONES));
        executors.put(F2pRoute.MELEE_30, new TrainMeleeExecutor(TrainMeleeExecutor.GIANT_FROGS, 30));
        // Up to 40: it is over when the bones are there, at whatever level.
        executors.put(F2pRoute.SAVE_BONES, new TrainMeleeExecutor(TrainMeleeExecutor.GIANT_FROGS, 40, F2pRoute.TRAINING_BONES));
        executors.put(F2pRoute.MELEE_40, new TrainMeleeExecutor(TrainMeleeExecutor.GIANT_FROGS, 40));
        // Over when Hitpoints is there, long before 45.
        executors.put(F2pRoute.HITPOINTS_40, new TrainMeleeExecutor(TrainMeleeExecutor.GIANT_FROGS, 45));
        for (Step step : F2pRoute.build()) {
            questOf(step).filter(quest -> QuestHelpers.of(quest).isPresent())
                    .ifPresent(quest -> executors.put(step.getId(), new QuestHelperExecutor(quest)));
        }
        executors.put(F2pRoute.questId(Quest.DEMON_SLAYER), new DemonSlayerExecutor(
                new QuestHelperExecutor(Quest.DEMON_SLAYER),
                new FarmDropExecutor(TrainMeleeExecutor.CHICKEN_PEN, "Chicken", ItemID.BONES, F2pRoute.BONES, "bones")));
        return Map.copyOf(executors);
    }

    /** The quest a quest step or quest part runs through the Quest Helper. */
    static Optional<Quest> questOf(Step step) {
        return Optional.ofNullable(step.getQuest());
    }
}
