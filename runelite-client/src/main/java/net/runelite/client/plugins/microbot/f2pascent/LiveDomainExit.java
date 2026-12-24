package net.runelite.client.plugins.microbot.f2pascent;

import lombok.extern.slf4j.Slf4j;
import net.runelite.api.gameval.ObjectID1;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.util.death.Rs2Death;
import net.runelite.client.plugins.microbot.util.dialogues.Rs2Dialogue;
import net.runelite.client.plugins.microbot.util.player.Rs2Player;

/**
 * After the first death Microbot's DeathEvent answers Death's questions and takes the portal, but only
 * while a dialogue is open. One that was broken off left the player there for good (run of 2026-12-24:
 * a shield put on as the talk began), so this starts the talk again. Later visits need no talk: the
 * portal is open.
 */
@Slf4j
final class LiveDomainExit implements DomainExit {
    /** Zero before the first death, 1 while Death still has things to explain (as DeathEvent reads it). */
    static final int DEATH_TALK_VARP = 4517;
    static final int TALK_TO_DO = 1;
    static final int IDLE_TICKS = Ticks.in(5000);

    private int idleTicks;
    private int clicks;

    @Override
    public boolean inside() {
        boolean inside = Rs2Death.isInDeathsOffice();
        if (!inside) {
            idleTicks = 0;
            clicks = 0;
        }
        return inside;
    }

    @Override
    public String leave() {
        boolean talkToDo = Microbot.getVarbitPlayerValue(DEATH_TALK_VARP) == TALK_TO_DO;
        if (Rs2Player.isMoving() || talkToDo && Rs2Dialogue.isInDialogue()) {
            idleTicks = 0;
            return "Talking to Death";
        }
        if (++idleTicks < IDLE_TICKS) {
            return "Waiting in Death's Domain";
        }
        idleTicks = 0;
        // Every other time the portal, in case the talk is over and only the way out is left.
        boolean talk = talkToDo && clicks++ % 2 == 0;
        boolean clicked = talk
                ? Microbot.getRs2NpcCache().query().withName("Death").interact("Talk-to")
                : Microbot.getRs2TileObjectCache().query().fromWorldView()
                        .withId(ObjectID1.DEATH_OFFICE_EXITPORTAL).interact("Use");
        log.info(F2paLog.format("domain", "click", talk ? "Death" : "portal", "clicked", clicked));
        return talk ? "Talking to Death again" : "Leaving Death's Domain";
    }
}
