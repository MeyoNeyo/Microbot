package net.runelite.client.plugins.microbot.f2pascent;

import static org.junit.Assert.assertEquals;

import java.awt.Color;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.stream.Collectors;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import net.runelite.api.Skill;
import net.runelite.api.gameval.ItemID;
import org.junit.Test;

public class StatusLinesTest {
    private static final F2pAscentRunner.Status WORKING =
            new F2pAscentRunner.Status(F2pAscentRunner.State.WORKING, "Bank opened");

    private static Step quest(Quest quest, Requirement... requires) {
        return new Step(quest.name(), quest.getName(), Step.Kind.QUEST, Requirements.questDone(quest), List.of(requires));
    }

    private static Optional<F2pAscentScript.Snapshot> snapshot(List<Step> route, AccountState account) {
        return Optional.of(new F2pAscentScript.Snapshot(account, Planner.plan(route, account), TradeUnlock.evaluate(account)));
    }

    private static List<String> text(List<StatusLines.Line> lines) {
        return lines.stream().map(l -> l.getLabel() + " " + l.getValue()).collect(Collectors.toList());
    }

    @Test
    public void beforeLoginOnlyTheWaitAndTheRunnerAreShown() {
        List<StatusLines.Line> lines = StatusLines.build(Optional.empty(), true, WORKING);

        assertEquals(List.of("Now: waiting for login", "Run: off (plan only)"), text(lines));
    }

    @Test
    public void freshAccountShowsTheBankStepWithShortBullets() {
        AccountState account = AccountState.builder().build();

        List<StatusLines.Line> lines = StatusLines.build(snapshot(F2pRoute.build(), account), false, WORKING);

        assertEquals(List.of(
                "Prev: -",
                "Now: Open the bank once",
                "Need: Bank not opened",
                "Next: Gear up, bank the rest",
                " Rune Mysteries: Duke Horacio",
                "Run: working: Bank opened",
                "Trade: QP 0/10 · Lvl 0/100 · h ?"), text(lines));
    }

    @Test
    public void aGraveIsShownFirstWithItsTimeLeft() {
        AccountState account = AccountState.builder().graveSeconds(OptionalInt.of(740)).build();

        assertEquals("Grave: 12:20 left", text(StatusLines.build(snapshot(F2pRoute.build(), account), false, WORKING)).get(0));
    }

    @Test
    public void itemsTheBankMayHoldAreShownWithAQuestionMarkAndTheReasonDropped() {
        List<Step> route = List.of(
                quest(Quest.COOKS_ASSISTANT),
                quest(Quest.DORICS_QUEST,
                        Requirements.itemOwned(ItemID.CLAY, 6, "Clay"),
                        Requirements.skillAtLeast(Skill.MINING, 10)));
        AccountState account = AccountState.builder()
                .quests(Map.of(Quest.COOKS_ASSISTANT, QuestState.FINISHED, Quest.DORICS_QUEST, QuestState.NOT_STARTED))
                .inventory(Map.of(ItemID.CLAY, 2))
                .levels(Map.of(Skill.MINING, 4))
                .build();

        List<StatusLines.Line> lines = StatusLines.build(snapshot(route, account), false, WORKING);

        assertEquals(List.of(
                "Prev: Cook's Assistant",
                "Now: Doric's Quest",
                "Need: Clay 2/6 ?",
                " Mining 4/10",
                "Run: working: Bank opened",
                "Trade: QP 0/10 · Lvl 0/100 · h ?"), text(lines));
        assertEquals(Color.ORANGE, lines.get(2).getColor());
        assertEquals(Color.RED, lines.get(3).getColor());
    }

    @Test
    public void questWhoseStateIsNotLoadedNeedsItsState() {
        List<StatusLines.Line> lines = StatusLines.build(
                snapshot(List.of(quest(Quest.COOKS_ASSISTANT)), AccountState.builder().build()), false, WORKING);

        assertEquals("Need: Quest state ?", text(lines).get(2));
    }

    @Test
    public void trainingProgressGetsOneLineForEachSkillStillShort() {
        Step melee = new Step("melee-20", "Melee 20/20/20", Step.Kind.TRAIN, Requirements.allOf(
                Requirements.skillAtLeast(Skill.ATTACK, 20),
                Requirements.skillAtLeast(Skill.STRENGTH, 20),
                Requirements.skillAtLeast(Skill.DEFENCE, 20)), List.of());
        AccountState account = AccountState.builder()
                .levels(Map.of(Skill.ATTACK, 20, Skill.STRENGTH, 12, Skill.DEFENCE, 7))
                .build();

        List<String> lines = text(StatusLines.build(snapshot(List.of(melee), account), false, WORKING));

        assertEquals(List.of("Need: Strength 12/20", " Defence 7/20"), lines.subList(2, 4));
    }

    @Test
    public void moreNeedsThanFitAreCountedNotListed() {
        Step step = quest(Quest.DORICS_QUEST,
                Requirements.skillAtLeast(Skill.ATTACK, 5),
                Requirements.skillAtLeast(Skill.STRENGTH, 5),
                Requirements.skillAtLeast(Skill.DEFENCE, 5),
                Requirements.skillAtLeast(Skill.MINING, 5),
                Requirements.skillAtLeast(Skill.COOKING, 5));
        AccountState account = AccountState.builder().quests(Map.of(Quest.DORICS_QUEST, QuestState.NOT_STARTED)).build();

        List<String> lines = text(StatusLines.build(snapshot(List.of(step), account), false, WORKING));

        assertEquals(List.of("Need: Attack ?/5", " Strength ?/5", " Defence ?/5", " +2 more"), lines.subList(2, 6));
    }

    @Test
    public void finishedRouteShowsTheLastStepAsPreviousAndNoNeeds() {
        AccountState account = AccountState.builder()
                .quests(Map.of(Quest.COOKS_ASSISTANT, QuestState.FINISHED))
                .tradeConfirmedManually(true)
                .build();

        List<String> lines = text(StatusLines.build(snapshot(List.of(quest(Quest.COOKS_ASSISTANT)), account), false,
                new F2pAscentRunner.Status(F2pAscentRunner.State.IDLE, "route complete")));

        assertEquals(List.of("Prev: Cook's Assistant", "Now: route done", "Run: idle: route complete", "Trade: ticked"), lines);
    }

    @Test
    public void runnerStatesReadShortAndAFailureIsRed() {
        AccountState account = AccountState.builder()
                .questPoints(12)
                .totalLevel(130)
                .playtimeMinutes(OptionalInt.of(5 * 60 + 7))
                .build();
        Optional<F2pAscentScript.Snapshot> snapshot = snapshot(List.of(quest(Quest.COOKS_ASSISTANT)), account);

        StatusLines.Line failed = run(StatusLines.build(snapshot, false,
                new F2pAscentRunner.Status(F2pAscentRunner.State.FAILED, "Could not reach the bank (3/3)")));
        StatusLines.Line noExecutor = run(StatusLines.build(snapshot, false,
                new F2pAscentRunner.Status(F2pAscentRunner.State.WAITING_FOR_EXECUTOR, "")));
        StatusLines.Line trade = StatusLines.build(snapshot, false, WORKING).get(4);

        assertEquals("FAILED: Could not reach th..", failed.getValue());
        assertEquals(Color.RED, failed.getColor());
        assertEquals("no executor", noExecutor.getValue());
        assertEquals("QP 12/10 · Lvl 130/100 · h 5:07/20", trade.getValue());
        assertEquals(Color.RED, trade.getColor());
    }

    @Test
    public void anUnlockedTradeNeedsNoNumbers() {
        AccountState account = AccountState.builder().tradeUnlockedBefore(true).build();

        StatusLines.Line trade = StatusLines.build(snapshot(List.of(quest(Quest.COOKS_ASSISTANT)), account), false, WORKING)
                .stream().filter(line -> line.getLabel().equals("Trade:")).findFirst().orElseThrow();

        assertEquals("unlocked", trade.getValue());
        assertEquals(Color.GREEN, trade.getColor());
    }

    private static StatusLines.Line run(List<StatusLines.Line> lines) {
        return lines.stream().filter(l -> l.getLabel().equals("Run:")).findFirst().orElseThrow();
    }
}
