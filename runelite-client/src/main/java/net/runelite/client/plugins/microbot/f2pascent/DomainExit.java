package net.runelite.client.plugins.microbot.f2pascent;

/** The way out of Death's Domain, where an account's first death ends and where Death keeps what a grave lost. */
interface DomainExit {
    boolean inside();

    /** One look at it, at most one click; what happens, for the status line. */
    String leave();
}
