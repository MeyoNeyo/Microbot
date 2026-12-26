package net.runelite.client.plugins.microbot.f2pascent;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.lang.reflect.Field;
import java.util.Optional;
import net.runelite.api.Quest;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.plugins.microbot.questhelper.QuestScript;
import org.junit.Test;

public class QuestHelperExecutorTest {
    /** The Quest Helper as far as the executor sees it; a start shows up at once unless held. */
    private static final class FakeControl implements QuestHelperControl {
        boolean active = true;
        boolean holdStart;
        boolean on;
        String selected;
        String scriptStatus = "";
        String stepText = "Talk to the Cook in Lumbridge Castle.";
        int starts;
        int stops;
        /** Set while the step's object is behind a wall or shut door next to the player. */
        WorldPoint walledOffEntry;
        /** The NPC the step talks to can be clicked, though the helper is still walking. */
        boolean npcInSight;
        int talks;
        int lessons;
        /** The item on the ground the step asks for. */
        String onGround;
        boolean chestOpen;
        int searches;
        int takes;
        boolean walkSucceeds = true;
        private String question = "Select an option";
        java.util.List<String> menu = java.util.List.of();
        final java.util.List<String> picked = new java.util.ArrayList<>();
        final java.util.List<WorldPoint> walks = new java.util.ArrayList<>();

        @Override
        public Optional<String> selectedQuest() {
            return Optional.ofNullable(selected);
        }

        @Override
        public boolean start(String questName) {
            if (!active) {
                return false;
            }
            starts++;
            if (!holdStart) {
                selected = questName;
                on = true;
            }
            return true;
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

        @Override
        public void correctActiveStep() {
            lessons++;
        }

        @Override
        public Optional<WorldPoint> walledOffEntry() {
            return Optional.ofNullable(walledOffEntry);
        }

        @Override
        public boolean talkToStepNpc() {
            if (npcInSight) {
                talks++;
            }
            return npcInSight;
        }

        @Override
        public Optional<String> fightInInstance() {
            return Optional.empty();
        }

        @Override
        public Optional<String> takeStepItem() {
            if (onGround != null) {
                takes++;
            }
            return Optional.ofNullable(onGround);
        }

        @Override
        public Optional<String> searchOpenChest() {
            if (chestOpen) {
                searches++;
            }
            return chestOpen ? Optional.of("map piece") : Optional.empty();
        }

        @Override
        public java.util.List<String> menuOptions() {
            return menu;
        }

        @Override
        public String menuQuestion() {
            return question;
        }

        @Override
        public boolean pickOption(String option) {
            picked.add(option);
            menu = java.util.List.of();
            return true;
        }

        @Override
        public boolean walkTo(WorldPoint tile) {
            walks.add(tile);
            if (walkSucceeds) {
                walledOffEntry = null;
            }
            return walkSucceeds;
        }
    }

    private final Step step = F2pRoute.build().stream()
            .filter(s -> s.getId().equals("quest-cooks-assistant")).findFirst().orElseThrow();
    private final FakeControl control = new FakeControl();
    private long now = 1_000_000;
    private final QuestHelperExecutor executor = new QuestHelperExecutor(Quest.COOKS_ASSISTANT, control, () -> now);

    /** Inside Wydin's back room, east of the crate the helper clicks from the wrong side of the wall. */
    private static final WorldPoint BACK_ROOM = new WorldPoint(3010, 3207, 0);

    /**
     * Run of 2026-12-21: the helper's walk to Wydin's crate ended outside the west wall of the back
     * room, and its click was "I can't reach that" every eight seconds for minutes.
     */
    @Test
    public void anObjectBehindAWallIsReachedThroughTheDoorThenTheHelperGoesOn() {
        executor.execute(step);
        executor.execute(step);
        control.walledOffEntry = BACK_ROOM;

        for (int tick = 1; tick < QuestHelperExecutor.WALL_TICKS; tick++) {
            assertEquals(StepExecutor.Result.WORKING, executor.execute(step));
        }
        assertTrue("waits a moment: the helper may still be on its way", control.walks.isEmpty());

        assertEquals(StepExecutor.Result.WORKING, executor.execute(step));

        assertEquals(java.util.List.of(BACK_ROOM), control.walks);
        assertEquals("the helper is off while F2P Ascent walks", 1, control.stops);
        executor.execute(step);
        assertEquals("then the helper is started again", 2, control.starts);
    }

    /** The steps change within one talk, so each tick teaches the step of the moment; not before the helper runs. */
    @Test
    public void theActiveStepIsTaughtRewordedOptionsEveryTickTheHelperRuns() {
        executor.execute(step);
        assertEquals(0, control.lessons);

        executor.execute(step);
        executor.execute(step);

        assertEquals(2, control.lessons);
    }

    /** Run of 2026-12-26: Melzar's chest was opened and shut again before the helper looked at it. */
    @Test
    public void aQuestChestThatStandsOpenIsSearched() {
        executor.execute(step);
        control.chestOpen = true;

        executor.execute(step);

        assertEquals(1, control.searches);
    }

    /** Run 2026-12-24T21-11-07: the helper did not pick the bucket up for minutes. */
    @Test
    public void theStepsItemOnTheGroundIsTakenAndNotClickedAgainAtOnce() {
        executor.execute(step);
        control.onGround = "Bucket";

        executor.execute(step);
        executor.execute(step);
        assertEquals(1, control.takes);

        now += QuestHelperExecutor.TAKE_COOLDOWN_MS;
        executor.execute(step);
        assertEquals(2, control.takes);
    }

    /** Run 2026-12-24T20-52-54: on the way down from Captain Rovin the helper paused on the middle floor. */
    @Test
    public void theStairsMenuIsAnsweredOnlyOnceTheHelperPausedAtIt() {
        QuestHelperExecutor demonSlayer = new QuestHelperExecutor(Quest.DEMON_SLAYER, control, () -> now);
        demonSlayer.execute(step);
        control.menu = java.util.List.of("Climb up", "Climb down");

        demonSlayer.execute(step);
        assertTrue("the helper climbs up to Rovin by itself", control.picked.isEmpty());

        control.scriptStatus = "Quest helper: paused, I don't know which dialogue option to pick here.";
        demonSlayer.execute(step);
        assertEquals(java.util.List.of("Climb down"), control.picked);
    }

    @Test
    public void aWallSeenForOneTickOnlyLeavesTheHelperAlone() {
        executor.execute(step);
        control.walledOffEntry = BACK_ROOM;
        executor.execute(step);
        control.walledOffEntry = null;

        for (int tick = 0; tick < QuestHelperExecutor.WALL_TICKS; tick++) {
            executor.execute(step);
        }

        assertTrue(control.walks.isEmpty());
        assertEquals(0, control.stops);
    }

    @Test
    public void aWallThatCannotBePassedEndsTheStep() {
        control.walkSucceeds = false;
        StepExecutor.Result result = StepExecutor.Result.WORKING;
        for (int tick = 0; tick < 100 && result == StepExecutor.Result.WORKING; tick++) {
            control.walledOffEntry = BACK_ROOM;
            result = executor.execute(step);
        }

        assertEquals(StepExecutor.Result.FAILED, result);
        assertEquals(QuestHelperExecutor.MAX_FAILED_ATTEMPTS, control.walks.size());
    }

    @Test
    public void theTriesAtOneWallDoNotCountForTheNextStepOfTheHelper() {
        control.walkSucceeds = false;
        control.walledOffEntry = BACK_ROOM;
        while (control.walks.size() < QuestHelperExecutor.MAX_FAILED_ATTEMPTS - 1) {
            assertEquals(StepExecutor.Result.WORKING, executor.execute(step));
        }
        control.stepText = "Push the wall.";
        while (control.walks.size() < QuestHelperExecutor.MAX_FAILED_ATTEMPTS) {
            assertEquals(StepExecutor.Result.WORKING, executor.execute(step));
        }
    }

    @Test
    public void isBusyFromTheStartUntilStoppedSoNoLampInterruptsTheHelper() {
        assertFalse(executor.busy());
        executor.execute(step);
        assertTrue(executor.busy());

        executor.stop();

        assertFalse(executor.busy());
    }

    @Test
    public void startsTheQuestOnceThenShowsTheHelpersStep() {
        assertEquals(StepExecutor.Result.WORKING, executor.execute(step));
        assertEquals("Quest Helper: starting Cook's Assistant", executor.status());
        assertEquals(StepExecutor.Result.WORKING, executor.execute(step));
        assertEquals(StepExecutor.Result.WORKING, executor.execute(step));

        assertEquals("Quest Helper: Talk to the Cook in Lumbridge Castle.", executor.status());
        assertEquals("later ticks must not write the on switch again", 1, control.starts);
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
    public void waitsWhileTheQueuedStartStillShowsThePreviousQuest() {
        control.holdStart = true;
        control.selected = "Rune Mysteries";
        executor.execute(step);

        assertEquals(StepExecutor.Result.WORKING, executor.execute(step));
        assertEquals("Quest Helper: starting Cook's Assistant", executor.status());
    }

    @Test
    public void startThatNeverShowsUpFails() {
        control.holdStart = true;
        control.selected = "Rune Mysteries";
        executor.execute(step);

        StepExecutor.Result result = StepExecutor.Result.WORKING;
        for (int tick = 0; tick < QuestHelperExecutor.MAX_START_WAITS; tick++) {
            result = executor.execute(step);
        }

        assertEquals(StepExecutor.Result.FAILED, result);
        assertEquals("Quest Helper did not select Cook's Assistant (has Rune Mysteries)", executor.status());
    }

    @Test
    public void oneReadBetweenSelectAndOnIsNotAFailure() {
        executor.execute(step);
        control.on = false;

        assertEquals(StepExecutor.Result.WORKING, executor.execute(step));
        control.on = true;
        assertEquals(StepExecutor.Result.WORKING, executor.execute(step));
    }

    @Test
    public void helperThatTurnsItselfOffFailsTheStepWithItsReason() {
        executor.execute(step);
        control.on = false;
        control.scriptStatus = "Quest helper stopped: no route to the Cook";

        for (int tick = 1; tick < QuestHelperExecutor.OFF_TICKS; tick++) {
            assertEquals(StepExecutor.Result.WORKING, executor.execute(step));
        }

        assertEquals(StepExecutor.Result.FAILED, executor.execute(step));
        assertEquals("Quest Helper turned off: Quest helper stopped: no route to the Cook", executor.status());
    }

    @Test
    public void anNpcInSightIsTalkedToOnceNotEveryTick() {
        executor.execute(step);
        control.npcInSight = true;

        executor.execute(step);
        executor.execute(step);
        assertEquals(1, control.talks);

        now += QuestHelperExecutor.EARLY_TALK_COOLDOWN_MS;
        executor.execute(step);
        assertEquals("the click did not lead to a talk: again", 2, control.talks);
    }

    /** Run of 2026-12-24: the helper only knew Dr. Harlow's old options and paused at his new menu. */
    @Test
    public void harlowsRewordedMenusAreAnswered() {
        QuestHelperExecutor vampyre = new QuestHelperExecutor(Quest.VAMPYRE_SLAYER, control, () -> now);
        vampyre.execute(step);
        control.selected = "Vampyre Slayer";
        control.scriptStatus = "Quest helper: paused, I don't know which dialogue option to pick here.";

        control.menu = java.util.List.of("I need your help dealing with a vampyre.", "I think you've had enough.");
        assertEquals(StepExecutor.Result.WORKING, vampyre.execute(step));
        control.menu = java.util.List.of("No. I think you've had enough.", "Yes, here you go.");
        vampyre.execute(step);

        assertEquals(java.util.List.of("I need your help dealing with a vampyre.", "Yes, here you go."), control.picked);
    }

    /** Run of 2026-12-24: Doric's helper does not know the game's own question and paused at it. */
    @Test
    public void theQuestionToStartAQuestIsAnsweredForEveryQuest() {
        executor.execute(step);
        control.scriptStatus = "Quest helper: paused, I don't know which dialogue option to pick here.";
        control.menu = java.util.List.of("Yes.", "No.");
        control.question = "Start the Cook's Assistant quest?";

        assertEquals(StepExecutor.Result.WORKING, executor.execute(step));

        assertEquals(java.util.List.of("Yes."), control.picked);
    }

    @Test
    public void onlyAQuestionToStartThisQuestIsAccepted() {
        java.util.List<String> yesNo = java.util.List.of("Yes.", "No.");

        assertEquals(Optional.of("Yes."), QuestAnswers.accept(Quest.DORICS_QUEST, "Start Doric's Quest?", yesNo));
        assertEquals(Optional.of("Yes."), QuestAnswers.accept(Quest.GOBLIN_DIPLOMACY, "Start Goblin Diplomacy?", yesNo));
        assertEquals(Optional.of("Yes."), QuestAnswers.accept(Quest.GOBLIN_DIPLOMACY,
                "Would you like to start the Goblin Diplomacy quest?", yesNo));
        assertEquals(Optional.empty(), QuestAnswers.accept(Quest.GOBLIN_DIPLOMACY, "Start a fire?", yesNo));
        assertEquals(Optional.empty(), QuestAnswers.accept(Quest.GOBLIN_DIPLOMACY, "Pay 1,000 coins?", yesNo));
        assertEquals(Optional.empty(), QuestAnswers.accept(Quest.GOBLIN_DIPLOMACY, "", yesNo));
    }

    /** Sir Prysin's first key menu shows no way out, the one behind the drain does; "go" beats "ask on". */
    @Test
    public void prysinsKeyMenusLeadOut() {
        assertEquals(Optional.of("So what does the drain lead to?"), QuestAnswers.pick(Quest.DEMON_SLAYER,
                java.util.List.of("So what does the drain lead to?", "Where can I find Captain Rovin?",
                        "Where does the wizard live?")));
        assertEquals(Optional.of("Well I'd better go key hunting."), QuestAnswers.pick(Quest.DEMON_SLAYER,
                java.util.List.of("Where can I find Captain Rovin?", "Where does the wizard live?",
                        "Well I'd better go key hunting.")));
    }

    @Test
    public void anUnknownMenuIsLeftToTheHelperAndItsPauseStillEndsTheStep() {
        executor.execute(step);
        control.menu = java.util.List.of("I need your help dealing with a vampyre.");
        control.scriptStatus = "Quest helper: paused, I don't know which dialogue option to pick here.";
        executor.execute(step);
        now += QuestHelperExecutor.PAUSE_LIMIT_MS;

        assertEquals(StepExecutor.Result.FAILED, executor.execute(step));
        assertTrue(control.picked.isEmpty());
    }

    @Test
    public void shortPauseKeepsWorkingAndLongPauseFailsWithTheHelpersReason() {
        executor.execute(step);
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
        executor.execute(step);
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
    public void stopAfterStartingStopsTheHelperEvenWhileTheStartIsQueued() {
        control.holdStart = true;
        executor.execute(step);

        executor.stop();

        assertEquals(1, control.stops);
    }

    @Test
    public void stopBeforeStartingLeavesTheHelperAlone() {
        control.selected = "Cook's Assistant";

        executor.stop();

        assertEquals(0, control.stops);
    }

    @Test
    public void afterAStopTheNextRunStartsTheQuestAgain() {
        executor.execute(step);
        executor.stop();

        executor.execute(step);

        assertEquals(2, control.starts);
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
}
