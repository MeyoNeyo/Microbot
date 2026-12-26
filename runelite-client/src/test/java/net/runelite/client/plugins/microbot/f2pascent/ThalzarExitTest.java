package net.runelite.client.plugins.microbot.f2pascent;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.function.BooleanSupplier;
import net.runelite.api.Quest;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.plugins.microbot.util.Global;
import net.runelite.client.plugins.microbot.util.player.Rs2Player;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

public class ThalzarExitTest {
    private static final WorldPoint AT_THE_CHEST = new WorldPoint(3056, 9841, 0);
    private static final WorldPoint OUTSIDE = new WorldPoint(3049, 9840, 0);

    private final Step quest = step(F2pRoute.questId(Quest.DRAGON_SLAYER_I));
    private final AccountState account = AccountState.builder().build();
    private WorldPoint here = AT_THE_CHEST;
    private boolean doorTakesThePlayerThrough = true;
    private boolean doorOpen;
    private boolean clicksLand = true;
    private boolean mapPiece = true;
    private final ThalzarExit exit = new ThalzarExit(() -> {
        doorOpen = clicksLand;
        if (clicksLand && doorTakesThePlayerThrough) {
            here = OUTSIDE;
        }
        return clicksLand;
    }, to -> {
        if (doorOpen) {
            here = to;
        }
        return true;
    }, () -> mapPiece);
    private MockedStatic<Rs2Player> player;
    private MockedStatic<Global> global;

    @Before
    public void setUp() {
        global = Mockito.mockStatic(Global.class);
        global.when(() -> Global.sleepUntil(Mockito.any(BooleanSupplier.class), Mockito.anyInt()))
                .thenAnswer(i -> i.<BooleanSupplier>getArgument(0).getAsBoolean());
        player = Mockito.mockStatic(Rs2Player.class);
        player.when(Rs2Player::getWorldLocation).thenAnswer(i -> here);
    }

    @After
    public void tearDown() {
        global.close();
        player.close();
    }

    private static Step step(String id) {
        return F2pRoute.build().stream().filter(s -> s.getId().equals(id)).findFirst().orElseThrow();
    }

    /** Run of 2026-12-26: stood at the chest with the map piece while the walker looked for a way out. */
    @Test
    public void withTheMapPieceItLeavesThroughTheMagicDoor() {
        assertTrue(exit.due(quest, account));
        assertTrue("the running Quest Helper is stopped for it", exit.interruptsStep());
        exit.make(quest, account);
        assertEquals(OUTSIDE, here);
        assertFalse(exit.missed());
        assertFalse(exit.due(quest, account));
    }

    @Test
    public void itWalksThroughADoorThatOnlyOpens() {
        doorTakesThePlayerThrough = false;
        exit.make(quest, account);
        assertEquals(OUTSIDE, here);
        assertFalse(exit.missed());
    }

    @Test
    public void withoutTheMapPieceTheQuestStaysAtTheChest() {
        mapPiece = false;
        assertFalse(exit.due(quest, account));
        assertTrue("any other step has nothing to do here", exit.due(step(F2pRoute.GATHER_CABBAGE), account));
    }

    @Test
    public void itGivesUpWhenTheClicksDoNotLand() {
        clicksLand = false;
        for (int attempt = 0; attempt < ThalzarExit.MAX_FAILED_ATTEMPTS; attempt++) {
            assertTrue(exit.due(quest, account));
            exit.make(quest, account);
            assertTrue(exit.missed());
        }
        assertFalse(exit.due(quest, account));
    }

    @Test
    public void theRunnerUsesIt() {
        assertTrue(Arrays.stream(F2pAscentPlugin.preps(null, null)).anyMatch(ThalzarExit.class::isInstance));
    }
}
