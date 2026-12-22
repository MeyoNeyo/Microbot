package net.runelite.client.plugins.microbot.f2pascent;

/**
 * Gets the account ready for a route step before the step acts (inventory room, items from the
 * bank), one game action per call, between the step's own actions.
 */
public interface Prep {
    /** Whether the step needs this done (or a bank opened for it closed) before it acts. */
    boolean due(Step step, AccountState account);

    /** One game action towards that; returns what it did. */
    String make(Step step, AccountState account);
}
