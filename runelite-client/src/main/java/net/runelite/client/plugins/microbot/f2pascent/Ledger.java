package net.runelite.client.plugins.microbot.f2pascent;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.IntUnaryOperator;
import java.util.stream.Collectors;
import lombok.Value;
import net.runelite.api.Quest;
import net.runelite.api.gameval.ItemID;

/**
 * The inventory side of the item ledger (docs/fork/f2p-ascent-steps.md sections 2 and 3): per
 * route step, the inventory slots it fills and the carried items it uses. Like the ironman
 * guides, the route carries what this stretch of the route uses and banks the rest: before a step
 * that needs more free slots than there are, ledger items that neither it nor the next
 * {@value #LOOK_AHEAD} steps use are banked. Items outside the ledger (quest items, gear) are never
 * banked by this.
 */
public final class Ledger {
    /** How many steps after the current one still count as "this trip" for what to keep. */
    static final int LOOK_AHEAD = 6;
    /** Cooked meat taken along for Count Draynor and Delrith. */
    static final int FIGHT_FOOD = 6;
    /** For the Black Knights' Fortress: twice past knights that hit harder than one piece heals. */
    static final int FORTRESS_FOOD = 12;
    static final int ICE_CAVE_FOOD = 10;
    static final int MAZE_FOOD = 13;

    /** What a step puts in the inventory ({@code slots} of {@code products}) and what it uses. */
    @Value
    static class Carry {
        Set<Integer> products;
        int slots;
        Set<Integer> uses;
    }

    /** Free slots Misthalin Mystery starts with: enough for what the island hands out. */
    static final int MISTHALIN_ROOM = 8;

    static final Map<String, Carry> CARRY = Map.ofEntries(
            Map.entry("quest-cooks-assistant-items", gains(Set.of(ItemID.EGG, ItemID.BUCKET_MILK, ItemID.POT_FLOUR), 3,
                    ItemID.POT_EMPTY, ItemID.BUCKET_EMPTY)),
            Map.entry("quest-sheep-shearer-wool", gains(F2pRoute.WOOL_OR_BALLS, 20, ItemID.SHEARS)),
            Map.entry(F2pRoute.questId(Quest.COOKS_ASSISTANT), uses(ItemID.EGG, ItemID.BUCKET_MILK, ItemID.POT_FLOUR)),
            Map.entry(F2pRoute.questId(Quest.SHEEP_SHEARER), uses(ItemID.WOOL, ItemID.BALL_OF_WOOL)),
            Map.entry(F2pRoute.BUY_POTS, gains(F2pRoute.POTS, 1)),
            Map.entry(F2pRoute.GATHER_WOOL, gains(F2pRoute.WOOL_OR_BALLS, 3, ItemID.SHEARS)),
            Map.entry(F2pRoute.GATHER_ONIONS, gains(Set.of(ItemID.ONION), 5)),
            Map.entry(F2pRoute.MILL_FLOUR, uses(ItemID.POT_EMPTY, ItemID.POT_FLOUR)),
            Map.entry(F2pRoute.SPIN_WOOL, uses(ItemID.WOOL, ItemID.BALL_OF_WOOL)),
            Map.entry(F2pRoute.BUY_SPADE, gains(Set.of(ItemID.SPADE), 1)),
            Map.entry(F2pRoute.GATHER_GARLIC, gains(Set.of(ItemID.GARLIC), 1)),
            Map.entry(F2pRoute.BUY_BEERS, gains(Set.of(ItemID.BEER), F2pRoute.BEERS)),
            Map.entry(F2pRoute.GATHER_BUCKETS, gains(F2pRoute.BUCKETS, 2)),
            Map.entry(F2pRoute.FILL_BUCKETS, uses(ItemID.BUCKET_EMPTY, ItemID.BUCKET_WATER)),
            Map.entry(F2pRoute.BUY_PINK_SKIRT, gains(Set.of(ItemID.PINK_SKIRT), 1)),
            Map.entry(F2pRoute.GATHER_CLAY, gains(F2pRoute.CLAY_OR_SOFT, 7, ItemID.BRONZE_PICKAXE)),
            Map.entry(F2pRoute.MAKE_SOFT_CLAY, uses(ItemID.BUCKET_WATER, ItemID.CLAY, ItemID.SOFTCLAY)),
            Map.entry(F2pRoute.GATHER_REDBERRIES, gains(Set.of(ItemID.REDBERRIES), 4)),
            Map.entry(F2pRoute.GATHER_COPPER, gains(Set.of(ItemID.COPPER_ORE), 5, ItemID.BRONZE_PICKAXE)),
            Map.entry(F2pRoute.GATHER_TIN, gains(Set.of(ItemID.TIN_ORE), 1, ItemID.BRONZE_PICKAXE)),
            // The Falador Park dig gives a casket, opened into a gold ring and an emerald (coins stack).
            Map.entry(F2pRoute.questId(Quest.PIRATES_TREASURE), gains(Set.of(ItemID.PIRATE_CASKET, ItemID.GOLD_RING,
                    ItemID.EMERALD), 2, ItemID.SPADE)),
            // Everything for Misthalin Mystery is picked up on the island, which has no bank: bucket,
            // knife, tinderbox, three notes, four keys and the killer's knife, several held at once.
            Map.entry(F2pRoute.questId(Quest.MISTHALIN_MYSTERY), gains(Set.of(ItemID.BUCKET_EMPTY, ItemID.KNIFE,
                    ItemID.TINDERBOX, ItemID.MISTMYST_FRONTDOOR_KEY, ItemID.MISTMYST_RUBY_KEY, ItemID.MISTMYST_EMERALD_KEY,
                    ItemID.MISTMYST_SAPPHIRE_KEY, ItemID.MISTMYST_CLUE_LIBRARY, ItemID.MISTMYST_CLUE_OUTSIDE,
                    ItemID.MISTMYST_CLUE_KITCHEN, ItemID.MISTMYST_CUTSCENE_KNIFE), MISTHALIN_ROOM)),
            Map.entry(F2pRoute.GATHER_ASHES, gains(Set.of(ItemID.ASHES, ItemID.LOGS), 2, ItemID.BRONZE_AXE,
                    ItemID.TINDERBOX)),
            Map.entry(F2pRoute.BUY_HAMMER, gains(Set.of(ItemID.HAMMER), 1)),
            Map.entry(F2pRoute.SMELT_BRONZE_BAR, gains(Set.of(ItemID.BRONZE_BAR), 0, ItemID.COPPER_ORE, ItemID.TIN_ORE)),
            // Cooking keeps its food and one burnt piece, with a few slots of raw beef to cook.
            // Bones of a loot round, buried after it, and one slot for the feathers.
            Map.entry(F2pRoute.MELEE_20, gains(TrainMeleeExecutor.LOOT.keySet(), TrainMeleeExecutor.MAX_PICKS + 1)),
            Map.entry(F2pRoute.MELEE_30, gains(TrainMeleeExecutor.GIANT_FROGS.getLoot().keySet(), 3)),
            Map.entry(F2pRoute.TRAIN_COOKING, gains(Set.of(ItemID.COOKED_MEAT, ItemID.BURNT_MEAT, ItemID.RAW_BEEF),
                    F2pRoute.FOOD_STOCK + 1 + 4)),
            Map.entry(F2pRoute.BUY_GEAR, gains(Set.of(ItemID.MITHRIL_SCIMITAR, ItemID.AMULET_OF_POWER,
                    ItemID.MITHRIL_KITESHIELD), 3)),
            Map.entry(F2pRoute.COOK_BRUTUS_FOOD, gains(Set.of(ItemID.COOKED_MEAT, ItemID.RAW_BEEF), F2pRoute.CORSAIR_FOOD + 4)),
            Map.entry(F2pRoute.COOK_FOOD, gains(Set.of(ItemID.COOKED_MEAT, ItemID.RAW_BEEF), F2pRoute.CORSAIR_FOOD + 4)),
            Map.entry(F2pRoute.TRAIN_MINING, gains(Set.of(ItemID.TIN_ORE), 4, ItemID.BRONZE_PICKAXE)),
            Map.entry(F2pRoute.GATHER_IRON, gains(Set.of(ItemID.IRON_ORE), 2, ItemID.BRONZE_PICKAXE)),
            Map.entry(F2pRoute.BUY_MED_HELM, gains(Set.of(ItemID.BRONZE_MED_HELM), 1)),
            Map.entry(F2pRoute.BUY_WOAD, gains(Set.of(ItemID.WOADLEAF), 2)),
            Map.entry(F2pRoute.BUY_CHAINBODY, gains(Set.of(ItemID.IRON_CHAINBODY), 1)),
            Map.entry(F2pRoute.GATHER_CABBAGE, gains(Set.of(ItemID.CABBAGE), 1)),
            Map.entry(F2pRoute.WEAR_BKF_DISGUISE, uses(ItemID.BRONZE_MED_HELM, ItemID.IRON_CHAINBODY)),
            Map.entry(F2pRoute.questId(Quest.BLACK_KNIGHTS_FORTRESS), uses(ItemID.CABBAGE, ItemID.COOKED_MEAT)),
            // Aggie takes the woad out of the bank herself (the executor withdraws it): room for both.
            Map.entry(F2pRoute.MAKE_BLUE_DYE, gains(Set.of(ItemID.BLUEDYE, ItemID.WOADLEAF), 2)),
            Map.entry(F2pRoute.MAKE_ORANGE_DYE, gains(Set.of(ItemID.ORANGEDYE), 0, ItemID.REDDYE, ItemID.YELLOWDYE)),
            Map.entry(F2pRoute.questId(Quest.GOBLIN_DIPLOMACY), uses(ItemID.BLUEDYE, ItemID.ORANGEDYE)),
            // Room for Traiborn's bones, taken out of the bank or farmed by the executor: what is not
            // made here goes in more trips. Not in the kit: the keys need the room first.
            Map.entry(F2pRoute.questId(Quest.DEMON_SLAYER), gains(Set.of(ItemID.BONES), F2pRoute.BONES,
                    ItemID.COOKED_MEAT)),
            Map.entry(F2pRoute.BUY_EYE_OF_NEWT, gains(Set.of(ItemID.EYE_OF_NEWT), 1)),
            Map.entry(F2pRoute.questId(Quest.WITCHS_POTION), uses(ItemID.ONION, ItemID.BURNT_MEAT, ItemID.EYE_OF_NEWT)),
            Map.entry(F2pRoute.questId(Quest.THE_IDES_OF_MILK), uses(ItemID.COOKED_MEAT)),
            Map.entry(F2pRoute.questId(Quest.THE_CORSAIR_CURSE), uses(ItemID.COOKED_MEAT, ItemID.SPADE, ItemID.TINDERBOX)),
            Map.entry(F2pRoute.BUY_KNIGHTS_SWORD_ITEMS, gains(Set.of(ItemID.IRON_BAR, ItemID.REDBERRY_PIE), 3)),
            Map.entry(F2pRoute.BUY_SANDWICH_ITEMS, gains(Set.of(ItemID.BREAD, ItemID.KNIFE), 2)),
            Map.entry(F2pRoute.questId(Quest.BELOW_ICE_MOUNTAIN), uses(ItemID.COOKED_MEAT, ItemID.BREAD, ItemID.KNIFE)),
            Map.entry(F2pRoute.questId(Quest.THE_KNIGHTS_SWORD), uses(ItemID.IRON_BAR, ItemID.REDBERRY_PIE,
                    ItemID.BRONZE_PICKAXE, ItemID.COOKED_MEAT)),
            Map.entry(F2pRoute.questId(Quest.DRAGON_SLAYER_I), uses(ItemID.BOWL_UNFIRED, ItemID.WIZARDS_MIND_BOMB,
                    ItemID.LOBSTER_POT, ItemID.SILK, ItemID.HAMMER, ItemID.WOODPLANK, ItemID.NAILS, ItemID.LOBSTER)),
            // The dye steps take their onions and redberries out of the bank: room for those too.
            Map.entry(F2pRoute.MAKE_YELLOW_DYE, gains(Set.of(ItemID.YELLOWDYE, ItemID.ONION), 4)),
            Map.entry(F2pRoute.MAKE_RED_DYE, gains(Set.of(ItemID.REDDYE, ItemID.REDBERRIES), 3)),
            Map.entry(F2pRoute.BUY_ROPE, gains(Set.of(ItemID.ROPE), 1)),
            Map.entry(F2pRoute.questId(Quest.PRINCE_ALI_RESCUE), uses(ItemID.BALL_OF_WOOL, ItemID.YELLOWDYE,
                    ItemID.REDBERRIES, ItemID.POT_FLOUR, ItemID.BUCKET_WATER, ItemID.SOFTCLAY, ItemID.PINK_SKIRT,
                    ItemID.BEER, ItemID.ROPE, ItemID.ASHES, ItemID.BRONZE_BAR)),
            Map.entry(F2pRoute.questId(Quest.VAMPYRE_SLAYER), uses(ItemID.GARLIC, ItemID.BEER, ItemID.HAMMER,
                    ItemID.COOKED_MEAT)),
            Map.entry(F2pRoute.questId(Quest.DORICS_QUEST), uses(ItemID.CLAY, ItemID.COPPER_ORE, ItemID.IRON_ORE)),
            Map.entry(F2pRoute.FARM_BIG_BONES, gains(F2pRoute.FOR_SALE.keySet(), F2pRoute.BIG_BONES_LOAD)),
            Map.entry(F2pRoute.HITPOINTS_40, gains(TrainMeleeExecutor.GIANT_FROGS.getLoot().keySet(), 3)),
            Map.entry(F2pRoute.MELEE_40, gains(TrainMeleeExecutor.GIANT_FROGS.getLoot().keySet(), 3)),
            Map.entry(F2pRoute.SELL_TRAINING_BONES, uses(ItemID.BIG_BONES)),
            Map.entry(F2pRoute.SAVE_BONES, gains(TrainMeleeExecutor.GIANT_FROGS.getLoot().keySet(), 3)),
            Map.entry(F2pRoute.BUY_FIGHT_GEAR, gains(F2pRoute.FIGHT_GEAR_PRICES.keySet(), 8)),
            Map.entry(F2pRoute.BUY_MEAT, gains(Set.of(ItemID.COOKED_MEAT), F2pRoute.MEAT_TO_BUY)),
            Map.entry(F2pRoute.BUY_DRAGON_SLAYER_ITEMS, gains(F2pRoute.DRAGON_SLAYER_PRICES.keySet(), 8)),
            Map.entry(F2pRoute.SELL_BONES, uses(ItemID.BIG_BONES)),
            Map.entry(F2pRoute.BUY_BEADS, gains(Set.copyOf(F2pRoute.BEADS), 4)),
            Map.entry(F2pRoute.questId(Quest.IMP_CATCHER), uses(F2pRoute.BEADS.stream().mapToInt(i -> i).toArray())));

    /**
     * Per step, the items it needs carried that may sit in the bank, taken out by {@link KitFetcher}
     * before it acts. Quests are the main users: the Quest Helper does not take items out itself.
     */
    static final Map<String, Map<Integer, Integer>> KITS = Map.ofEntries(
            Map.entry(F2pRoute.questId(Quest.PIRATES_TREASURE), Map.of(ItemID.SPADE, 1)),
            Map.entry(F2pRoute.GATHER_CLAY, Map.of(ItemID.BRONZE_PICKAXE, 1)),
            Map.entry(F2pRoute.GATHER_COPPER, Map.of(ItemID.BRONZE_PICKAXE, 1)),
            Map.entry(F2pRoute.GATHER_TIN, Map.of(ItemID.BRONZE_PICKAXE, 1)),
            Map.entry(F2pRoute.GATHER_ASHES, Map.of(ItemID.BRONZE_AXE, 1, ItemID.TINDERBOX, 1)),
            Map.entry(F2pRoute.SMELT_BRONZE_BAR, Map.of(ItemID.COPPER_ORE, 1, ItemID.TIN_ORE, 1)),
            Map.entry(F2pRoute.questId(Quest.PRINCE_ALI_RESCUE), Map.ofEntries(Map.entry(ItemID.BALL_OF_WOOL, 3),
                    Map.entry(ItemID.YELLOWDYE, 1), Map.entry(ItemID.REDBERRIES, 1), Map.entry(ItemID.POT_FLOUR, 1),
                    Map.entry(ItemID.BUCKET_WATER, 1), Map.entry(ItemID.SOFTCLAY, 1), Map.entry(ItemID.PINK_SKIRT, 1),
                    Map.entry(ItemID.BEER, 3), Map.entry(ItemID.ROPE, 1), Map.entry(ItemID.ASHES, 1),
                    Map.entry(ItemID.BRONZE_BAR, 1))),
            Map.entry(F2pRoute.questId(Quest.ERNEST_THE_CHICKEN), Map.of(ItemID.SPADE, 1)),
            Map.entry(F2pRoute.questId(Quest.VAMPYRE_SLAYER), Map.of(ItemID.GARLIC, 1, ItemID.BEER, 1, ItemID.HAMMER, 1,
                    ItemID.COOKED_MEAT, FIGHT_FOOD)),
            Map.entry(F2pRoute.TRAIN_MINING, Map.of(ItemID.BRONZE_PICKAXE, 1)),
            Map.entry(F2pRoute.GATHER_IRON, Map.of(ItemID.BRONZE_PICKAXE, 1)),
            Map.entry(F2pRoute.questId(Quest.DORICS_QUEST), Map.of(ItemID.CLAY, 6, ItemID.COPPER_ORE, 4, ItemID.IRON_ORE, 2)),
            Map.entry(F2pRoute.WEAR_BKF_DISGUISE, Map.of(ItemID.BRONZE_MED_HELM, 1, ItemID.IRON_CHAINBODY, 1)),
            Map.entry(F2pRoute.questId(Quest.BLACK_KNIGHTS_FORTRESS), Map.of(ItemID.CABBAGE, 1,
                    ItemID.COOKED_MEAT, FORTRESS_FOOD)),
            Map.entry(F2pRoute.MAKE_ORANGE_DYE, Map.of(ItemID.REDDYE, 1, ItemID.YELLOWDYE, 1)),
            Map.entry(F2pRoute.questId(Quest.GOBLIN_DIPLOMACY), Map.of(ItemID.BLUEDYE, 1, ItemID.ORANGEDYE, 1)),
            Map.entry(F2pRoute.questId(Quest.DEMON_SLAYER), Map.of(ItemID.COOKED_MEAT, FIGHT_FOOD)),
            Map.entry(F2pRoute.questId(Quest.WITCHS_POTION), Map.of(ItemID.ONION, 1, ItemID.BURNT_MEAT, 1,
                    ItemID.EYE_OF_NEWT, 1)),
            Map.entry(F2pRoute.questId(Quest.THE_IDES_OF_MILK), Map.of(ItemID.COOKED_MEAT, F2pRoute.CORSAIR_FOOD)),
            Map.entry(F2pRoute.questId(Quest.THE_CORSAIR_CURSE), Map.of(ItemID.COOKED_MEAT, 10, ItemID.SPADE, 1,
                    ItemID.TINDERBOX, 1)),
            // The sandwich's meat plus food for the Ancient Guardian, and the price of Burntof's ale.
            Map.entry(F2pRoute.questId(Quest.BELOW_ICE_MOUNTAIN), Map.of(ItemID.COOKED_MEAT, FoodEater.MEAT_RESERVE + 4,
                    ItemID.BREAD, 1, ItemID.KNIFE, 1, ItemID.COINS, 3)),
            // Ice warriors (57) and ice giants (53) attack on the way to the blurite.
            Map.entry(F2pRoute.questId(Quest.THE_KNIGHTS_SWORD), Map.of(ItemID.IRON_BAR, 2, ItemID.REDBERRY_PIE, 1,
                    ItemID.BRONZE_PICKAXE, 1, ItemID.COOKED_MEAT, ICE_CAVE_FOOD)),
            // Part of the lobsters: the inventory keeps room for the map pieces, a key and the shield.
            Map.entry(F2pRoute.questId(Quest.DRAGON_SLAYER_I), Map.of(ItemID.BOWL_UNFIRED, 1, ItemID.WIZARDS_MIND_BOMB, 1,
                    ItemID.LOBSTER_POT, 1, ItemID.SILK, 1, ItemID.HAMMER, 1, ItemID.WOODPLANK, F2pRoute.PLANKS,
                    ItemID.NAILS, F2pRoute.STEEL_NAILS, ItemID.COINS, F2pRoute.DRAGON_SLAYER_COINS,
                    ItemID.LOBSTER, MAZE_FOOD)),
            Map.entry(F2pRoute.questId(Quest.IMP_CATCHER), F2pRoute.BEADS.stream()
                    .collect(Collectors.toUnmodifiableMap(id -> id, id -> 1))));

    /** Steps that pay: all coins in the bank are taken along. */
    static final Set<String> PURCHASES = Set.of(F2pRoute.BUY_GEAR, F2pRoute.BUY_FIGHT_GEAR, F2pRoute.BUY_MEAT, F2pRoute.BUY_DRAGON_SLAYER_ITEMS, F2pRoute.BUY_SPADE, F2pRoute.BUY_PINK_SKIRT, F2pRoute.BUY_POTS,
            F2pRoute.BUY_BEERS, F2pRoute.BUY_ROPE, F2pRoute.BUY_BEADS, F2pRoute.BUY_KNIGHTS_SWORD_ITEMS,
            F2pRoute.BUY_SANDWICH_ITEMS, F2pRoute.BUY_HAMMER, F2pRoute.BUY_MED_HELM, F2pRoute.BUY_WOAD,
            F2pRoute.BUY_CHAINBODY, F2pRoute.BUY_EYE_OF_NEWT, F2pRoute.MAKE_YELLOW_DYE, F2pRoute.MAKE_RED_DYE,
            F2pRoute.MAKE_BLUE_DYE);

    /**
     * Quest rewards no route step uses (the Quest Helper's item rewards: Goblin Diplomacy's gold
     * bar, Pirate's Treasure's ring and emerald, Rune Mysteries' talisman, Misthalin Mystery's
     * uncut gems, Imp Catcher's amulet): bankable for room like ledger items.
     */
    static final Set<Integer> REWARDS = Set.of(ItemID.GOLD_BAR, ItemID.GOLD_RING, ItemID.EMERALD, ItemID.AIR_TALISMAN,
            ItemID.UNCUT_RUBY, ItemID.UNCUT_EMERALD, ItemID.UNCUT_SAPPHIRE, ItemID.AMULET_OF_ACCURACY);

    /** Quest items worth keeping once their quest is done: bankable for room from then on. */
    static final Map<Integer, Quest> BANK_AFTER = Map.of(
            ItemID.AMULET_OF_GHOSTSPEAK, Quest.THE_RESTLESS_GHOST,
            ItemID.SILVERLIGHT, Quest.DEMON_SLAYER);

    /** Quest leftovers worth nothing once their quest is done: dropped for room from then on. */
    static final Map<Integer, Quest> DROP_AFTER = Map.of(
            ItemID.PIRATEMESSAGE, Quest.PIRATES_TREASURE,
            ItemID.RESEARCH_NOTES, Quest.RUNE_MYSTERIES,
            ItemID.TRAIL_CLUE_BEGINNER, Quest.X_MARKS_THE_SPOT);

    /** Worthless leftovers no step uses: dropped, not banked, when a step needs room. */
    static final Set<Integer> JUNK = Set.of(ItemID.BURNT_CHICKEN, ItemID.BURNTFISH1, ItemID.JUG_EMPTY,
            ItemID.VIAL_EMPTY);

    /** Every item the ledger knows, and the unused rewards; only these are banked to make room. Coins stack: never banked. */
    static final Set<Integer> ITEMS = java.util.stream.Stream.concat(REWARDS.stream(), java.util.stream.Stream.concat(
                    CARRY.values().stream().flatMap(c -> java.util.stream.Stream.concat(
                            c.getProducts().stream(), c.getUses().stream())),
                    KITS.values().stream().flatMap(kit -> kit.keySet().stream())))
            .filter(id -> id != ItemID.COINS)
            .collect(Collectors.toUnmodifiableSet());

    private Ledger() {
    }

    private static Carry gains(Set<Integer> products, int slots, int... uses) {
        return new Carry(Set.copyOf(products), slots, ids(uses));
    }

    private static Carry uses(int... uses) {
        return new Carry(Set.of(), 0, ids(uses));
    }

    private static Set<Integer> ids(int... ids) {
        return java.util.Arrays.stream(ids).boxed().collect(Collectors.toUnmodifiableSet());
    }

    /** Free slots the step still needs: its slots less what it already holds of its products. */
    static int slotsNeeded(String stepId, IntUnaryOperator carried) {
        Carry carry = CARRY.get(stepId);
        if (carry == null) {
            return 0;
        }
        int held = carry.getProducts().stream().mapToInt(carried::applyAsInt).sum();
        return Math.max(0, carry.getSlots() - held);
    }

    /** Free slots the step's kit still needs: what the bank holds of each kit item not yet carried. */
    static int kitSlotsNeeded(String stepId, IntUnaryOperator carried, IntUnaryOperator banked) {
        return KITS.getOrDefault(stepId, Map.of()).entrySet().stream()
                .mapToInt(e -> Math.max(0, Math.min(e.getValue() - carried.applyAsInt(e.getKey()),
                        banked.applyAsInt(e.getKey()))))
                .sum();
    }

    /** Items the step and the next {@value #LOOK_AHEAD} route steps make or use: never banked for room. */
    static Set<Integer> keep(List<Step> route, String stepId) {
        Set<Integer> keep = new HashSet<>();
        addCarry(keep, stepId);
        for (int i = 0; i < route.size(); i++) {
            if (route.get(i).getId().equals(stepId)) {
                route.subList(i, Math.min(route.size(), i + LOOK_AHEAD + 1))
                        .forEach(step -> addCarry(keep, step.getId()));
                break;
            }
        }
        return keep;
    }

    private static void addCarry(Set<Integer> keep, String stepId) {
        Carry carry = CARRY.get(stepId);
        if (carry != null) {
            keep.addAll(carry.getProducts());
            keep.addAll(carry.getUses());
        }
        keep.addAll(KITS.getOrDefault(stepId, Map.of()).keySet());
    }
}
