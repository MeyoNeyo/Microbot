package net.runelite.client.plugins.microbot.f2pascent;

import static org.junit.Assert.assertEquals;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.api.npc.Rs2NpcCache;
import net.runelite.client.plugins.microbot.api.npc.Rs2NpcQueryable;
import net.runelite.client.plugins.microbot.api.tileobject.Rs2TileObjectCache;
import net.runelite.client.plugins.microbot.api.tileobject.Rs2TileObjectQueryable;
import net.runelite.client.plugins.microbot.util.dialogues.Rs2Dialogue;
import net.runelite.client.plugins.microbot.util.player.Rs2Player;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

/** Run of 2026-12-24: the talk with Death was broken off, and nothing started it again. */
public class LiveDomainExitTest {
    private final Rs2NpcQueryable npcs = mock(Rs2NpcQueryable.class, RETURNS_SELF);
    private final Rs2TileObjectQueryable objects = mock(Rs2TileObjectQueryable.class, RETURNS_SELF);
    private final LiveDomainExit exit = new LiveDomainExit();
    private int talkVarp = LiveDomainExit.TALK_TO_DO;
    private boolean talking;
    private MockedStatic<Microbot> microbot;
    private MockedStatic<Rs2Dialogue> dialogue;
    private MockedStatic<Rs2Player> player;

    @Before
    public void setUp() {
        Rs2NpcCache npcCache = mock(Rs2NpcCache.class);
        when(npcCache.query()).thenReturn(npcs);
        when(npcs.interact("Talk-to")).thenReturn(true);
        Rs2TileObjectCache objectCache = mock(Rs2TileObjectCache.class);
        when(objectCache.query()).thenReturn(objects);
        when(objects.interact("Use")).thenReturn(true);
        microbot = Mockito.mockStatic(Microbot.class);
        microbot.when(Microbot::getRs2NpcCache).thenReturn(npcCache);
        microbot.when(Microbot::getRs2TileObjectCache).thenReturn(objectCache);
        microbot.when(() -> Microbot.getVarbitPlayerValue(LiveDomainExit.DEATH_TALK_VARP)).thenAnswer(i -> talkVarp);
        dialogue = Mockito.mockStatic(Rs2Dialogue.class);
        dialogue.when(Rs2Dialogue::isInDialogue).thenAnswer(i -> talking);
        player = Mockito.mockStatic(Rs2Player.class);
    }

    @After
    public void tearDown() {
        player.close();
        dialogue.close();
        microbot.close();
    }

    private String wait(int ticks) {
        String status = "";
        for (int tick = 0; tick < ticks; tick++) {
            status = exit.leave();
        }
        return status;
    }

    @Test
    public void aTalkUnderWayIsLeftToMicrobot() {
        talking = true;

        assertEquals("Talking to Death", wait(3 * LiveDomainExit.IDLE_TICKS));

        verify(npcs, never()).interact("Talk-to");
        verify(objects, never()).interact("Use");
    }

    @Test
    public void aBrokenOffTalkIsStartedAgainAndThePortalTriedNext() {
        assertEquals("Talking to Death again", wait(LiveDomainExit.IDLE_TICKS));
        verify(npcs).interact("Talk-to");

        assertEquals("Leaving Death's Domain", wait(LiveDomainExit.IDLE_TICKS));
        verify(objects).interact("Use");
    }

    @Test
    public void aLaterVisitLeavesByThePortalEvenWhileDeathTalks() {
        talkVarp = 2;
        talking = true;

        assertEquals("Leaving Death's Domain", wait(LiveDomainExit.IDLE_TICKS));

        verify(npcs, never()).interact("Talk-to");
    }
}
