package net.runelite.client.plugins.microbot.f2pascent;

import static net.runelite.client.plugins.microbot.f2pascent.Requirements.canPay;
import static net.runelite.client.plugins.microbot.f2pascent.Requirements.forSale;
import static net.runelite.client.plugins.microbot.f2pascent.Requirements.sold;
import static net.runelite.client.plugins.microbot.f2pascent.Requirements.soldDownTo;
import static net.runelite.client.plugins.microbot.f2pascent.Requirements.allOf;
import static net.runelite.client.plugins.microbot.f2pascent.Requirements.anyOf;
import static net.runelite.client.plugins.microbot.f2pascent.Requirements.bankKnown;
import static net.runelite.client.plugins.microbot.f2pascent.Requirements.cannotBuyYet;
import static net.runelite.client.plugins.microbot.f2pascent.Requirements.inInstance;
import static net.runelite.client.plugins.microbot.f2pascent.Requirements.itemCarried;
import static net.runelite.client.plugins.microbot.f2pascent.Requirements.itemNotCarried;
import static net.runelite.client.plugins.microbot.f2pascent.Requirements.itemWorn;
import static net.runelite.client.plugins.microbot.f2pascent.Requirements.itemOwned;
import static net.runelite.client.plugins.microbot.f2pascent.Requirements.itemsCarried;
import static net.runelite.client.plugins.microbot.f2pascent.Requirements.itemsOwned;
import static net.runelite.client.plugins.microbot.f2pascent.Requirements.loadoutReady;
import static net.runelite.client.plugins.microbot.f2pascent.Requirements.questDone;
import static net.runelite.client.plugins.microbot.f2pascent.Requirements.questPointsAtLeast;
import static net.runelite.client.plugins.microbot.f2pascent.Requirements.questStage;
import static net.runelite.client.plugins.microbot.f2pascent.Requirements.questStarted;
import static net.runelite.client.plugins.microbot.f2pascent.Requirements.skillAtLeast;
import static net.runelite.client.plugins.microbot.f2pascent.Requirements.weightedOwned;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import net.runelite.api.EquipmentInventorySlot;
import net.runelite.api.Quest;
import net.runelite.api.Skill;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.NpcID;
import net.runelite.api.gameval.ObjectID;

/**
 * The free-to-play route from docs/fork/f2p-route.md (sections 3, 4 and phase 6) as data, with
 * quest block A ordered as the trips of docs/fork/f2p-ascent-steps.md.
 * Shield of Arrav is skipped: it needs a second player.
 */
public final class F2pRoute {
    public static final String BANK_SNAPSHOT = "bank-snapshot";
    public static final String STARTER_KIT = "starter-kit";
    public static final String BUY_SPADE = "buy-spade";
    /** Where the spade for X Marks the Spot and Pirate's Treasure is bought. */
    static final WorldPoint LUMBRIDGE_GENERAL_STORE = new WorldPoint(3212, 3247, 0);

    // Ledger steps (docs/fork/f2p-ascent-steps.md section 2). Spots come from the Quest Helper's
    // own steps where it has them (sheep, garlic cupboard, Thessalia); onions and redberries are
    // the wiki's fields, not yet checked in game.
    public static final String GATHER_WOOL = "gather-wool";
    public static final String GATHER_ONIONS = "gather-onions";
    public static final String DROP_SHEARS = "drop-shears";
    public static final String GATHER_GARLIC = "gather-garlic";
    public static final String GATHER_REDBERRIES = "gather-redberries";
    public static final String BUY_PINK_SKIRT = "buy-pink-skirt";
    public static final String BUY_POTS = "buy-pots";
    public static final String MILL_FLOUR = "mill-flour";
    public static final String SPIN_WOOL = "spin-wool";
    public static final String BANK_FOR_CLAY = "bank-for-clay";
    public static final String GATHER_CLAY = "gather-clay";
    // Items the Quest Helper only lists as requirements and never fetches (it is told not to:
    // its fetching goes through the Grand Exchange), picked up where the route passes anyway.
    // Steps it does carry out itself (Ned's wig, Aggie's paste, Demon Slayer's bucket) are not here.
    public static final String BUY_BEERS = "buy-beers";
    public static final String GATHER_BUCKETS = "gather-buckets";
    public static final String FILL_BUCKETS = "fill-buckets";
    public static final String MAKE_SOFT_CLAY = "make-soft-clay";
    public static final String MAKE_YELLOW_DYE = "make-yellow-dye";
    public static final String MAKE_RED_DYE = "make-red-dye";
    public static final String BUY_ROPE = "buy-rope";
    public static final String BUY_BEADS = "buy-beads";
    public static final String BUY_KNIGHTS_SWORD_ITEMS = "buy-knights-sword-items";
    public static final String BUY_SANDWICH_ITEMS = "buy-sandwich-items";
    public static final String GATHER_COPPER = "gather-copper";
    public static final String GATHER_TIN = "gather-tin";
    public static final String GATHER_ASHES = "gather-ashes";
    public static final String BUY_HAMMER = "buy-hammer";
    public static final String SMELT_BRONZE_BAR = "smelt-bronze-bar";
    public static final String TRAIN_COOKING = "train-cooking";
    public static final String COOK_FOOD = "cook-food";
    public static final String FARM_BIG_BONES = "farm-big-bones";
    public static final String BUY_MEAT = "buy-cooked-meat";
    public static final String BUY_DRAGON_SLAYER_ITEMS = "buy-dragon-slayer-items";
    public static final String SELL_TRAINING_BONES = "sell-training-bones";
    public static final String SAVE_BONES = "train-and-save-bones";
    public static final String BUY_FIGHT_GEAR = "buy-fight-gear";
    public static final String MELEE_40 = "melee-40";
    public static final String HITPOINTS_40 = "hitpoints-40";
    public static final String SELL_BONES = "sell-big-bones";
    public static final String BUY_GEAR = "buy-gear";
    public static final String COOK_BRUTUS_FOOD = "cook-brutus-food";
    public static final String TRAIN_MINING = "train-mining";
    public static final String GATHER_IRON = "gather-iron";
    public static final String BUY_MED_HELM = "buy-bronze-med-helm";
    public static final String BUY_WOAD = "buy-woad";
    public static final String BUY_CHAINBODY = "buy-iron-chainbody";
    public static final String GATHER_CABBAGE = "gather-cabbage";
    /** The quest's stage once the potion is ruined; until then a cabbage lost in a death is picked again. */
    static final int BKF_CABBAGE_USED = 3;
    public static final String WEAR_BKF_DISGUISE = "wear-bkf-disguise";
    public static final String MAKE_BLUE_DYE = "make-blue-dye";
    public static final String MAKE_ORANGE_DYE = "make-orange-dye";
    public static final String BUY_EYE_OF_NEWT = "buy-eye-of-newt";
    /** Cooking for The Knight's Sword; the cooked meat is the route's food, one burnt piece is Witch's Potion's. */
    static final int COOKING_LEVEL = 10;
    /** Cooked meat after the training: Vampyre Slayer, Demon Slayer and The Ides of Milk eat from it. */
    static final int FOOD_STOCK = 20;
    /** Cooked meat before The Ides of Milk (Brutus) and The Corsair Curse (Ithoi is level 34). */
    static final int CORSAIR_FOOD = 12;
    /** Mining for Doric's iron (15) covers The Knight's Sword's 10. */
    static final int MINING_LEVEL = 15;
    /** Demon Slayer: Traiborn's 25 bones for the third key. */
    static final int BONES = 25;
    public static final String MELEE_20 = "melee-20";
    public static final String MELEE_30 = "melee-30";
    /** The melee gate before Vampyre Slayer, whose reward is Attack experience. */
    static final Map<Skill, Integer> MELEE_20_TARGETS = Map.of(Skill.STRENGTH, 20, Skill.ATTACK, 15,
            Skill.DEFENCE, 20);
    /** Prince Ali's 3 and Vampyre Slayer's 1 (for Dr. Harlow). */
    static final int BEERS = 4;
    /** Buckets count full or empty, so filling them does not undo the pick-up. */
    static final Set<Integer> BUCKETS = Set.of(ItemID.BUCKET_EMPTY, ItemID.BUCKET_WATER);
    /** Clay counts soft too, so making the key print's soft clay does not undo the mining. */
    static final Set<Integer> CLAY_OR_SOFT = Set.of(ItemID.CLAY, ItemID.SOFTCLAY);
    /** Onions count also once Aggie made them into yellow dye (2 each), so the dyes do not undo the picking. */
    static final Map<Integer, Integer> ONIONS_OR_DYE = Map.of(ItemID.ONION, 1, ItemID.YELLOWDYE, 2,
            ItemID.ORANGEDYE, 2);
    /** Redberries count also once made into red dye (3 each), and on into orange dye and orange goblin mail. */
    static final Map<Integer, Integer> REDBERRIES_OR_DYE = Map.of(ItemID.REDBERRIES, 1, ItemID.REDDYE, 3,
            ItemID.ORANGEDYE, 3, ItemID.GOBLIN_ARMOUR_ORANGE, 3);
    /** Red dye counts on as orange dye and orange goblin mail, so Goblin Diplomacy's dyeing does not undo it. */
    static final Set<Integer> RED_DYE_ONWARDS = Set.of(ItemID.REDDYE, ItemID.ORANGEDYE, ItemID.GOBLIN_ARMOUR_ORANGE);
    /** Woad counts on as blue dye (2 leaves each) and as blue goblin mail. */
    static final Map<Integer, Integer> WOAD_ONWARDS = Map.of(ItemID.WOADLEAF, 1, ItemID.BLUEDYE, 2,
            ItemID.GOBLIN_ARMOUR_DARKBLUE, 2);
    /** Imp Catcher's beads, bought on the Grand Exchange: imps drop them too rarely to farm. */
    static final List<Integer> BEADS = List.of(ItemID.RED_BEAD, ItemID.YELLOW_BEAD, ItemID.BLACK_BEAD,
            ItemID.WHITE_BEAD);
    /** The most to pay for each bead: about 10% above the live prices of 2026-12-25 (1108, 1185, 936, 1098). */
    static final Map<Integer, Integer> BEAD_PRICES = Map.of(ItemID.RED_BEAD, 1200, ItemID.YELLOW_BEAD, 1300,
            ItemID.BLACK_BEAD, 1030, ItemID.WHITE_BEAD, 1300);
    /** Two full inventories (the user's choice): the training packer leaves nothing else in them. */
    static final int BIG_BONES = 56;
    /** For The Corsair Curse and Below Ice Mountain. */
    static final int MEAT_TO_BUY = 20;
    static final int MEAT_PRICE = 65;
    static final int STEEL_NAILS = 90;
    static final int PLANKS = 3;
    /** 10,000 for Wormbrain's map piece and 2,000 for Klarense's ship. */
    static final int DRAGON_SLAYER_COINS = 12_000;
    /** The most each kind costs together, well above the live prices of 2026-12-25: some hardly trade. */
    static final Map<Integer, Integer> DRAGON_SLAYER_PRICES = Map.of(ItemID.BOWL_UNFIRED, 500, ItemID.WIZARDS_MIND_BOMB, 200,
            ItemID.LOBSTER_POT, 450, ItemID.SILK, 40, ItemID.WOODPLANK, PLANKS * 200, ItemID.NAILS, STEEL_NAILS * 30);
    /** Five inventories (the user's plan) pay for the adamant gear, the rune shortsword and Dragon Slayer I itself. */
    static final int TRAINING_BONES = 5 * 28;
    /** Fewer than this is what the training is about to bury, no load to sell. */
    static final int LOAD = 28;
    static final int LOBSTERS = 40;
    static final int LOBSTER_PRICE = 95;
    /**
     * All that is needed up to Elvarg, bought in one visit and worn from the bank as the levels come (the user's plan):
     * the most to pay for each, about 10% above the live prices of 2026-12-25. The rune shortsword stabs, which Elvarg
     * defends worst against, and costs less than the scimitar.
     */
    static final Map<Integer, Integer> FIGHT_GEAR_PRICES = Map.of(ItemID.ADAMANT_SCIMITAR, 1750, ItemID.ADAMANT_FULL_HELM, 2100,
            ItemID.ADAMANT_PLATEBODY, 10300, ItemID.ADAMANT_PLATELEGS, 3800, ItemID.RUNE_SWORD, 13600,
            ItemID.LOBSTER, LOBSTERS * LOBSTER_PRICE, ItemID.STRENGTH4, 150);
    /** Room to start a load with. */
    static final int BIG_BONES_LOAD = 15;
    /** Not among what a new account may not sell. */
    static final Map<Integer, String> FOR_SALE = Map.of(ItemID.BIG_BONES, "Big bones");
    /** In the middle of the giant frogs of Lumbridge Swamp: one of their spawns on the OSRS Wiki's map. */
    static final WorldPoint GIANT_FROGS = new WorldPoint(3200, 3177, 0);
    /** Pots count in either form, so filling one with flour does not undo the purchase. */
    static final Set<Integer> POTS = Set.of(ItemID.POT_EMPTY, ItemID.POT_FLOUR);
    /** Wool counts in either form, so spinning it does not undo the shearing. */
    static final Set<Integer> WOOL_OR_BALLS = Set.of(ItemID.WOOL, ItemID.BALL_OF_WOOL);
    /** Sheep Shearer's progress value once Fred has taken at least one ball (1 = started). */
    static final int SHEEP_SHEARER_BALLS_GIVEN = 2;
    /** Ledger items banked in Varrock; Prince Ali comes much later. */
    static final Set<Integer> VARROCK_DEPOSIT = Set.of(ItemID.POT_FLOUR, ItemID.BALL_OF_WOOL, ItemID.ONION,
            ItemID.GARLIC, ItemID.BEER);
    static final WorldPoint LUMBRIDGE_WHEAT_FIELD = new WorldPoint(3161, 3292, 0);
    static final WorldPoint LUMBRIDGE_SPINNING_WHEEL = new WorldPoint(3209, 3213, 1);
    static final WorldPoint VARROCK_SW_MINE = new WorldPoint(3181, 3371, 0);
    static final WorldPoint FRED_SHEEP_FIELD = new WorldPoint(3201, 3268, 0);
    static final WorldPoint FRED_ONION_FIELD = new WorldPoint(3189, 3266, 0);
    static final WorldPoint MORGAN_GARLIC_CUPBOARD = new WorldPoint(3096, 3270, 1);
    static final WorldPoint VARROCK_REDBERRY_BUSHES = new WorldPoint(3274, 3372, 0);
    /**
     * The Varrock bushes with 2 or 1 berries left; a picked bush (FAI_VARROCK_REDBERRYBUSH_0) keeps
     * its name and action but gives nothing (run 2026-12-22: five picks of empty bushes failed the step).
     */
    static final Set<Integer> REDBERRY_BUSHES_WITH_BERRIES = Set.of(ObjectID.FAI_VARROCK_REDBERRYBUSH_2,
            ObjectID.FAI_VARROCK_REDBERRYBUSH_1);
    static final WorldPoint THESSALIA = new WorldPoint(3206, 3417, 0);
    // A spot is a tile to stand on, never the rock or counter itself (RouteSpotsTest).
    // Spots from the OSRS Wiki's map and spawn templates (raw wikitext), 2026-12-21.
    static final WorldPoint BLUE_MOON_INN = new WorldPoint(3226, 3398, 0);
    static final WorldPoint VARROCK_SE_MINE = new WorldPoint(3286, 3366, 0);
    static final WorldPoint AL_KHARID_FURNACE = new WorldPoint(3274, 3186, 0);
    /** Trees beside the Draynor bank ("a popular spot", the wiki's Tree page). */
    static final WorldPoint DRAYNOR_BANK_TREES = new WorldPoint(3092, 3245, 0);
    /** Bucket spawn and sink from the Quest Helper's Demon Slayer. */
    static final WorldPoint VARROCK_PALACE_BUCKET = new WorldPoint(3221, 3497, 1);
    static final WorldPoint VARROCK_PALACE_SINK = new WorldPoint(3223, 3495, 0);
    /**
     * Shops and spots of quest block B, from the OSRS Wiki's map templates (raw wikitext), 2026-12-21,
     * checked against the codebase: Wyson (3026,3378), the helmet shop (3073,3430) and Wayne
     * (2972,3312) in the clue plugin's CrypticClue, Betty (3014,3258) in the Quest Helper's While
     * Guthix Sleeps. The NPC names are the cache names in NpcID (WYSON, PEKSA, WAYNE, SARIM_BETTY).
     */
    static final WorldPoint PEKSA = new WorldPoint(3076, 3429, 0);
    static final WorldPoint WYSON = new WorldPoint(3027, 3379, 0);
    static final WorldPoint WAYNE = new WorldPoint(2972, 3312, 0);
    static final WorldPoint FALADOR_CABBAGES = new WorldPoint(3054, 3291, 0);
    static final WorldPoint BETTY = new WorldPoint(3014, 3259, 0);
    /** Demon Slayer's keys: Sir Prysin takes all three and hands over Silverlight. */
    static final int ROVIN_KEY = ItemID.SILVERLIGHT_KEY_2;
    static final int DRAIN_KEY = ItemID.SILVERLIGHT_KEY_3;
    static final int TRAIBORN_KEY = ItemID.SILVERLIGHT_KEY_1;
    /** Aggie and Ned from the Quest Helper's Prince Ali Rescue. */
    static final WorldPoint AGGIE = new WorldPoint(3086, 3257, 0);
    static final WorldPoint NED = new WorldPoint(3097, 3257, 0);
    /** Unsheared sheep only; a sheared one has no wool to give. */
    static final Set<Integer> UNSHEARED_SHEEP = Set.of(NpcID.SHEEPUNSHEERED, NpcID.SHEEPUNSHEEREDG,
            NpcID.SHEEPUNSHEEREDW, NpcID.SHEEPUNSHEERED2, NpcID.SHEEPUNSHEERED2G, NpcID.SHEEPUNSHEERED2W,
            NpcID.SHEEPUNSHEERED3, NpcID.SHEEPUNSHEERED3G, NpcID.SHEEPUNSHEERED3W, NpcID.SHEEPUNSHEEREDSHAGGY);

    /** The quests of quest block A; starting any of them means the starter kit was dealt with. */
    static final List<Quest> BLOCK_A = List.of(Quest.COOKS_ASSISTANT, Quest.SHEEP_SHEARER,
            Quest.X_MARKS_THE_SPOT, Quest.RUNE_MYSTERIES, Quest.THE_RESTLESS_GHOST, Quest.ROMEO__JULIET,
            Quest.PIRATES_TREASURE, Quest.MISTHALIN_MYSTERY);

    /**
     * Trips 1-2 of docs/fork/f2p-ascent-steps.md: wear the tutorial sword and shield, carry only
     * what Cook's Assistant uses (pot, bucket) plus coins, bank the rest. Nothing is dropped: every
     * other starter item is a tool, food, runes or ammo that a later step uses.
     */
    public static final Loadout STARTER_LOADOUT = new Loadout(
            List.of(new Loadout.Wear(EquipmentInventorySlot.WEAPON, List.of(ItemID.BRONZE_SWORD), "bronze sword"),
                    new Loadout.Wear(EquipmentInventorySlot.SHIELD, List.of(ItemID.WOODEN_SHIELD), "wooden shield")),
            Set.of(ItemID.POT_EMPTY, ItemID.BUCKET_EMPTY, ItemID.COINS),
            "pot, bucket, coins");

    /**
     * What is worn from {@link #BUY_GEAR} on; until then the starter gear, and Silverlight once Demon
     * Slayer gave it. Its three pieces are the three items a death never takes. From {@link #BUY_FIGHT_GEAR} on
     * there is more than that: Death gives it back for free. What the levels do not allow yet stays in the bank.
     */
    public static final Loadout GEAR = new Loadout(
            List.of(new Loadout.Wear(EquipmentInventorySlot.WEAPON, List.of(ItemID.RUNE_SWORD, ItemID.ADAMANT_SCIMITAR, ItemID.MITHRIL_SCIMITAR,
                            ItemID.SILVERLIGHT, ItemID.BRONZE_SWORD), "sword"),
                    new Loadout.Wear(EquipmentInventorySlot.SHIELD, List.of(ItemID.MITHRIL_KITESHIELD, ItemID.WOODEN_SHIELD), "shield"),
                    new Loadout.Wear(EquipmentInventorySlot.AMULET, List.of(ItemID.AMULET_OF_POWER), "amulet"),
                    new Loadout.Wear(EquipmentInventorySlot.HEAD, List.of(ItemID.ADAMANT_FULL_HELM), "helm"),
                    new Loadout.Wear(EquipmentInventorySlot.BODY, List.of(ItemID.ADAMANT_PLATEBODY), "platebody"),
                    new Loadout.Wear(EquipmentInventorySlot.LEGS, List.of(ItemID.ADAMANT_PLATELEGS), "platelegs")),
            STARTER_LOADOUT.getCarry(), STARTER_LOADOUT.getCarryName());

    /** The most to pay for each piece: some room above the live prices of 2026-12-24 (420, 2185 and 1041). */
    static final Map<Integer, Integer> GEAR_PRICES = Map.of(ItemID.MITHRIL_SCIMITAR, 500, ItemID.AMULET_OF_POWER, 2400,
            ItemID.MITHRIL_KITESHIELD, 1150);
    /** For what the route still buys in shops. */
    static final int COINS_LEFT_OVER = 250;
    /** Attack for the scimitar, Defence for the shield. */
    static final int GEAR_LEVEL = 20;
    /** The Ides of Milk's progress value once the bull is dead and Gillie is to be told. */
    static final int BRUTUS_BEATEN = 20;

    private F2pRoute() {
    }

    /** Also once they are sold: then the coins are there, or the gear. At 40 the training for it is over. */
    private static Requirement bonesSaved() {
        return anyOf(itemsOwned(Set.of(ItemID.BIG_BONES, ItemID.Cert.BIG_BONES), TRAINING_BONES, "Big bones"),
                forSale(ItemID.BIG_BONES), canPay(FIGHT_GEAR_PRICES), melee(40), questDone(Quest.DRAGON_SLAYER_I));
    }

    private static Requirement bonesFarmed() {
        return anyOf(itemOwned(ItemID.BIG_BONES, BIG_BONES, "Big bones"), forSale(ItemID.BIG_BONES), canPay(BEAD_PRICES),
                questDone(Quest.IMP_CATCHER));
    }

    public static List<Step> build() {
        return List.of(
                // Item requirements count the bank, so the route starts by filling the bank cache.
                new Step(BANK_SNAPSHOT, "Open the bank once", Step.Kind.GATE, bankKnown(), List.of()),
                // Passed for good once any quest of block A is started, so later gear and quest
                // items in the inventory do not send the route back here.
                new Step(STARTER_KIT, "Gear up, bank the rest", Step.Kind.GATE,
                        anyOf(anyStarted(BLOCK_A), loadoutReady(STARTER_LOADOUT)), List.of()),
                // Quest block A as trips (docs/fork/f2p-ascent-steps.md section 1). A part ends at
                // the Quest Helper's step key for the quest, so quests interleave by area.
                // Trip 1, Lumbridge: start what starts here, finish what finishes here.
                part(Quest.RUNE_MYSTERIES, 1, "Duke Horacio"),
                part(Quest.THE_RESTLESS_GHOST, 1, "Father Aereck"),
                // North of Lumbridge once for both quests: gather Cook's items and shear the wool,
                // then hand in at the castle, spin there, and go back to Fred only once. Inventory
                // at the sheep: coins, air talisman, flour, egg, milk, shears, 20 wool = 26.
                // Each item part stays done once its hand-in began (Cook's quest starts when the
                // items are handed in; Fred's stage counts the balls given), so the route does not
                // go back to a part while the hand-in or the spinning uses its items up.
                partUntil(Quest.COOKS_ASSISTANT, "items", "egg, milk, flour",
                        anyOf(allOf(itemCarried(ItemID.EGG, "Egg"), itemCarried(ItemID.BUCKET_MILK, "Bucket of milk"),
                                        itemCarried(ItemID.POT_FLOUR, "Pot of flour")),
                                questStarted(Quest.COOKS_ASSISTANT))),
                partUntil(Quest.SHEEP_SHEARER, "wool", "20 wool",
                        anyOf(itemsCarried(WOOL_OR_BALLS, 20, "Wool"),
                                questStage(Quest.SHEEP_SHEARER, SHEEP_SHEARER_BALLS_GIVEN, "balls given"))),
                quest(Quest.COOKS_ASSISTANT),
                // The general store is beside the castle: a pot for Prince Ali's flour, filled at
                // the mill next to Fred's farm below.
                gather(BUY_POTS, "Buy a pot",
                        anyOf(itemsOwned(POTS, 1, "Pots"), questStarted(Quest.PRINCE_ALI_RESCUE))),
                quest(Quest.SHEEP_SHEARER),
                // Back at Fred's farm: the ledger's wool for Ned's wig and onions for the dyes and
                // Witch's Potion; then the shears have no use left.
                gather(GATHER_WOOL, "Shear 3 wool for Prince Ali",
                        anyOf(itemsOwned(WOOL_OR_BALLS, 3, "Wool"), questStarted(Quest.PRINCE_ALI_RESCUE))),
                gather(GATHER_ONIONS, "Pick 5 onions",
                        anyOf(weightedOwned(ONIONS_OR_DYE, 5, "Onions"), questStarted(Quest.PRINCE_ALI_RESCUE))),
                gather(MILL_FLOUR, "Mill a pot of flour",
                        anyOf(itemOwned(ItemID.POT_FLOUR, 1, "Pot of flour"), questStarted(Quest.PRINCE_ALI_RESCUE))),
                gather(DROP_SHEARS, "Drop the shears",
                        anyOf(allOf(questDone(Quest.SHEEP_SHEARER), itemNotCarried(ItemID.SHEARS, "Shears")),
                                questStarted(Quest.PRINCE_ALI_RESCUE))),
                // Past the castle on the way to the swamp: spin the wig's wool.
                gather(SPIN_WOOL, "Spin 3 balls of wool",
                        anyOf(itemOwned(ItemID.BALL_OF_WOOL, 3, "Ball of wool"), questStarted(Quest.PRINCE_ALI_RESCUE))),
                // Trip 2, Lumbridge swamp and Draynor: ghost, then the X Marks digs.
                part(Quest.THE_RESTLESS_GHOST, 3, "Urhney, ghost"),
                new Step(BUY_SPADE, "Buy a spade", Step.Kind.GATE,
                        anyOf(itemCarried(ItemID.SPADE, "Spade"),
                                allOf(questDone(Quest.X_MARKS_THE_SPOT), questDone(Quest.PIRATES_TREASURE))),
                        List.of()),
                part(Quest.X_MARKS_THE_SPOT, 6, "four digs"),
                gather(GATHER_GARLIC, "Garlic from Morgan's house",
                        anyOf(itemOwned(ItemID.GARLIC, 1, "Garlic"), questStarted(Quest.VAMPYRE_SLAYER))),
                // Trip 3, Wizards' Tower: package from Sedridor, skull from the basement.
                part(Quest.RUNE_MYSTERIES, 3, "Sedridor package"),
                part(Quest.THE_RESTLESS_GHOST, 4, "skull"),
                // Trip 4, Port Sarim and Karamja: X Marks reward (coins), then the rum run.
                quest(Quest.X_MARKS_THE_SPOT),
                part(Quest.PIRATES_TREASURE, 2, "Karamja rum"),
                // Trip 5, Varrock.
                part(Quest.RUNE_MYSTERIES, 5, "Aubury notes"),
                quest(Quest.ROMEO__JULIET),
                part(Quest.PIRATES_TREASURE, 3, "treasure map"),
                // Still in the Blue Moon Inn: Prince Ali's beers. Then the palace kitchen: two
                // buckets of water (soft clay, Aggie's paste).
                gather(BUY_BEERS, "Buy " + BEERS + " beers",
                        anyOf(itemOwned(ItemID.BEER, BEERS, "Beer"), questStarted(Quest.PRINCE_ALI_RESCUE))),
                gather(GATHER_BUCKETS, "Pick up 2 buckets",
                        anyOf(itemsOwned(BUCKETS, 2, "Buckets"), questStarted(Quest.PRINCE_ALI_RESCUE))),
                gather(FILL_BUCKETS, "Fill 2 buckets with water",
                        anyOf(itemOwned(ItemID.BUCKET_WATER, 2, "Bucket of water"),
                                allOf(itemOwned(ItemID.SOFTCLAY, 1, "Soft clay"),
                                        itemOwned(ItemID.BUCKET_WATER, 1, "Bucket of water")),
                                questStarted(Quest.PRINCE_ALI_RESCUE))),
                // Varrock west bank: put the ledger items carried since Lumbridge away (quest items
                // stay carried) and take the tutorial pickaxe for the clay. West to east from here:
                // Thessalia, the south-west mine, the redberry bushes.
                gather(BANK_FOR_CLAY, "Bank ledger items, take pickaxe",
                        anyOf(allOf(itemCarried(ItemID.BRONZE_PICKAXE, "Bronze pickaxe"), noneCarried(VARROCK_DEPOSIT)),
                                clayDone())),
                gather(BUY_PINK_SKIRT, "Buy a pink skirt",
                        anyOf(itemOwned(ItemID.PINK_SKIRT, 1, "Pink skirt"), questStarted(Quest.PRINCE_ALI_RESCUE))),
                gather(GATHER_CLAY, "Mine 7 clay", clayDone()),
                gather(MAKE_SOFT_CLAY, "Make soft clay",
                        anyOf(itemOwned(ItemID.SOFTCLAY, 1, "Soft clay"), questStarted(Quest.PRINCE_ALI_RESCUE))),
                gather(GATHER_REDBERRIES, "Pick 4 redberries",
                        anyOf(weightedOwned(REDBERRIES_OR_DYE, 4, "Redberries"),
                                questStarted(Quest.PRINCE_ALI_RESCUE))),
                // The south-east mine is beside the bushes: copper and tin for Prince Ali's bronze
                // bar, and Doric's 4 copper.
                gather(GATHER_COPPER, "Mine 5 copper", copperDone()),
                gather(GATHER_TIN, "Mine 1 tin",
                        anyOf(itemOwned(ItemID.TIN_ORE, 1, "Tin ore"), itemOwned(ItemID.BRONZE_BAR, 1, "Bronze bar"),
                                questStarted(Quest.PRINCE_ALI_RESCUE))),
                // Trip 6, Falador park dig, then back via the Wizards' Tower to Lumbridge.
                quest(Quest.PIRATES_TREASURE),
                quest(Quest.RUNE_MYSTERIES),
                quest(Quest.THE_RESTLESS_GHOST),
                quest(Quest.MISTHALIN_MYSTERY),
                // Vampyre Slayer gives 4,825 Attack experience (1 to 20 on its own), so Attack stops
                // at 15 before it; Count Draynor is level 34 with a max hit of 3.
                train(MELEE_20, "Melee: Strength 20, Attack 15, Defence 20", melee(MELEE_20_TARGETS)),
                // As soon as the coins are there, wherever the route is by then. The Grand Exchange sells to
                // new accounts too: the trade limit only stops them from selling some items (OSRS Wiki).
                gather(BUY_GEAR, "Buy a mithril scimitar, shield and amulet",
                        anyOf(allOf(GEAR_PRICES.keySet().stream().map(F2pRoute::ownedOrWorn).toArray(Requirement[]::new)),
                                inInstance(), cannotBuyYet(GEAR_PRICES, COINS_LEFT_OVER, GEAR_LEVEL))),
                // Quest block B. Draynor first: ashes from the trees by the bank, the dyes
                // (ingredients from that bank) and the rope; then a hammer for Vampyre Slayer at
                // the Lumbridge store and the bronze bar at the Al Kharid furnace on the way to
                // Hassan. The Quest Helper needs all of these but does not fetch them.
                gather(GATHER_ASHES, "Burn logs for ashes",
                        anyOf(itemOwned(ItemID.ASHES, 1, "Ashes"), questStarted(Quest.PRINCE_ALI_RESCUE))),
                gather(MAKE_YELLOW_DYE, "2 yellow dye from Aggie",
                        anyOf(itemOwned(ItemID.YELLOWDYE, 2, "Yellow dye"), questStarted(Quest.PRINCE_ALI_RESCUE))),
                gather(MAKE_RED_DYE, "Red dye from Aggie",
                        anyOf(itemsOwned(RED_DYE_ONWARDS, 1, "Red dye"),
                                questStarted(Quest.GOBLIN_DIPLOMACY))),
                gather(BUY_ROPE, "Buy a rope from Ned",
                        anyOf(itemOwned(ItemID.ROPE, 1, "Rope"), questStarted(Quest.PRINCE_ALI_RESCUE))),
                gather(BUY_HAMMER, "Buy a hammer",
                        anyOf(itemOwned(ItemID.HAMMER, 1, "Hammer"), questDone(Quest.VAMPYRE_SLAYER))),
                gather(SMELT_BRONZE_BAR, "Smelt a bronze bar",
                        anyOf(itemOwned(ItemID.BRONZE_BAR, 1, "Bronze bar"), questStarted(Quest.PRINCE_ALI_RESCUE))),
                quest(Quest.PRINCE_ALI_RESCUE),
                // Back in Lumbridge: Cooking 10 for The Knight's Sword on the cows' beef, cooked on
                // the castle range. The cooked meat is the food for the fights to come; one burnt
                // piece is Witch's Potion's.
                train(TRAIN_COOKING, "Cooking " + COOKING_LEVEL + ", " + FOOD_STOCK + " cooked meat",
                        allOf(skillAtLeast(Skill.COOKING, COOKING_LEVEL),
                                anyOf(itemOwned(ItemID.COOKED_MEAT, FOOD_STOCK, "Cooked meat"),
                                        questStarted(Quest.VAMPYRE_SLAYER)),
                                anyOf(itemOwned(ItemID.BURNT_MEAT, 1, "Burnt meat"), questStarted(Quest.WITCHS_POTION)))),
                // Draynor Manor twice.
                quest(Quest.ERNEST_THE_CHICKEN),
                quest(Quest.VAMPYRE_SLAYER),
                // The south-east Varrock mine: Mining 15 on tin (dropped), then Doric's iron.
                train(TRAIN_MINING, "Mining " + MINING_LEVEL, skillAtLeast(Skill.MINING, MINING_LEVEL)),
                gather(GATHER_IRON, "Mine 2 iron ore",
                        anyOf(itemOwned(ItemID.IRON_ORE, 2, "Iron ore"), questStarted(Quest.DORICS_QUEST))),
                // West through Barbarian Village (Peksa's helmets) to Doric, then Falador: woad from
                // Wyson, the chainbody from Wayne, a cabbage from the farm south of the town (not one
                // from Draynor Manor, which the knights refuse). The disguise is worn for the fortress.
                gather(BUY_MED_HELM, "Buy a bronze med helm", anyOf(itemOwned(ItemID.BRONZE_MED_HELM, 1, "Bronze med helm"),
                        itemWorn(ItemID.BRONZE_MED_HELM, "Bronze med helm"), questDone(Quest.BLACK_KNIGHTS_FORTRESS))),
                quest(Quest.DORICS_QUEST,
                        itemOwned(ItemID.CLAY, 6, "Clay"),
                        itemOwned(ItemID.COPPER_ORE, 4, "Copper ore"),
                        itemOwned(ItemID.IRON_ORE, 2, "Iron ore")),
                gather(BUY_WOAD, "Buy 2 woad leaves",
                        anyOf(weightedOwned(WOAD_ONWARDS, 2, "Woad leaves"), questStarted(Quest.GOBLIN_DIPLOMACY))),
                gather(BUY_CHAINBODY, "Buy an iron chainbody", anyOf(itemOwned(ItemID.IRON_CHAINBODY, 1, "Iron chainbody"),
                        itemWorn(ItemID.IRON_CHAINBODY, "Iron chainbody"), questDone(Quest.BLACK_KNIGHTS_FORTRESS))),
                gather(GATHER_CABBAGE, "Pick a cabbage",
                        anyOf(itemOwned(ItemID.CABBAGE, 1, "Cabbage"),
                                questStage(Quest.BLACK_KNIGHTS_FORTRESS, BKF_CABBAGE_USED, "cabbage in the hole"))),
                gather(WEAR_BKF_DISGUISE, "Wear the bronze med helm and iron chainbody",
                        anyOf(allOf(itemWorn(ItemID.BRONZE_MED_HELM, "Bronze med helm"),
                                        itemWorn(ItemID.IRON_CHAINBODY, "Iron chainbody")),
                                questDone(Quest.BLACK_KNIGHTS_FORTRESS))),
                quest(Quest.BLACK_KNIGHTS_FORTRESS, questPointsAtLeast(12)),
                // Draynor: Aggie's blue dye from the woad, the orange dye from the red and yellow
                // ones; the Quest Helper loots and dyes the goblin mail itself.
                gather(MAKE_BLUE_DYE, "Blue dye from Aggie",
                        anyOf(itemsOwned(Set.of(ItemID.BLUEDYE, ItemID.GOBLIN_ARMOUR_DARKBLUE), 1, "Blue dye"),
                                questStarted(Quest.GOBLIN_DIPLOMACY))),
                gather(MAKE_ORANGE_DYE, "Mix orange dye",
                        anyOf(itemsOwned(Set.of(ItemID.ORANGEDYE, ItemID.GOBLIN_ARMOUR_ORANGE), 1, "Orange dye"),
                                questStarted(Quest.GOBLIN_DIPLOMACY))),
                quest(Quest.GOBLIN_DIPLOMACY),
                // Demon Slayer: its executor collects Traiborn's 25 bones from the Lumbridge chickens
                // between the drain key and Traiborn, in as many trips as the inventory needs.
                quest(Quest.DEMON_SLAYER),
                // Port Sarim's Betty for the eye of newt, then Hetty in Rimmington.
                gather(BUY_EYE_OF_NEWT, "Buy an eye of newt",
                        anyOf(itemOwned(ItemID.EYE_OF_NEWT, 1, "Eye of newt"), questStarted(Quest.WITCHS_POTION))),
                quest(Quest.WITCHS_POTION),
                // Food for Brutus (level 30).
                train(COOK_BRUTUS_FOOD, CORSAIR_FOOD + " cooked meat for The Ides of Milk",
                        anyOf(itemOwned(ItemID.COOKED_MEAT, CORSAIR_FOOD, "Cooked meat"), inInstance(),
                                questStage(Quest.THE_IDES_OF_MILK, BRUTUS_BEATEN, "Brutus beaten"))),
                quest(Quest.THE_IDES_OF_MILK),
                // Imp Catcher's beads cost more than the route has by now, and imps drop them too rarely to
                // farm. The giant frogs of Lumbridge Swamp (level 13, max hit 2) always drop big bones: two
                // inventories pay for all four, save for better gear and trains Strength on the way (the user's idea).
                gather(FARM_BIG_BONES, BIG_BONES + " big bones from the giant frogs", bonesFarmed()),
                gather(SELL_BONES, "Sell the big bones on the Grand Exchange",
                        anyOf(allOf(sold(FOR_SALE.keySet()), canPay(BEAD_PRICES)), questDone(Quest.IMP_CATCHER))),
                new Step(BUY_BEADS, "Buy the 4 beads on the Grand Exchange", Step.Kind.GATHER,
                        anyOf(allOf(BEADS.stream().map(id -> itemOwned(id, 1, "Bead " + id)).toArray(Requirement[]::new)),
                                questDone(Quest.IMP_CATCHER)),
                        List.of(canPay(BEAD_PRICES))),
                // In the same visit (the user's wish), for Below Ice Mountain and The Knight's Sword (smelting iron
                // needs Smithing 15). Each quest's items are a step of their own, so a finished quest never sends
                // the route back to buy its items.
                gather(BUY_SANDWICH_ITEMS, "Buy bread and a knife",
                        anyOf(allOf(itemOwned(ItemID.BREAD, 1, "Bread"), itemOwned(ItemID.KNIFE, 1, "Knife")),
                                questStarted(Quest.BELOW_ICE_MOUNTAIN))),
                gather(BUY_KNIGHTS_SWORD_ITEMS, "Buy 2 iron bars and a redberry pie",
                        anyOf(allOf(itemOwned(ItemID.IRON_BAR, 2, "Iron bar"), itemOwned(ItemID.REDBERRY_PIE, 1, "Redberry pie")),
                                questStarted(Quest.THE_KNIGHTS_SWORD))),
                // Saves farming and cooking it; without the coins it is cooked after all (cook-food).
                gather(BUY_MEAT, "Buy " + MEAT_TO_BUY + " cooked meat",
                        anyOf(itemOwned(ItemID.COOKED_MEAT, MEAT_TO_BUY, "Cooked meat"), questStarted(Quest.THE_CORSAIR_CURSE),
                                cannotBuyYet(Map.of(ItemID.COOKED_MEAT, MEAT_TO_BUY * MEAT_PRICE), 0, GEAR_LEVEL))),
                gather(BUY_DRAGON_SLAYER_ITEMS, "Buy the items for Dragon Slayer I",
                        anyOf(allOf(itemOwned(ItemID.BOWL_UNFIRED, 1, "Unfired bowl"),
                                        itemOwned(ItemID.WIZARDS_MIND_BOMB, 1, "Wizard's mind bomb"),
                                        itemOwned(ItemID.LOBSTER_POT, 1, "Lobster pot"), itemOwned(ItemID.SILK, 1, "Silk"),
                                        itemOwned(ItemID.WOODPLANK, PLANKS, "Plank"), itemOwned(ItemID.NAILS, STEEL_NAILS, "Steel nails")),
                                questStarted(Quest.DRAGON_SLAYER_I), cannotBuyYet(DRAGON_SLAYER_PRICES, 0, GEAR_LEVEL))),
                quest(Quest.IMP_CATCHER),
                // The first bones of the training pay for all gear up to Elvarg, bought in one visit; the bones after
                // that are buried.
                train(SAVE_BONES, "Train until " + TRAINING_BONES + " big bones are saved", bonesSaved()),
                gather(SELL_TRAINING_BONES, "Sell the big bones of the training",
                        allOf(bonesSaved(), soldDownTo(Set.of(ItemID.BIG_BONES, ItemID.Cert.BIG_BONES), LOAD - 1))),
                gather(BUY_FIGHT_GEAR, "Buy the adamant gear, a rune shortsword, " + LOBSTERS + " lobsters and a strength potion",
                        anyOf(allOf(Stream.concat(Stream.of(itemOwned(ItemID.LOBSTER, LOBSTERS, "Lobster"),
                                                itemOwned(ItemID.STRENGTH4, 1, "Strength potion")),
                                        FIGHT_GEAR_PRICES.keySet().stream().filter(id -> id != ItemID.LOBSTER && id != ItemID.STRENGTH4)
                                                .map(F2pRoute::ownedOrWorn)).toArray(Requirement[]::new)),
                                // Started, not done: a lobster eaten in Melzar's Maze must not call the player to the exchange.
                                inInstance(), questStarted(Quest.DRAGON_SLAYER_I), cannotBuyYet(FIGHT_GEAR_PRICES, 0, GEAR_LEVEL))),
                train(MELEE_30, "Melee 30/30/30", melee(30)),
                // Food again for Ithoi (level 34).
                train(COOK_FOOD, CORSAIR_FOOD + " cooked meat for The Corsair Curse",
                        anyOf(itemOwned(ItemID.COOKED_MEAT, CORSAIR_FOOD, "Cooked meat"),
                                questStarted(Quest.THE_CORSAIR_CURSE))),
                quest(Quest.THE_CORSAIR_CURSE),
                quest(Quest.BELOW_ICE_MOUNTAIN, questPointsAtLeast(16)),
                quest(Quest.THE_KNIGHTS_SWORD, skillAtLeast(Skill.MINING, 10), skillAtLeast(Skill.COOKING, 10)),
                train(MELEE_40, "Melee 40/40/40", anyOf(melee(40), questDone(Quest.DRAGON_SLAYER_I))),
                // The levels above leave Hitpoints just below what the gate asks.
                train(HITPOINTS_40, "Hitpoints 40", anyOf(skillAtLeast(Skill.HITPOINTS, 40), questStarted(Quest.DRAGON_SLAYER_I))),
                // Phase 6. Passed for good once Dragon Slayer I has begun: it uses the nails and the bowl up. No
                // anti-dragon shield here: Duke Horacio gives it during the quest, and the Quest Helper fetches and
                // wears it. Smithing and Crafting only serve to make the nails and the bowl, which are bought.
                new Step("ds1-readiness", "Dragon Slayer I readiness", Step.Kind.GATE,
                        anyOf(allOf(melee(40),
                                        skillAtLeast(Skill.HITPOINTS, 40),
                                        skillAtLeast(Skill.PRAYER, 31),
                                        anyOf(skillAtLeast(Skill.SMITHING, 34), itemOwned(ItemID.NAILS, STEEL_NAILS, "Steel nails")),
                                        anyOf(skillAtLeast(Skill.CRAFTING, 8), itemOwned(ItemID.BOWL_UNFIRED, 1, "Unfired bowl")),
                                        questPointsAtLeast(32)),
                                questStarted(Quest.DRAGON_SLAYER_I)),
                        List.of()),
                quest(Quest.DRAGON_SLAYER_I),
                // No Quest Helper exists for it: last, so it holds up nothing.
                quest(Quest.MUDFOOTS_BIG_ADVENTURE));
    }

    private static Step quest(Quest quest, Requirement... requires) {
        return new Step(questId(quest), quest.getName(), Step.Kind.QUEST, questDone(quest), List.of(requires), quest);
    }

    /** Id "quest-<name>-<stage>", for example quest-rune-mysteries-3. */
    private static Step part(Quest quest, int stage, String what) {
        return new Step(questId(quest) + "-" + stage, quest.getName() + ": " + what, Step.Kind.QUEST_PART,
                questStage(quest, stage, what), List.of(), quest);
    }

    /**
     * A part that ends when {@code until} holds instead of at a quest stage, for example once the
     * helper gathered the items. {@code until} must stay met while the next part uses the items
     * up; it also counts as done once the quest is finished.
     */
    private static Step partUntil(Quest quest, String idSuffix, String what, Requirement until) {
        return new Step(questId(quest) + "-" + idSuffix, quest.getName() + ": " + what, Step.Kind.QUEST_PART,
                anyOf(until, questDone(quest)), List.of(), quest);
    }

    /**
     * 6 plain clay for Doric's Quest, 1 more (soft or not) for Prince Ali's key print; both quests
     * come later. Plain clay is counted on its own: a make-all that softened two (run 2026-12-22)
     * left Doric's short.
     */
    private static Requirement clayDone() {
        return anyOf(allOf(itemOwned(ItemID.CLAY, 6, "Clay"),
                        anyOf(itemsOwned(CLAY_OR_SOFT, 7, "Clay"), questStarted(Quest.PRINCE_ALI_RESCUE))),
                questStarted(Quest.DORICS_QUEST));
    }

    /** 5 copper: 1 for the bronze bar, 4 for Doric's Quest. */
    private static Requirement copperDone() {
        return anyOf(itemOwned(ItemID.COPPER_ORE, 5, "Copper ore"),
                allOf(anyOf(itemOwned(ItemID.BRONZE_BAR, 1, "Bronze bar"), questStarted(Quest.PRINCE_ALI_RESCUE)),
                        itemOwned(ItemID.COPPER_ORE, 4, "Copper ore")),
                questStarted(Quest.DORICS_QUEST));
    }

    private static Requirement noneCarried(Set<Integer> itemIds) {
        return allOf(itemIds.stream().sorted().map(id -> itemNotCarried(id, "item " + id)).toArray(Requirement[]::new));
    }

    /**
     * A ledger step: done once the item is owned, or once the quest that uses it is started, so a
     * later consumer using it up does not send the route back here.
     */
    private static Requirement ownedOrWorn(int itemId) {
        String name = "Gear " + itemId;
        return anyOf(itemOwned(itemId, 1, name), itemWorn(itemId, name));
    }

    private static Step gather(String id, String title, Requirement done) {
        return new Step(id, title, Step.Kind.GATHER, done, List.of());
    }

    private static Requirement anyStarted(List<Quest> quests) {
        return anyOf(quests.stream().map(Requirements::questStarted).toArray(Requirement[]::new));
    }

    private static Step train(String id, String title, Requirement target) {
        return new Step(id, title, Step.Kind.TRAIN, target, List.of());
    }

    static String questId(Quest quest) {
        return "quest-" + quest.name().toLowerCase(Locale.ROOT).replaceAll("_+", "-");
    }

    private static Requirement melee(Map<Skill, Integer> targets) {
        return allOf(targets.entrySet().stream().sorted(Map.Entry.comparingByKey())
                .map(e -> skillAtLeast(e.getKey(), e.getValue())).toArray(Requirement[]::new));
    }

    private static Requirement melee(int level) {
        return allOf(skillAtLeast(Skill.ATTACK, level),
                skillAtLeast(Skill.STRENGTH, level),
                skillAtLeast(Skill.DEFENCE, level));
    }
}
