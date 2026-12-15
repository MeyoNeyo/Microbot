package net.runelite.client.plugins.microbot.f2pascent;

import static net.runelite.client.plugins.microbot.f2pascent.Requirements.allOf;
import static net.runelite.client.plugins.microbot.f2pascent.Requirements.anyOf;
import static net.runelite.client.plugins.microbot.f2pascent.Requirements.bankKnown;
import static net.runelite.client.plugins.microbot.f2pascent.Requirements.itemCarried;
import static net.runelite.client.plugins.microbot.f2pascent.Requirements.itemOwned;
import static net.runelite.client.plugins.microbot.f2pascent.Requirements.loadoutReady;
import static net.runelite.client.plugins.microbot.f2pascent.Requirements.questDone;
import static net.runelite.client.plugins.microbot.f2pascent.Requirements.questPointsAtLeast;
import static net.runelite.client.plugins.microbot.f2pascent.Requirements.questStage;
import static net.runelite.client.plugins.microbot.f2pascent.Requirements.questStarted;
import static net.runelite.client.plugins.microbot.f2pascent.Requirements.skillAtLeast;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.runelite.api.EquipmentInventorySlot;
import net.runelite.api.Quest;
import net.runelite.api.Skill;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.ItemID;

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

    private F2pRoute() {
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
                quest(Quest.COOKS_ASSISTANT),
                quest(Quest.SHEEP_SHEARER),
                // Trip 2, Lumbridge swamp and Draynor: ghost, then the X Marks digs.
                part(Quest.THE_RESTLESS_GHOST, 3, "Urhney, ghost"),
                new Step(BUY_SPADE, "Buy a spade", Step.Kind.GATE,
                        anyOf(itemCarried(ItemID.SPADE, "Spade"),
                                allOf(questDone(Quest.X_MARKS_THE_SPOT), questDone(Quest.PIRATES_TREASURE))),
                        List.of()),
                part(Quest.X_MARKS_THE_SPOT, 6, "four digs"),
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
                // Trip 6, Falador park dig, then back via the Wizards' Tower to Lumbridge.
                quest(Quest.PIRATES_TREASURE),
                quest(Quest.RUNE_MYSTERIES),
                quest(Quest.THE_RESTLESS_GHOST),
                quest(Quest.MISTHALIN_MYSTERY),
                train("melee-20", "Melee 20/20/20", melee(20)),
                quest(Quest.MUDFOOTS_BIG_ADVENTURE),
                // Quest block B
                quest(Quest.PRINCE_ALI_RESCUE),
                quest(Quest.IMP_CATCHER),
                quest(Quest.ERNEST_THE_CHICKEN),
                quest(Quest.VAMPYRE_SLAYER),
                quest(Quest.DORICS_QUEST,
                        itemOwned(ItemID.CLAY, 6, "Clay"),
                        itemOwned(ItemID.COPPER_ORE, 4, "Copper ore"),
                        itemOwned(ItemID.IRON_ORE, 2, "Iron ore")),
                quest(Quest.GOBLIN_DIPLOMACY),
                quest(Quest.BLACK_KNIGHTS_FORTRESS, questPointsAtLeast(12)),
                quest(Quest.DEMON_SLAYER),
                quest(Quest.BELOW_ICE_MOUNTAIN, questPointsAtLeast(16)),
                quest(Quest.THE_KNIGHTS_SWORD, skillAtLeast(Skill.MINING, 10), skillAtLeast(Skill.COOKING, 10)),
                quest(Quest.WITCHS_POTION),
                quest(Quest.THE_IDES_OF_MILK),
                train("melee-30", "Melee 30/30/30", melee(30)),
                quest(Quest.THE_CORSAIR_CURSE),
                // Phase 6. The gate also counts as passed once Dragon Slayer I is done, so an
                // account that did the quest below these levels does not stall here.
                new Step("ds1-readiness", "Dragon Slayer I readiness", Step.Kind.GATE,
                        anyOf(allOf(melee(40),
                                        skillAtLeast(Skill.HITPOINTS, 40),
                                        skillAtLeast(Skill.PRAYER, 31),
                                        skillAtLeast(Skill.SMITHING, 34),
                                        skillAtLeast(Skill.CRAFTING, 8),
                                        questPointsAtLeast(32),
                                        itemOwned(ItemID.ANTIDRAGONBREATHSHIELD, 1, "Anti-dragon shield")),
                                questDone(Quest.DRAGON_SLAYER_I)),
                        List.of()),
                quest(Quest.DRAGON_SLAYER_I));
    }

    private static Step quest(Quest quest, Requirement... requires) {
        return new Step(questId(quest), quest.getName(), Step.Kind.QUEST, questDone(quest), List.of(requires));
    }

    /** Id "quest-<name>-<stage>", for example quest-rune-mysteries-3. */
    private static Step part(Quest quest, int stage, String what) {
        return new Step(questId(quest) + "-" + stage, quest.getName() + ": " + what, Step.Kind.QUEST_PART,
                questStage(quest, stage, what), List.of());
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

    private static Requirement melee(int level) {
        return allOf(skillAtLeast(Skill.ATTACK, level),
                skillAtLeast(Skill.STRENGTH, level),
                skillAtLeast(Skill.DEFENCE, level));
    }
}
