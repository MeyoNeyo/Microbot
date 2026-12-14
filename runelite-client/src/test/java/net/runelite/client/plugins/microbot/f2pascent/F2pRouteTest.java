package net.runelite.client.plugins.microbot.f2pascent;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import net.runelite.api.Skill;
import org.junit.Test;

public class F2pRouteTest {
    private final List<Step> route = F2pRoute.build();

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
        assertEquals(new Outcome(Check.MISSING, "Bank never opened in this client"), current.getProgress());
    }

    @Test
    public void onceTheBankIsKnownThePlanContinuesAtTheFirstUndoneQuest() {
        AccountState state = AccountState.builder().quests(finished(Quest.COOKS_ASSISTANT)).levels(allSkills(1))
                .bankKnown(true).build();

        Plan plan = Planner.plan(route, state);

        assertEquals("quest-sheep-shearer", plan.getCurrent().orElseThrow().getStep().getId());
        assertTrue(plan.getDone().stream().anyMatch(s -> s.getId().equals(F2pRoute.BANK_SNAPSHOT)));
    }

    @Test
    public void freshAccountWithKnownBankStartsWithCooksAssistant() {
        AccountState fresh = AccountState.builder().quests(finished()).levels(allSkills(1)).bankKnown(true).build();

        assertEquals("quest-cooks-assistant", currentId(fresh));
    }

    @Test
    public void afterQuestBlockAAndMeleeTwentyMudfootIsNext() {
        AccountState state = AccountState.builder()
                .quests(finished(Quest.COOKS_ASSISTANT, Quest.SHEEP_SHEARER, Quest.X_MARKS_THE_SPOT,
                        Quest.RUNE_MYSTERIES, Quest.THE_RESTLESS_GHOST, Quest.ROMEO__JULIET,
                        Quest.PIRATES_TREASURE, Quest.MISTHALIN_MYSTERY))
                .levels(allSkills(20))
                .bankKnown(true)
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
}
