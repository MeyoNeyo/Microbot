package net.runelite.client.plugins.microbot.f2pascent;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.never;

import net.runelite.api.coords.WorldPoint;
import net.runelite.client.plugins.microbot.util.player.Rs2Player;
import net.runelite.client.plugins.microbot.util.walker.Rs2Walker;
import net.runelite.client.plugins.microbot.util.walker.WalkerState;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

public class ApproachTest {
    private static final WorldPoint VARROCK_GATE_NORTH = new WorldPoint(3211, 3392, 0);
    private static final WorldPoint LUMBRIDGE_ROAD = new WorldPoint(3236, 3300, 0);

    private final Approach approach = new Approach();
    private WorldPoint here = F2pRoute.VARROCK_SW_MINE;
    private int energy = 100;
    private boolean running;
    private MockedStatic<Rs2Player> player;
    private MockedStatic<Rs2Walker> walker;

    @Before
    public void setUp() {
        player = Mockito.mockStatic(Rs2Player.class);
        player.when(Rs2Player::getWorldLocation).thenAnswer(i -> here);
        player.when(Rs2Player::getRunEnergy).thenAnswer(i -> energy);
        player.when(Rs2Player::isRunEnabled).thenAnswer(i -> running);
        player.when(() -> Rs2Player.toggleRunEnergy(true)).thenAnswer(i -> running = true);
        walker = Mockito.mockStatic(Rs2Walker.class);
        walker.when(() -> Rs2Walker.walkStep(any(WorldPoint.class), anyInt())).thenReturn(WalkerState.MOVING);
    }

    @After
    public void tearDown() {
        walker.close();
        player.close();
    }

    @Test
    public void theClayToRedberriesWalkPassesTheWizardsButTheDetourLegsDoNot() {
        assertTrue(Approach.passesWizards(F2pRoute.VARROCK_SW_MINE, F2pRoute.VARROCK_REDBERRY_BUSHES));
        assertFalse(Approach.passesWizards(F2pRoute.VARROCK_SW_MINE, Approach.SOUTH_OF_WIZARDS));
        assertFalse(Approach.passesWizards(Approach.SOUTH_OF_WIZARDS, F2pRoute.VARROCK_REDBERRY_BUSHES));
        assertFalse(Approach.passesWizards(Approach.SOUTH_OF_WIZARDS, F2pRoute.VARROCK_SE_MINE));
        assertFalse("Varrock to the clay mine stays west of them",
                Approach.passesWizards(F2pRoute.THESSALIA, F2pRoute.VARROCK_SW_MINE));
    }

    /** Run of 2026-12-22: the walk from the clay to the redberries went through the dark wizards. */
    @Test
    public void aWalkSouthOfVarrockGoesByTheDetourFirst() {
        assertEquals(WalkerState.MOVING, approach.step(F2pRoute.VARROCK_REDBERRY_BUSHES, 3));

        walker.verify(() -> Rs2Walker.walkStep(Approach.SOUTH_OF_WIZARDS, 4));
        walker.verify(() -> Rs2Walker.walkStep(F2pRoute.VARROCK_REDBERRY_BUSHES, 3), never());

        here = Approach.SOUTH_OF_WIZARDS;
        approach.step(F2pRoute.VARROCK_REDBERRY_BUSHES, 3);

        walker.verify(() -> Rs2Walker.walkStep(F2pRoute.VARROCK_REDBERRY_BUSHES, 3));
    }

    @Test
    public void throughTheSouthGateItWaitsOutOfReachForRunEnergy() {
        here = new WorldPoint(3227, 3385, 0);
        energy = 30;

        assertEquals(WalkerState.MOVING, approach.step(LUMBRIDGE_ROAD, 3));
        walker.verify(() -> Rs2Walker.walkStep(any(WorldPoint.class), anyInt()), never());

        energy = 50;
        approach.step(LUMBRIDGE_ROAD, 3);

        assertTrue("run is on before passing them", running);
        walker.verify(() -> Rs2Walker.walkStep(LUMBRIDGE_ROAD, 3));
    }

    @Test
    public void farFromTheWizardsTheWalkGoesOnWithoutWaiting() {
        here = VARROCK_GATE_NORTH.dy(40);
        energy = 0;

        approach.step(LUMBRIDGE_ROAD, 3);

        walker.verify(() -> Rs2Walker.walkStep(LUMBRIDGE_ROAD, 3));
    }

    @Test
    public void walkStepIsAskedOncePerGameTickAfterTheFirstTwo() {
        here = VARROCK_GATE_NORTH.dy(40);
        for (int tick = 0; tick < 2 + 2 * Approach.WALK_TICKS; tick++) {
            assertEquals(WalkerState.MOVING, approach.step(LUMBRIDGE_ROAD, 3));
        }
        walker.verify(() -> Rs2Walker.walkStep(LUMBRIDGE_ROAD, 3), Mockito.times(4));

        here = LUMBRIDGE_ROAD.dy(2);
        walker.when(() -> Rs2Walker.walkStep(LUMBRIDGE_ROAD, 3)).thenReturn(WalkerState.ARRIVED);
        assertEquals("an arrival is seen at once", WalkerState.ARRIVED, approach.step(LUMBRIDGE_ROAD, 3));
    }

    /** Off Misthalin's island the walk waited 17 seconds before the full walker took the boat. */
    @Test
    public void aWalkFromAnIslandIsHandedToTheFullWalkerAtOnce() {
        here = new WorldPoint(1636, 4816, 0);
        walker.when(() -> Rs2Walker.walkTo(LUMBRIDGE_ROAD, 3)).thenReturn(true);

        WalkerState walk = WalkerState.MOVING;
        for (int tick = 0; tick < 3 && walk == WalkerState.MOVING; tick++) {
            walk = approach.step(LUMBRIDGE_ROAD, 3);
        }

        assertEquals(WalkerState.ARRIVED, walk);
    }
}
