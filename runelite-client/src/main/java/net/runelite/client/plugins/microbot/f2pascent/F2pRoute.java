package net.runelite.client.plugins.microbot.f2pascent;

import static net.runelite.client.plugins.microbot.f2pascent.Requirements.allOf;
import static net.runelite.client.plugins.microbot.f2pascent.Requirements.anyOf;
import static net.runelite.client.plugins.microbot.f2pascent.Requirements.bankKnown;
import static net.runelite.client.plugins.microbot.f2pascent.Requirements.itemOwned;
import static net.runelite.client.plugins.microbot.f2pascent.Requirements.loadoutReady;
import static net.runelite.client.plugins.microbot.f2pascent.Requirements.questDone;
import static net.runelite.client.plugins.microbot.f2pascent.Requirements.questPointsAtLeast;
import static net.runelite.client.plugins.microbot.f2pascent.Requirements.questStarted;
import static net.runelite.client.plugins.microbot.f2pascent.Requirements.skillAtLeast;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.runelite.api.EquipmentInventorySlot;
import net.runelite.api.Quest;
import net.runelite.api.Skill;
import net.runelite.api.gameval.ItemID;

/**
 * The free-to-play route from docs/fork/f2p-route.md (sections 3, 4 and phase 6) as data.
 * Shield of Arrav is skipped: it needs a second player.
 */
public final class F2pRoute {
    public static final String BANK_SNAPSHOT = "bank-snapshot";
    public static final String STARTER_KIT = "starter-kit";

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
                // Passed for good once the first quest is started, so later gear and quest items
                // in the inventory do not send the route back here.
                new Step(STARTER_KIT, "Gear up, bank the rest", Step.Kind.GATE,
                        anyOf(questStarted(Quest.COOKS_ASSISTANT), loadoutReady(STARTER_LOADOUT)), List.of()),
                // Quest block A
                quest(Quest.COOKS_ASSISTANT),
                quest(Quest.SHEEP_SHEARER),
                quest(Quest.X_MARKS_THE_SPOT),
                quest(Quest.RUNE_MYSTERIES),
                quest(Quest.THE_RESTLESS_GHOST),
                quest(Quest.ROMEO__JULIET),
                quest(Quest.PIRATES_TREASURE),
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
        String id = "quest-" + quest.name().toLowerCase(Locale.ROOT).replaceAll("_+", "-");
        return new Step(id, quest.getName(), Step.Kind.QUEST, questDone(quest), List.of(requires));
    }

    private static Step train(String id, String title, Requirement target) {
        return new Step(id, title, Step.Kind.TRAIN, target, List.of());
    }

    private static Requirement melee(int level) {
        return allOf(skillAtLeast(Skill.ATTACK, level),
                skillAtLeast(Skill.STRENGTH, level),
                skillAtLeast(Skill.DEFENCE, level));
    }
}
