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
}
