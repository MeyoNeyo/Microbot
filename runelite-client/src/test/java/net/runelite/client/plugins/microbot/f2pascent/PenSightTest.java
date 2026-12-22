package net.runelite.client.plugins.microbot.f2pascent;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Callable;
import net.runelite.api.Client;
import net.runelite.api.NPC;
import net.runelite.api.Player;
import net.runelite.api.Skill;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.api.npc.Rs2NpcCache;
import net.runelite.client.plugins.microbot.api.npc.Rs2NpcQueryable;
import net.runelite.client.plugins.microbot.api.npc.models.Rs2NpcModel;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

public class PenSightTest {
    private static final WorldPoint HERE = TrainMeleeExecutor.CHICKEN_PEN;

    private final Client client = mock(Client.class);
    private final ClientThread clientThread = mock(ClientThread.class);
    private final Player player = mock(Player.class);
    private final NPC chicken = mock(NPC.class);
    private final Rs2NpcQueryable dead = mock(Rs2NpcQueryable.class, RETURNS_SELF);
    private MockedStatic<Microbot> microbot;

    @Before
    public void setUp() {
        Rs2NpcCache npcs = mock(Rs2NpcCache.class);
        when(npcs.query()).thenReturn(dead);
        when(dead.toList()).thenReturn(List.of());
        when(clientThread.runOnClientThreadOptional(any()))
                .thenAnswer(i -> Optional.ofNullable(i.<Callable<?>>getArgument(0).call()));
        when(client.getLocalPlayer()).thenReturn(player);
        when(client.getRealSkillLevel(Skill.ATTACK)).thenReturn(14);
        when(client.getBoostedSkillLevel(Skill.HITPOINTS)).thenReturn(9);
        when(client.getSkillExperience(Skill.PRAYER)).thenReturn(450);
        when(player.getWorldLocation()).thenReturn(HERE);
        when(chicken.getName()).thenReturn("Chicken");
        microbot = Mockito.mockStatic(Microbot.class);
        microbot.when(Microbot::getClient).thenReturn(client);
        microbot.when(Microbot::getClientThread).thenReturn(clientThread);
        microbot.when(Microbot::getRs2NpcCache).thenReturn(npcs);
    }

    @After
    public void tearDown() {
        microbot.close();
    }

    private PenSight read(WorldPoint lastKill, Rs2NpcModel target) {
        return PenSight.read("Chicken", List.of(Skill.ATTACK), lastKill, target).orElseThrow();
    }

    @Test
    public void everythingComesFromOneVisitToTheClientThread() {
        PenSight sight = read(null, null);

        assertEquals(Map.of(Skill.ATTACK, 14), sight.getLevels());
        assertEquals(9, sight.getHitpoints());
        assertEquals(450, sight.getPrayerXp());
        Mockito.verify(clientThread, Mockito.times(1)).runOnClientThreadOptional(any());
        Mockito.verifyNoMoreInteractions(clientThread);
    }

    @Test
    public void onlyALivingAnimalOfThatKindIsAFight() {
        assertFalse(read(null, null).isFighting());
        when(player.getInteracting()).thenReturn(chicken);
        assertTrue(read(null, null).isFighting());
        when(chicken.isDead()).thenReturn(true);
        assertFalse("a dead one is still faced for a moment", read(null, null).isFighting());
        when(chicken.isDead()).thenReturn(false);
        when(chicken.getName()).thenReturn("Farmer");
        assertFalse(read(null, null).isFighting());
    }

    @Test
    public void aTargetIsLostWhenItDiesOrFightsSomeoneElse() {
        Rs2NpcModel target = mock(Rs2NpcModel.class);
        assertFalse(read(null, target).isTargetLost());
        when(target.getInteracting()).thenReturn(player);
        assertFalse(read(null, target).isTargetLost());
        Player other = mock(Player.class);
        when(target.getInteracting()).thenReturn(other);
        assertTrue(read(null, target).isTargetLost());
        when(target.getInteracting()).thenReturn(null);
        when(target.isDead()).thenReturn(true);
        assertTrue(read(null, target).isTargetLost());
    }

    /** One hit can kill a chicken before it is ever seen fighting. */
    @Test
    public void aTargetThatDiedInOurFightIsKilledAndNotOneSomeoneElseFought() {
        Rs2NpcModel target = mock(Rs2NpcModel.class);
        when(target.getNpc()).thenReturn(chicken);
        when(player.getInteracting()).thenReturn(chicken);
        assertFalse("still alive", read(null, target).isTargetKilled());
        when(target.isDead()).thenReturn(true);
        assertTrue(read(null, target).isTargetKilled());
        when(player.getInteracting()).thenReturn(null);
        assertFalse(read(null, target).isTargetKilled());
        when(target.getInteracting()).thenReturn(player);
        assertTrue(read(null, target).isTargetKilled());
    }

    @Test
    public void aDyingAnimalIsSeenBesideThePlayerAndAtTheLastKill() {
        Rs2NpcModel corpse = mock(Rs2NpcModel.class);
        WorldPoint at = HERE.dx(PenSight.DEATH_DISTANCE);
        when(corpse.getWorldLocation()).thenReturn(at);
        when(dead.toList()).thenReturn(List.of(corpse));

        PenSight beside = read(null, null);
        assertEquals(at, beside.getDying());
        assertFalse(beside.isFalling());

        when(player.getWorldLocation()).thenReturn(HERE.dx(-3));
        PenSight walkedOff = read(at, null);
        assertNull(walkedOff.getDying());
        assertTrue(walkedOff.isFalling());
    }

    @Test
    public void withoutAPlayerThereIsNothingToSee() {
        when(client.getLocalPlayer()).thenReturn(null);
        assertTrue(PenSight.read("Chicken", List.of(), null, null).isEmpty());
    }
}
