package net.runelite.client.plugins.microbot.f2pascent;

import java.util.List;
import java.util.function.LongSupplier;
import net.runelite.api.Quest;

/**
 * Runs one quest, or one part of it, through the built-in Quest Helper. The step's done check (a
 * finished quest or a reached quest stage) decides when the part is over; the runner then calls
 * {@link #stop()}, which deselects the helper so it does not carry on into the next part.
 *
 * <p>The helper pauses itself when it meets something it cannot automate (a manual step, an
 * unknown dialogue option, an NPC that is not there, no route). A pause that lasts longer than
 * {@value #PAUSE_LIMIT_MS} ms ends the step as FAILED with the helper's own reason, so an
 * unattended run stops visibly instead of standing still.
 */
public class QuestHelperExecutor implements StepExecutor {
    static final int MAX_FAILED_ATTEMPTS = 3;
    static final long PAUSE_LIMIT_MS = 120_000;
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
    private long pausedSince = -1;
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
        if (!control.run(quest.getName())) {
            failedAttempts++;
            status = "Quest Helper is not active or has no helper for " + quest.getName()
                    + " (" + failedAttempts + "/" + MAX_FAILED_ATTEMPTS + ")";
            return failedAttempts < MAX_FAILED_ATTEMPTS ? Result.WORKING : Result.FAILED;
        }
        failedAttempts = 0;
        String scriptStatus = control.scriptStatus();
        if (started && !control.isOn()) {
            // The helper stopped itself (stopQuesterWithReason) or the user turned it off.
            status = "Quest Helper turned off: " + scriptStatus;
            return Result.FAILED;
        }
        started = true;
        if (isPause(scriptStatus)) {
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
        status = "Quest Helper: " + shorten(control.activeStepText());
        return Result.WORKING;
    }

    @Override
    public String status() {
        return status;
    }

    @Override
    public void stop() {
        // Nothing selected yet means the start is still queued on the client thread: stop anyway.
        // Another quest selected means someone else is using the helper: leave it alone.
        if (started && control.selectedQuest().map(quest.getName()::equals).orElse(true)) {
            control.stop();
        }
        started = false;
        pausedSince = -1;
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
