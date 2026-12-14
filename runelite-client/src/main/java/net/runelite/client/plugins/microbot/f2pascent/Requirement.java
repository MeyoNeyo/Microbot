package net.runelite.client.plugins.microbot.f2pascent;

/** A condition on the account, such as a finished quest, a level or an owned item. */
public interface Requirement {
    Outcome check(AccountState state);
}
