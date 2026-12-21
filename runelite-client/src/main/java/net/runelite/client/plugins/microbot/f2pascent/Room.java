package net.runelite.client.plugins.microbot.f2pascent;

/** Makes inventory room for a route step before it runs, between the step's own actions. */
public interface Room {
    /** Whether the step needs room made (or a bank opened for it closed) before it acts. */
    boolean due(Step step);

    /** One game action towards that; returns what it did. */
    String make(Step step);
}
