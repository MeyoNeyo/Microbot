package net.runelite.client.plugins.microbot.f2pascent;

import java.util.List;
import java.util.Optional;
import java.util.function.LongSupplier;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Quest;
import net.runelite.api.coords.WorldPoint;

/**
 * Runs one quest, or one part of it, through the built-in Quest Helper. The step's done check (a
 * finished quest or a reached quest stage) decides when the part is over; the runner then calls
 * {@link #stop()}, which deselects the helper so it does not carry on into the next part.
 *
 * <p>Menu options the helper does not know but {@link QuestAnswers} does are picked here,
 * and the game's own "Start the ... quest?" is answered with yes, which not every helper does.
 *
 * <p>The helper pauses itself when it meets something it cannot automate (a manual step, an
 * unknown dialogue option, an NPC that is not there, no route). A pause that lasts longer than
 * {@value #PAUSE_LIMIT_MS} ms ends the step as FAILED with the helper's own reason, so an
 * unattended run stops visibly instead of standing still.
 */
@Slf4j
public class QuestHelperExecutor implements StepExecutor {
    static final int MAX_FAILED_ATTEMPTS = 3;
    /** Ticks an object must stay walled off before F2P Ascent walks round for the helper. */
    static final int WALL_TICKS = Ticks.in(1800);
    static final long PAUSE_LIMIT_MS = 120_000;
    /** Ticks to wait for the queued start to show; the client thread takes about a frame. */
    static final int MAX_START_WAITS = Ticks.in(6000);
    /** Ticks the helper must stay off before that counts as stopped. */
    static final int OFF_TICKS = Ticks.in(1200);
    /** Time for the walk to an NPC talked to early, before it is tried again. */
    static final long EARLY_TALK_COOLDOWN_MS = 5000;
    /** Time for the walk to a clicked ground item and for picking it up, before it is clicked again. */
    static final long TAKE_COOLDOWN_MS = 4000;
    private static final int STEP_TEXT_LENGTH = 60;
    /** Starts of the statuses QuestScript writes while it waits for the player; pinned by a test. */
    static final List<String> PAUSE_PREFIXES = List.of(
            "Quest helper: paused",
            "Quest helper: waiting for the NPC",
            "Quest helper: can't find a route");

    private final Quest quest;
    private final QuestHelperControl control;
    private final LongSupplier clock;
    private int failedAttempts;
    private boolean missed;
    private long nextEarlyTalk;
    private long nextTake;
    private long pausedSince = -1;
    /** Ticks the selection has not shown the quest since it was started. */
    private int startWaits;
    private int offTicks;
    private int walledTicks;
    private int failedWalks;
    /** The helper's step the failed walks belong to. */
    private String walledStep = "";
    /** The unknown menu logged last, so each is logged once. */
    private List<String> loggedMenu = List.of();
    /** Written by the runner thread, read by shutdown on another thread. */
    private volatile boolean started;
    private String status = "Not started";

    public QuestHelperExecutor(Quest quest) {
        this(quest, new LiveQuestHelperControl(), System::currentTimeMillis);
    }

    QuestHelperExecutor(Quest quest, QuestHelperControl control, LongSupplier clock) {
        this.quest = quest;
        this.control = control;
        this.clock = clock;
    }

    @Override
    public Result execute(Step step) {
        missed = false;
        if (!started) {
            if (!control.start(quest.getName())) {
                missed = true;
                failedAttempts++;
                status = "Quest Helper is not active or has no helper for " + quest.getName()
                        + " (" + failedAttempts + "/" + MAX_FAILED_ATTEMPTS + ")";
                return failedAttempts < MAX_FAILED_ATTEMPTS ? Result.WORKING : Result.FAILED;
            }
            failedAttempts = 0;
            started = true;
            status = "Quest Helper: starting " + quest.getName();
            return Result.WORKING;
        }
        Optional<String> selected = control.selectedQuest();
        if (selected.isEmpty() || !selected.get().equals(quest.getName())) {
            // The start is queued on the client thread; the previous quest may still show here.
            if (++startWaits >= MAX_START_WAITS) {
                status = "Quest Helper did not select " + quest.getName() + selected.map(q -> " (has " + q + ")").orElse("");
                return Result.FAILED;
            }
            status = "Quest Helper: starting " + quest.getName();
            return Result.WORKING;
        }
        startWaits = 0;
        String scriptStatus = control.scriptStatus();
        if (!control.isOn()) {
            // Selection and "on" are written in one client-thread task, so one read may fall
            // between them; off for {@link #OFF_TICKS} means the helper stopped itself
            // (stopQuesterWithReason) or the user turned it off.
            if (++offTicks >= OFF_TICKS) {
                status = "Quest Helper turned off: " + scriptStatus;
                return Result.FAILED;
            }
            return Result.WORKING;
        }
        offTicks = 0;
        control.correctActiveStep();
        Optional<WorldPoint> entry = control.walledOffEntry();
        if (entry.isEmpty()) {
            walledTicks = 0;
        } else if (++walledTicks >= WALL_TICKS) {
            return walkRoundTheWall(entry.get());
        }
        List<String> menu = control.menuOptions();
        String question = menu.isEmpty() ? "" : control.menuQuestion();
        Optional<String> answer = QuestAnswers.accept(quest, question, menu)
                .or(() -> QuestAnswers.pick(quest, menu))
                .or(() -> isPause(scriptStatus) ? QuestAnswers.pickPaused(quest, menu) : Optional.empty());
        if (answer.isPresent() && control.pickOption(answer.get())) {
            pausedSince = -1;
            log.info(F2paLog.format("dialogue", "quest", quest.getName(), "asked", question, "picked", answer.get()));
            status = "Quest Helper: answered \"" + answer.get() + "\"";
            return Result.WORKING;
        }
        if (isPause(scriptStatus)) {
            if (!menu.isEmpty() && !menu.equals(loggedMenu)) {
                loggedMenu = menu;
                log.warn(F2paLog.format("dialogue", "quest", quest.getName(), "asked", question,
                        "shown", String.join(" | ", menu)));
            }
            long now = clock.getAsLong();
            if (pausedSince < 0) {
                pausedSince = now;
            }
            if (now - pausedSince >= PAUSE_LIMIT_MS) {
                status = "Quest Helper stuck for " + (now - pausedSince) / 1000 + " s: " + scriptStatus;
                return Result.FAILED;
            }
            status = "Quest Helper paused: " + scriptStatus;
            return Result.WORKING;
        }
        pausedSince = -1;
        Optional<String> fight = control.fightInInstance();
        if (fight.isPresent()) {
            log.info(F2paLog.format("fight", "quest", quest.getName(), "instance", fight.get()));
        }
        // The helper walks up to an NPC before it looks again; talk as soon as it is in sight.
        if (clock.getAsLong() >= nextEarlyTalk && control.talkToStepNpc()) {
            nextEarlyTalk = clock.getAsLong() + EARLY_TALK_COOLDOWN_MS;
        }
        if (clock.getAsLong() >= nextTake) {
            Optional<String> taken = control.searchOpenChest().or(control::takeStepItem);
            if (taken.isPresent()) {
                nextTake = clock.getAsLong() + TAKE_COOLDOWN_MS;
                log.info(F2paLog.format("take", "quest", quest.getName(), "item", taken.get()));
            }
        }
        status = "Quest Helper: " + shorten(control.activeStepText());
        return Result.WORKING;
    }

    /**
     * The helper's walk can end beside its object but on the far side of a wall (its arrival test
     * does not see walls), and then it clicks "I can't reach that" for ever. Turn it off, walk to
     * the object's side through the door with the full walker, and start it again next tick.
     */
    private Result walkRoundTheWall(WorldPoint entry) {
        walledTicks = 0;
        String walledText = control.activeStepText();
        control.stop();
        started = false;
        if (!walledText.equals(walledStep)) {
            walledStep = walledText;
            failedWalks = 0;
        }
        boolean through = control.walkTo(entry);
        log.info(F2paLog.format("rescue", "quest", quest.getName(), "entry", entry, "through", through));
        if (!through) {
            failedWalks++;
            status = "Could not get past the wall to the quest object (" + failedWalks + "/" + MAX_FAILED_ATTEMPTS + ")";
            return failedWalks < MAX_FAILED_ATTEMPTS ? Result.WORKING : Result.FAILED;
        }
        failedWalks = 0;
        status = "Walked past the wall to the quest object; restarting Quest Helper";
        return Result.WORKING;
    }

    @Override
    public String status() {
        return status;
    }

    @Override
    public boolean missed() {
        return missed;
    }

    @Override
    public void stop() {
        // While it runs, F2P Ascent owns the helper; its start may still be queued, so stop even
        // when the selection does not show this quest yet.
        if (started) {
            control.stop();
        }
        started = false;
        startWaits = 0;
        offTicks = 0;
        pausedSince = -1;
        walledTicks = 0;
    }

    /** The helper runs on its own threads between ticks once started. */
    @Override
    public boolean busy() {
        return started;
    }

    /** QuestScript writes {@code Microbot.status} itself while it runs. */
    @Override
    public boolean ownsScriptStatus() {
        return false;
    }

    static boolean isPause(String scriptStatus) {
        return PAUSE_PREFIXES.stream().anyMatch(scriptStatus::startsWith);
    }

    private static String shorten(String text) {
        return text.length() <= STEP_TEXT_LENGTH ? text : text.substring(0, STEP_TEXT_LENGTH - 2) + "..";
    }
}
