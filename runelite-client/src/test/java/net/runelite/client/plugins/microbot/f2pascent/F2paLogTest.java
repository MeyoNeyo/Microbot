package net.runelite.client.plugins.microbot.f2pascent;

import static org.junit.Assert.assertEquals;

import java.util.Map;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import org.junit.Test;

public class F2paLogTest {
    @Test
    public void plainValuesStayBareAndOthersAreQuotedAndEscaped() {
        assertEquals("[F2PA] event=executor step=bank-snapshot result=FAILED status=\"Bank \\\"A\\\" (3/3)\" note=\"\" x=-",
                F2paLog.format("executor", "step", "bank-snapshot", "result", StepExecutor.Result.FAILED,
                        "status", "Bank \"A\" (3/3)", "note", "", "x", null));
    }

    @Test
    public void aLineBreakInAValueNeverSplitsTheLine() {
        assertEquals("[F2PA] event=error reason=\"first second\"", F2paLog.format("error", "reason", "first\r\nsecond"));
    }

    @Test
    public void planLineNamesDoneCountAndPreviousCurrentAndNextSteps() {
        AccountState account = AccountState.builder()
                .bankKnown(true)
                .quests(Map.of(Quest.COOKS_ASSISTANT, QuestState.NOT_STARTED))
                .build();

        String line = F2paLog.plan(Planner.plan(F2pRoute.build(), account));

        assertEquals("[F2PA] event=plan done=1/" + F2pRoute.build().size() + " prev=bank-snapshot now=starter-kit"
                + " next=quest-rune-mysteries-1,quest-the-restless-ghost-1,quest-cooks-assistant-items", line);
    }

    @Test
    public void planLineBeforeAnythingIsDoneHasNoPreviousStep() {
        String line = F2paLog.plan(Planner.plan(F2pRoute.build(), AccountState.builder().build()));

        assertEquals("[F2PA] event=plan done=0/" + F2pRoute.build().size() + " prev=- now=bank-snapshot"
                + " next=starter-kit,quest-rune-mysteries-1,quest-the-restless-ghost-1", line);
    }

    @Test
    public void doneLineListsEveryDoneStepInRouteOrder() {
        AccountState account = AccountState.builder()
                .bankKnown(true)
                .quests(Map.of(Quest.COOKS_ASSISTANT, QuestState.NOT_STARTED))
                .build();

        assertEquals("[F2PA] event=done steps=bank-snapshot",
                F2paLog.doneSteps(Planner.plan(F2pRoute.build(), account)));
        assertEquals("[F2PA] event=done steps=-",
                F2paLog.doneSteps(Planner.plan(F2pRoute.build(), AccountState.builder().build())));
    }
}
