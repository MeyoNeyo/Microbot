package net.runelite.client.plugins.microbot.f2pascent;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import net.runelite.api.gameval.VarbitID;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.util.dialogues.Rs2Dialogue;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

public class CutsceneWatcherTest {
    private final CutsceneWatcher watcher = new CutsceneWatcher();
    private int cutscene = 1;
    private boolean continues;
    private MockedStatic<Microbot> microbot;
    private MockedStatic<Rs2Dialogue> dialogue;

    @Before
    public void setUp() {
        microbot = Mockito.mockStatic(Microbot.class);
        microbot.when(() -> Microbot.getVarbitValue(VarbitID.CUTSCENE_STATUS)).thenAnswer(i -> cutscene);
        dialogue = Mockito.mockStatic(Rs2Dialogue.class);
        dialogue.when(Rs2Dialogue::hasContinue).thenAnswer(i -> continues);
    }

    @After
    public void tearDown() {
        dialogue.close();
        microbot.close();
    }

    @Test
    public void holdsEveryStepAndClicksOnUntilTheCutsceneIsOver() {
        assertTrue(watcher.due(null, null));
        watcher.make(null, null);
        dialogue.verify(Rs2Dialogue::clickContinue, Mockito.never());

        continues = true;
        watcher.make(null, null);
        dialogue.verify(Rs2Dialogue::clickContinue);

        cutscene = 0;
        assertFalse(watcher.due(null, null));
    }

    @Test
    public void aVarbitThatStaysSetDoesNotHoldTheRouteForEver() {
        for (int tick = 0; tick < CutsceneWatcher.MAX_SILENT_TICKS; tick++) {
            assertTrue(watcher.due(null, null));
            watcher.make(null, null);
        }
        assertFalse(watcher.due(null, null));
    }
}
