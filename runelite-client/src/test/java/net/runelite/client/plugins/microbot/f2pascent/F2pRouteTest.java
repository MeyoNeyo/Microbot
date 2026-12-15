package net.runelite.client.plugins.microbot.f2pascent;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.runelite.api.EquipmentInventorySlot;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import net.runelite.api.Skill;
import net.runelite.api.gameval.ItemID;
import org.junit.Test;

public class F2pRouteTest {
    private final List<Step> route = F2pRoute.build();

    /** What the ledger steps of quest block A collect for later quests. */
    private static final Map<Integer, Integer> LEDGER_A = Map.of(ItemID.WOOL, 3, ItemID.ONION, 5, ItemID.GARLIC, 1,
            ItemID.REDBERRIES, 5, ItemID.PINK_SKIRT, 1);

    private static Map<Skill, Integer> allSkills(int level) {
        Map<Skill, Integer> levels = new EnumMap<>(Skill.class);
        for (Skill skill : Skill.values()) {
            levels.put(skill, level);
        }
        return levels;
    }

    private static Map<Quest, QuestState> finished(Quest... quests) {
        Map<Quest, QuestState> states = new HashMap<>();
        for (Quest quest : Quest.values()) {
            states.put(quest, QuestState.NOT_STARTED);
        }
        for (Quest quest : quests) {
            states.put(quest, QuestState.FINISHED);
        }
        return states;
    }

    private String currentId(AccountState state) {
        return Planner.plan(route, state).getCurrent().orElseThrow().getStep().getId();
    }

    @Test
    public void stepIdsAreUnique() {
        Set<String> ids = new HashSet<>();
        for (Step step : route) {
            assertTrue("duplicate id " + step.getId(), ids.add(step.getId()));
        }
    }

    @Test
    public void everyQuestStepIsDoneWhenItsQuestIsDone() {
        for (Step step : route) {
            if (step.getKind() == Step.Kind.QUEST) {
                assertTrue(step.getId(), step.getDone() instanceof Requirements.QuestDone);
                assertEquals(step.getTitle(), ((Requirements.QuestDone) step.getDone()).getQuest().getName());
            }
        }
    }

    @Test
    public void routeStartsByOpeningTheBank() {
        assertEquals(F2pRoute.BANK_SNAPSHOT, route.get(0).getId());
    }

    @Test
    public void accountWhoseBankWasNeverOpenedMustOpenItFirst() {
        AccountState state = AccountState.builder().quests(finished(Quest.COOKS_ASSISTANT)).levels(allSkills(1)).build();

        Plan.Current current = Planner.plan(route, state).getCurrent().orElseThrow();

        assertEquals(F2pRoute.BANK_SNAPSHOT, current.getStep().getId());
        assertEquals(new Outcome(Check.MISSING, "Bank not opened"), current.getProgress());
    }

    @Test
    public void onceTheBankIsKnownThePlanContinuesAtTheFirstUndoneQuest() {
        AccountState state = AccountState.builder().quests(finished(Quest.COOKS_ASSISTANT)).levels(allSkills(1))
                .bankKnown(true).build();

        Plan plan = Planner.plan(route, state);

        assertEquals("quest-rune-mysteries-1", plan.getCurrent().orElseThrow().getStep().getId());
        assertTrue(plan.getDone().stream().anyMatch(s -> s.getId().equals(F2pRoute.BANK_SNAPSHOT)));
    }

    @Test
    public void freshAccountWithKnownBankFirstPutsOnGear() {
        // Even with nothing to bank, an empty weapon and shield slot keep the starter-kit step open.
        AccountState fresh = AccountState.builder().quests(finished()).levels(allSkills(1)).bankKnown(true).build();

        assertEquals(F2pRoute.STARTER_KIT, currentId(fresh));
    }

    @Test
    public void afterQuestBlockAWithItsLedgerItemsAndMeleeTwentyMudfootIsNext() {
        AccountState state = AccountState.builder()
                .quests(finished(Quest.COOKS_ASSISTANT, Quest.SHEEP_SHEARER, Quest.X_MARKS_THE_SPOT,
                        Quest.RUNE_MYSTERIES, Quest.THE_RESTLESS_GHOST, Quest.ROMEO__JULIET,
                        Quest.PIRATES_TREASURE, Quest.MISTHALIN_MYSTERY))
                .levels(allSkills(20))
                .bankKnown(true)
                .bank(LEDGER_A)
                .build();

        assertEquals("quest-mudfoots-big-adventure", currentId(state));
    }

    @Test
    public void readinessGatePassesOnceDragonSlayerIsDoneEvenBelowTargets() {
        Quest[] all = route.stream()
                .filter(s -> s.getKind() == Step.Kind.QUEST)
                .map(s -> ((Requirements.QuestDone) s.getDone()).getQuest())
                .toArray(Quest[]::new);
        AccountState state = AccountState.builder().quests(finished(all)).levels(allSkills(30)).questPoints(44)
                .bankKnown(true).build();

        Plan plan = Planner.plan(route, state);

        assertTrue(plan.getCurrent().isEmpty());
        assertEquals(route.size(), plan.getDone().size());
    }

    @Test
    public void readinessGateBlocksDragonSlayerUntilTargetsAreMet() {
        Quest[] beforeDs1 = route.stream()
                .filter(s -> s.getKind() == Step.Kind.QUEST && !s.getId().equals("quest-dragon-slayer-i"))
                .map(s -> ((Requirements.QuestDone) s.getDone()).getQuest())
                .toArray(Quest[]::new);
        Map<Skill, Integer> levels = allSkills(40);
        levels.put(Skill.SMITHING, 30);
        AccountState state = AccountState.builder().quests(finished(beforeDs1)).levels(levels).questPoints(43)
                .bankKnown(true).build();

        Plan.Current current = Planner.plan(route, state).getCurrent().orElseThrow();

        assertEquals("ds1-readiness", current.getStep().getId());
        assertEquals(Check.MISSING, current.getProgress().getCheck());
        assertTrue(current.getProgress().getDetail(), current.getProgress().getDetail().contains("Smithing 30/34"));
    }

    @Test
    public void readinessGateNeedsAnAntiDragonShieldOnceLevelsAreMet() {
        Quest[] beforeDs1 = route.stream()
                .filter(s -> s.getKind() == Step.Kind.QUEST && !s.getId().equals("quest-dragon-slayer-i"))
                .map(s -> ((Requirements.QuestDone) s.getDone()).getQuest())
                .toArray(Quest[]::new);
        AccountState state = AccountState.builder().quests(finished(beforeDs1)).levels(allSkills(40))
                .questPoints(43).bankKnown(true).build();

        Plan.Current current = Planner.plan(route, state).getCurrent().orElseThrow();

        assertEquals("ds1-readiness", current.getStep().getId());
        assertEquals(Check.MISSING, current.getProgress().getCheck());
        assertTrue(current.getProgress().getDetail(), current.getProgress().getDetail().contains("Anti-dragon shield"));
    }

    private static AccountState.AccountStateBuilder freshFromTutorial() {
        return AccountState.builder().quests(finished()).levels(allSkills(1)).bankKnown(true)
                .inventory(Map.of(ItemID.BRONZE_SWORD, 1, ItemID.WOODEN_SHIELD, 1, ItemID.POT_EMPTY, 1,
                        ItemID.BUCKET_EMPTY, 1, ItemID.BRONZE_AXE, 1, ItemID.TINDERBOX, 1));
    }

    @Test
    public void freshAccountGearsUpAndBanksBeforeTheFirstQuest() {
        Plan.Current current = Planner.plan(route, freshFromTutorial().build()).getCurrent().orElseThrow();

        assertEquals(F2pRoute.STARTER_KIT, current.getStep().getId());
        assertEquals(Check.MISSING, current.getProgress().getCheck());
        assertTrue(current.getProgress().getDetail(),
                current.getProgress().getDetail().contains("wear bronze sword, wear wooden shield, bank 4 items"));
    }

    @Test
    public void gearWornAndOnlyCarryItemsLeftMovesOnToTheFirstQuestPart() {
        AccountState state = freshFromTutorial()
                .equipment(Map.of(EquipmentInventorySlot.WEAPON, ItemID.BRONZE_SWORD,
                        EquipmentInventorySlot.SHIELD, ItemID.WOODEN_SHIELD))
                .inventory(Map.of(ItemID.POT_EMPTY, 1, ItemID.BUCKET_EMPTY, 1, ItemID.COINS, 25))
                .build();

        assertEquals("quest-rune-mysteries-1", currentId(state));
    }

    @Test
    public void wornButStillCarryingStarterItemsIsNotDone() {
        AccountState state = freshFromTutorial()
                .equipment(Map.of(EquipmentInventorySlot.WEAPON, ItemID.BRONZE_SWORD,
                        EquipmentInventorySlot.SHIELD, ItemID.WOODEN_SHIELD))
                .build();

        assertEquals(F2pRoute.STARTER_KIT, currentId(state));
    }

    @Test
    public void onceABlockAQuestIsStartedTheStarterKitStaysPassed() {
        // Inventory still holds the whole starter kit, but a started quest means the route is past it.
        Map<Quest, QuestState> quests = finished();
        quests.put(Quest.COOKS_ASSISTANT, QuestState.IN_PROGRESS);

        assertEquals("quest-rune-mysteries-1", currentId(freshFromTutorial().quests(quests).build()));
    }

    @Test
    public void questPartIsDoneAtItsStageAndWhenTheQuestIsFinished() {
        Requirement part = Requirements.questStage(Quest.RUNE_MYSTERIES, 3, "Sedridor package");
        Map<Quest, QuestState> started = finished();
        started.put(Quest.RUNE_MYSTERIES, QuestState.IN_PROGRESS);

        assertEquals(Check.UNKNOWN, part.check(AccountState.builder().quests(started).build()).getCheck());
        assertEquals(new Outcome(Check.MISSING, "Rune Mysteries: Sedridor package (stage 2/3)"),
                part.check(AccountState.builder().quests(started).questStages(Map.of(Quest.RUNE_MYSTERIES, 2)).build()));
        assertEquals(Check.MET,
                part.check(AccountState.builder().quests(started).questStages(Map.of(Quest.RUNE_MYSTERIES, 3)).build()).getCheck());
        assertEquals(Check.MET, part.check(AccountState.builder().quests(finished(Quest.RUNE_MYSTERIES)).build()).getCheck());
    }

    @Test
    public void questPartsAreSkippedOnceReachedSoTheRouteInterleavesQuests() {
        Map<Quest, QuestState> quests = finished();
        quests.put(Quest.RUNE_MYSTERIES, QuestState.IN_PROGRESS);
        quests.put(Quest.THE_RESTLESS_GHOST, QuestState.IN_PROGRESS);
        AccountState state = freshFromTutorial().quests(quests)
                .questStages(Map.of(Quest.RUNE_MYSTERIES, 1, Quest.THE_RESTLESS_GHOST, 1, Quest.X_MARKS_THE_SPOT, 0,
                        Quest.PIRATES_TREASURE, 0))
                .build();

        assertEquals("quest-cooks-assistant-items", currentId(state));
    }

    @Test
    public void spadeIsBoughtBeforeTheXMarksDigs() {
        List<String> ids = route.stream().map(Step::getId).collect(java.util.stream.Collectors.toList());

        assertTrue(ids.indexOf(F2pRoute.BUY_SPADE) < ids.indexOf("quest-x-marks-the-spot-6"));
        assertTrue(ids.indexOf("quest-x-marks-the-spot-6") < ids.indexOf("quest-x-marks-the-spot"));
    }

    @Test
    public void blockAWithoutTheLedgerItemsSendsTheRouteToGatherThem() {
        AccountState state = AccountState.builder()
                .quests(finished(Quest.COOKS_ASSISTANT, Quest.SHEEP_SHEARER, Quest.X_MARKS_THE_SPOT,
                        Quest.RUNE_MYSTERIES, Quest.THE_RESTLESS_GHOST, Quest.ROMEO__JULIET,
                        Quest.PIRATES_TREASURE, Quest.MISTHALIN_MYSTERY))
                .levels(allSkills(20))
                .bankKnown(true)
                .build();

        assertEquals(F2pRoute.GATHER_WOOL, currentId(state));
    }

    @Test
    public void ledgerStepsStayDoneOnceTheQuestUsingThemIsStarted() {
        // Prince Ali started: its wool, onions, redberries and skirt may be used up already.
        Map<Quest, QuestState> quests = finished(Quest.COOKS_ASSISTANT, Quest.SHEEP_SHEARER, Quest.X_MARKS_THE_SPOT,
                Quest.RUNE_MYSTERIES, Quest.THE_RESTLESS_GHOST, Quest.ROMEO__JULIET,
                Quest.PIRATES_TREASURE, Quest.MISTHALIN_MYSTERY);
        quests.put(Quest.PRINCE_ALI_RESCUE, QuestState.IN_PROGRESS);
        AccountState state = AccountState.builder().quests(quests).levels(allSkills(20)).bankKnown(true)
                .bank(Map.of(ItemID.GARLIC, 1)).build();

        assertEquals("quest-mudfoots-big-adventure", currentId(state));
    }

    @Test
    public void cooksItemsAndWoolAreGatheredInOneTripNorthBeforeHandingIn() {
        List<String> ids = route.stream().map(Step::getId).collect(java.util.stream.Collectors.toList());

        assertTrue(ids.indexOf("quest-cooks-assistant-items") < ids.indexOf("quest-sheep-shearer-wool"));
        assertTrue(ids.indexOf("quest-sheep-shearer-wool") < ids.indexOf("quest-cooks-assistant"));
        assertTrue(ids.indexOf("quest-cooks-assistant") < ids.indexOf("quest-sheep-shearer"));
        assertTrue(ids.indexOf("quest-sheep-shearer") < ids.indexOf(F2pRoute.GATHER_WOOL));
        assertTrue(ids.indexOf(F2pRoute.GATHER_ONIONS) < ids.indexOf(F2pRoute.DROP_SHEARS));
    }

    @Test
    public void cooksItemsPartIsDoneWithTheItemsCarriedOrTheQuestFinished() {
        Step items = route.stream().filter(s -> s.getId().equals("quest-cooks-assistant-items")).findFirst().orElseThrow();
        AccountState carrying = AccountState.builder().quests(finished())
                .inventory(Map.of(ItemID.EGG, 1, ItemID.BUCKET_MILK, 1, ItemID.POT_FLOUR, 1)).build();
        AccountState eggOnly = AccountState.builder().quests(finished()).inventory(Map.of(ItemID.EGG, 1)).build();

        assertEquals(Check.MET, items.getDone().check(carrying).getCheck());
        assertEquals(Check.MISSING, items.getDone().check(eggOnly).getCheck());
        assertEquals(Check.MET, items.getDone().check(AccountState.builder()
                .quests(finished(Quest.COOKS_ASSISTANT)).build()).getCheck());
    }
}
