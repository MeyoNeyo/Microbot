package net.runelite.client.plugins.microbot.f2pascent;

/**
 * The runner's pace. Limits that count runner ticks are written as a duration through {@link #in},
 * so a change of pace does not make them give up sooner.
 */
final class Ticks {
    /** Short, because every action ends its tick: this is the pause between two actions. */
    static final long TICK_MS = 150;

    private Ticks() {
    }

    /** How many ticks last at least this long; a tick that acts takes longer than {@link #TICK_MS}. */
    static int in(long millis) {
        return (int) ((millis + TICK_MS - 1) / TICK_MS);
    }
}
