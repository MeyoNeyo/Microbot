package net.runelite.client.plugins.microbot.f2pascent;

import static org.junit.Assert.assertFalse;

import net.runelite.client.plugins.microbot.Script;
import org.junit.Test;

public class F2pAscentReadOnlyTest {
    /**
     * Scheduling on a Script's executor posts ScriptStarted, which lifts the auto-login suppression,
     * and Script.run() toggles run and drinks stamina. The read-only reader must stay outside Script.
     */
    @Test
    public void readerIsNotAScriptSoStartingItCannotAnnounceAScriptStart() {
        assertFalse(Script.class.isAssignableFrom(F2pAscentScript.class));
    }
}
