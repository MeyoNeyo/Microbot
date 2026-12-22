package net.runelite.client.plugins.microbot.f2pascent;

/**
 * The runner's pace. Limits that count runner ticks are written as a duration through {@link #in},
 * so a change of pace does not make them give up sooner.
 */
final class Ticks {
    /** Short, because every action ends its tick: this is the pause between two actions. */
    static final long TICK_MS = 150;
    /** The pause while an executor only watches its action ({@link StepExecutor#quick()}). */
    static final long QUICK_MS = 50;
    /**
     * What a tick really takes, the pause plus the checks around every action: 60 ticks took 17
     * seconds on the real client (run 2026-12-22).
     */
    private static final long TICK_COST_MS = 280;

    private Ticks() {
    }

    /** How many ticks last about this long. */
    static int in(long millis) {
        return (int) ((millis + TICK_COST_MS - 1) / TICK_COST_MS);
    }
}
