package net.runelite.client.plugins.microbot.f2pascent;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import net.runelite.api.Skill;
import org.junit.Test;

public class PlannerTest {
    private static Step quest(Quest quest, Requirement... requires) {
        return new Step(quest.name(), quest.getName(), Step.Kind.QUEST, Requirements.questDone(quest), List.of(requires));
    }

    private static List<String> ids(List<Step> steps) {
        return steps.stream().map(Step::getId).collect(Collectors.toList());
    }

    private static final List<Step> ROUTE = List.of(
            quest(Quest.COOKS_ASSISTANT),
            quest(Quest.SHEEP_SHEARER),
            quest(Quest.RUNE_MYSTERIES, Requirements.skillAtLeast(Skill.MINING, 10)),
            quest(Quest.IMP_CATCHER),
            quest(Quest.DEMON_SLAYER),
            quest(Quest.WITCHS_POTION));

    private static Map<Quest, QuestState> allStates(QuestState state) {
        return ROUTE.stream().collect(Collectors.toMap(
                s -> ((Requirements.QuestDone) s.getDone()).getQuest(), s -> state));
    }

    @Test
    public void currentIsFirstNotDoneStepAndDoneStepsAreSkipped() {
        Map<Quest, QuestState> quests = new HashMap<>(allStates(QuestState.NOT_STARTED));
        quests.put(Quest.COOKS_ASSISTANT, QuestState.FINISHED);
        quests.put(Quest.SHEEP_SHEARER, QuestState.FINISHED);
        quests.put(Quest.IMP_CATCHER, QuestState.FINISHED);
        AccountState state = AccountState.builder().quests(quests).levels(Map.of(Skill.MINING, 10)).build();

        Plan plan = Planner.plan(ROUTE, state);

        assertEquals("RUNE_MYSTERIES", plan.getCurrent().orElseThrow().getStep().getId());
        assertEquals(List.of("COOKS_ASSISTANT", "SHEEP_SHEARER", "IMP_CATCHER"), ids(plan.getDone()));
        assertEquals(List.of("DEMON_SLAYER", "WITCHS_POTION"), ids(plan.getNext()));
        assertEquals(6, plan.getTotalSteps());
    }

    @Test
    public void inProgressQuestIsTheCurrentStep() {
        Map<Quest, QuestState> quests = new HashMap<>(allStates(QuestState.NOT_STARTED));
        quests.put(Quest.COOKS_ASSISTANT, QuestState.IN_PROGRESS);

        Plan plan = Planner.plan(ROUTE, AccountState.builder().quests(quests).build());

        assertEquals("COOKS_ASSISTANT", plan.getCurrent().orElseThrow().getStep().getId());
        assertEquals(Check.MISSING, plan.getCurrent().orElseThrow().getProgress().getCheck());
    }

    @Test
    public void unknownDoneCheckCountsAsNotDone() {
        Plan plan = Planner.plan(ROUTE, AccountState.builder().build());

        Plan.Current current = plan.getCurrent().orElseThrow();
        assertEquals("COOKS_ASSISTANT", current.getStep().getId());
        assertEquals(Check.UNKNOWN, current.getProgress().getCheck());
        assertTrue(plan.getDone().isEmpty());
    }

    @Test
    public void unmetRequirementOfCurrentStepIsReportedMissing() {
        Map<Quest, QuestState> quests = new HashMap<>(allStates(QuestState.NOT_STARTED));
        quests.put(Quest.COOKS_ASSISTANT, QuestState.FINISHED);
        quests.put(Quest.SHEEP_SHEARER, QuestState.FINISHED);
        AccountState state = AccountState.builder().quests(quests).levels(Map.of(Skill.MINING, 5)).build();

        Plan.Current current = Planner.plan(ROUTE, state).getCurrent().orElseThrow();

        assertEquals("RUNE_MYSTERIES", current.getStep().getId());
        assertEquals(List.of(new Outcome(Check.MISSING, "Mining 5/10")), current.getRequirements());
    }

    @Test
    public void nextHoldsAtMostThreeSteps() {
        Plan plan = Planner.plan(ROUTE, AccountState.builder().quests(allStates(QuestState.NOT_STARTED)).build());

        assertEquals(List.of("SHEEP_SHEARER", "RUNE_MYSTERIES", "IMP_CATCHER"), ids(plan.getNext()));
    }

    @Test
    public void previousIsTheLastDoneStepBeforeTheCurrentOneNotOneDoneOutOfOrder() {
        Map<Quest, QuestState> quests = new HashMap<>(allStates(QuestState.NOT_STARTED));
        quests.put(Quest.COOKS_ASSISTANT, QuestState.FINISHED);
        quests.put(Quest.SHEEP_SHEARER, QuestState.FINISHED);
        quests.put(Quest.IMP_CATCHER, QuestState.FINISHED);

        Plan plan = Planner.plan(ROUTE, AccountState.builder().quests(quests).build());

        assertEquals("SHEEP_SHEARER", plan.getPrevious().orElseThrow().getId());
    }

    @Test
    public void nothingDoneHasNoPreviousStep() {
        Plan plan = Planner.plan(ROUTE, AccountState.builder().quests(allStates(QuestState.NOT_STARTED)).build());

        assertFalse(plan.getPrevious().isPresent());
    }

    @Test
    public void finishedRouteHasTheLastStepAsPrevious() {
        Plan plan = Planner.plan(ROUTE, AccountState.builder().quests(allStates(QuestState.FINISHED)).build());

        assertEquals("WITCHS_POTION", plan.getPrevious().orElseThrow().getId());
    }

    @Test
    public void finishedRouteHasNoCurrentStep() {
        Plan plan = Planner.plan(ROUTE, AccountState.builder().quests(allStates(QuestState.FINISHED)).build());

        assertFalse(plan.getCurrent().isPresent());
        assertEquals(6, plan.getDone().size());
        assertTrue(plan.getNext().isEmpty());
    }
}
