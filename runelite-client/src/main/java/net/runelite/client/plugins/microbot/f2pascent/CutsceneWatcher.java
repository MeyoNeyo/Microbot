package net.runelite.client.plugins.microbot.f2pascent;

import net.runelite.api.gameval.VarbitID;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.util.dialogues.Rs2Dialogue;

/**
 * During a cutscene only clicks its dialogue on, whatever step is up. A quest can take an item before it
 * counts as moved on: the route then went to pick a second cabbage, which turned the Quest Helper off, and
 * nobody clicked the cutscene in the Black Knights' Fortress on any more (run of 2026-12-24).
 * A running Quest Helper does this itself.
 */
final class CutsceneWatcher implements Prep {
    /** Longer than any cutscene stays silent; after it the varbit is not believed any more. */
    static final int MAX_SILENT_TICKS = Ticks.in(120_000);

    private int silentTicks;

    @Override
    public boolean due(Step step, AccountState account) {
        if (Microbot.getVarbitValue(VarbitID.CUTSCENE_STATUS) == 0) {
            silentTicks = 0;
            return false;
        }
        return silentTicks < MAX_SILENT_TICKS;
    }

    @Override
    public String make(Step step, AccountState account) {
        silentTicks++;
        if (Rs2Dialogue.hasContinue()) {
            silentTicks = 0;
            Rs2Dialogue.clickContinue();
        }
        return "Watching a cutscene";
    }

    @Override
    public boolean beforeRequirements() {
        return true;
    }
}
