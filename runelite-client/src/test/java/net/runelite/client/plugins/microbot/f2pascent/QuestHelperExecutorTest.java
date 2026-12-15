package net.runelite.client.plugins.microbot.f2pascent;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.lang.reflect.Field;
import java.util.Optional;
import net.runelite.api.Quest;
import net.runelite.client.plugins.microbot.questhelper.QuestScript;
import org.junit.Test;

public class QuestHelperExecutorTest {
    /** The Quest Helper as far as the executor sees it. */
    private static final class FakeControl implements QuestHelperControl {
        boolean active = true;
        boolean on;
        String selected;
        String scriptStatus = "";
        String stepText = "Talk to the Cook in Lumbridge Castle.";
        int stops;

        @Override
        public Optional<String> selectedQuest() {
            return Optional.ofNullable(selected);
        }

        @Override
        public boolean run(String questName) {
            if (active && !questName.equals(selected)) {
                selected = questName;
                on = true;
            }
            return active;
        }

        @Override
        public boolean isOn() {
            return on;
        }

        @Override
        public void stop() {
            stops++;
            on = false;
            selected = null;
        }

        @Override
        public String activeStepText() {
            return stepText;
        }

        @Override
        public String scriptStatus() {
            return scriptStatus;
        }
    }

    private final Step step = F2pRoute.build().stream()
            .filter(s -> s.getId().equals("quest-cooks-assistant")).findFirst().orElseThrow();
    private final FakeControl control = new FakeControl();
    private long now = 1_000_000;
    private final QuestHelperExecutor executor = new QuestHelperExecutor(Quest.COOKS_ASSISTANT, control, () -> now);

    @Test
    public void selectsTheQuestAndShowsTheHelpersStep() {
        assertEquals(StepExecutor.Result.WORKING, executor.execute(step));

        assertEquals("Cook's Assistant", control.selected);
        assertEquals("Quest Helper: Talk to the Cook in Lumbridge Castle.", executor.status());
    }

    @Test
    public void inactiveQuestHelperFailsAfterThreeAttempts() {
        control.active = false;

        assertEquals(StepExecutor.Result.WORKING, executor.execute(step));
        assertEquals(StepExecutor.Result.WORKING, executor.execute(step));
        assertEquals(StepExecutor.Result.FAILED, executor.execute(step));
        assertEquals("Quest Helper is not active or has no helper for Cook's Assistant (3/3)", executor.status());
    }

    @Test
    public void shortPauseKeepsWorkingAndLongPauseFailsWithTheHelpersReason() {
        control.scriptStatus = "Quest helper: paused, this step is not automated.";

        assertEquals(StepExecutor.Result.WORKING, executor.execute(step));
        now += QuestHelperExecutor.PAUSE_LIMIT_MS - 1;
        assertEquals(StepExecutor.Result.WORKING, executor.execute(step));
        now += 1;
        assertEquals(StepExecutor.Result.FAILED, executor.execute(step));
        assertEquals("Quest Helper stuck for 120 s: Quest helper: paused, this step is not automated.", executor.status());
    }

    @Test
    public void progressBetweenPausesStartsThePauseClockAgain() {
        control.scriptStatus = "Quest helper: waiting for the NPC for this step to appear.";
        executor.execute(step);
        now += QuestHelperExecutor.PAUSE_LIMIT_MS - 1;
        control.scriptStatus = "Walking to the Cook";
        executor.execute(step);
        control.scriptStatus = "Quest helper: waiting for the NPC for this step to appear.";
        now += 1;

        assertEquals(StepExecutor.Result.WORKING, executor.execute(step));
    }

    @Test
    public void stopDeselectsOnlyItsOwnQuest() {
        executor.execute(step);
        control.selected = "Sheep Shearer";
        executor.stop();
        assertEquals(0, control.stops);

        executor.execute(step);
        executor.stop();
        assertEquals(1, control.stops);
    }

    @Test
    public void stopBeforeRunningLeavesTheHelperAlone() {
        control.selected = "Cook's Assistant";

        executor.stop();

        assertEquals(0, control.stops);
    }

    @Test
    public void theHelperWritesTheScriptStatusItself() {
        assertFalse(executor.ownsScriptStatus());
    }

    /** If QuestScript rewords a pause status, the stuck detection would go blind; this catches it. */
    @Test
    public void pausePrefixesMatchQuestScriptsOwnStatuses() throws Exception {
        for (String field : new String[] {"MANUAL_STEP_STATUS", "NPC_WAIT_STATUS", "OPTION_CHOICE_NEEDED_STATUS",
                "DEFINED_POINT_UNREACHABLE_STATUS_PREFIX"}) {
            Field f = QuestScript.class.getDeclaredField(field);
            f.setAccessible(true);
            String text = (String) f.get(null);
            assertTrue(field + ": " + text, QuestHelperExecutor.isPause(text));
        }
    }

    @Test
    public void helperThatTurnsItselfOffFailsTheStepWithItsReason() {
        executor.execute(step);
        control.on = false;
        control.scriptStatus = "Quest helper stopped: no route to the Cook";

        assertEquals(StepExecutor.Result.FAILED, executor.execute(step));
        assertEquals("Quest Helper turned off: Quest helper stopped: no route to the Cook", executor.status());
    }

    @Test
    public void stopWhileTheStartIsStillQueuedStillStopsTheHelper() {
        executor.execute(step);
        control.selected = null;

        executor.stop();

        assertEquals(1, control.stops);
    }
}
