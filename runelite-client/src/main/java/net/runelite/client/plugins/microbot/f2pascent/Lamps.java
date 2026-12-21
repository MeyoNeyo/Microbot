package net.runelite.client.plugins.microbot.f2pascent;

/** XP lamps carried in the inventory, used between the route's actions; an interface so tests can fake it. */
interface Lamps {
    /** Whether a lamp waits to be used and now is a quiet moment for it. */
    boolean due();

    /** Uses one lamp; what happened, for the status line. */
    String use();
}
