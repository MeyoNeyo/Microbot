package net.runelite.client.plugins.microbot.f2pascent;

/**
 * Carries out one route step. Each call takes at most one game step and returns; the runner calls
 * again on its next tick, after the step has been re-derived from observed state.
 */
public interface StepExecutor {
    enum Result {
        /** Still busy; call again next tick. */
        WORKING,
        /** The step's goal was observed in game. */
        DONE,
        /** Gave up; {@link #status()} says why. */
        FAILED
    }

    Result execute(Step step);

    /** What the last call did, or why it failed. */
    String status();

    /**
     * Ends whatever the executor left running in game (a delegated helper, an open interface).
     * Called when its step stops being current, when it failed, and when the runner shuts down.
     */
    default void stop() {
    }

    /**
     * Whether something it started is still under way between ticks (a running Quest Helper), so
     * the runner must not slip in another action such as using a lamp.
     */
    default boolean busy() {
        return false;
    }

    /**
     * Whether the last call's action did not land and the next call tries again. The runner then
     * waits a moment first, so a few quick misses do not use up every attempt at once.
     */
    default boolean missed() {
        return false;
    }

    /**
     * Whether the next call should come almost at once, because this executor only looks how its
     * action goes and then does the next. Otherwise the runner keeps its normal pause between calls.
     */
    default boolean quick() {
        return false;
    }

    /**
     * Whether the runner writes this executor's status to {@code Microbot.status}. An executor that
     * delegates to a script which writes that status itself returns false, so the two do not fight.
     */
    default boolean ownsScriptStatus() {
        return true;
    }
}
