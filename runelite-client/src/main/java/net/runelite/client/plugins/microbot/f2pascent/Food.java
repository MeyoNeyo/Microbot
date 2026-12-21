package net.runelite.client.plugins.microbot.f2pascent;

/** Food in the inventory, eaten whenever health runs low, even in the middle of a quest's fight; an interface so tests can fake it. */
interface Food {
    /** Whether health is low and there is something the route lets the player eat. */
    boolean due();

    /** Eats one piece; what happened, for the status line. */
    String eat();
}
