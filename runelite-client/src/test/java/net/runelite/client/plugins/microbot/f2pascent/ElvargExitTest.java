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

public class ElvargExitTest {
    /** Where the run of 2026-12-26 stood still. */
    private static final WorldPoint IN_THE_LAIR = new WorldPoint(2849, 9635, 0);
    private static final WorldPoint OVER_THE_WALL = new WorldPoint(2845, 9636, 0);
    private static final WorldPoint IN_THE_VOLCANO = new WorldPoint(2836, 9599, 0);

    private final Step quest = F2pRoute.build().stream()
            .filter(s -> s.getId().equals(F2pRoute.questId(Quest.DRAGON_SLAYER_I))).findFirst().orElseThrow();
    private final AccountState account = AccountState.builder().build();
    private WorldPoint here = IN_THE_LAIR;
    private boolean clicksLand = true;
    private boolean teleportReady;
    private int stage = ElvargExit.ELVARG_KILLED;
    private long now = 1_000;
    private final ElvargExit exit = new ElvargExit(() -> goTo(OVER_THE_WALL), () -> goTo(IN_THE_VOLCANO),
            () -> teleportReady, () -> stage, () -> now);
    private MockedStatic<Rs2Player> player;
    private MockedStatic<Global> global;

    private boolean goTo(WorldPoint to) {
        here = clicksLand ? to : here;
        return clicksLand;
    }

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

    @Test
    public void withElvargDeadItGoesOverTheWallAndThroughTheSecretDoor() {
        assertTrue(exit.due(quest, account));
        exit.make(quest, account);
        assertEquals(OVER_THE_WALL, here);
        assertTrue(exit.due(quest, account));
        exit.make(quest, account);
        assertEquals(IN_THE_VOLCANO, here);
        assertFalse(exit.missed());
        assertFalse(exit.due(quest, account));
    }

    @Test
    public void itStaysUntilElvargIsDead() {
        stage = ElvargExit.ELVARG_KILLED - 1;
        assertFalse(exit.due(quest, account));
    }

    @Test
    public void theWalkerFirstGetsTimeForAHomeTeleportThatIsReady() {
        teleportReady = true;
        assertFalse(exit.due(quest, account));
        now += ElvargExit.TELEPORT_MS;
        assertTrue(exit.due(quest, account));
    }

    /** Run 2026-12-26T19-10-14: a skeleton kept the player from casting for a minute, and the last lobster went. */
    @Test
    public void outsideTheLairItDoesNotWaitForATeleportThatMonstersBreakOff() {
        teleportReady = true;
        here = OVER_THE_WALL;
        assertTrue(exit.due(quest, account));
    }

    @Test
    public void clicksThatDoNotMoveThePlayerAreGivenUp() {
        clicksLand = false;
        for (int i = 0; i < ElvargExit.MAX_FAILED_ATTEMPTS; i++) {
            assertTrue(exit.due(quest, account));
            exit.make(quest, account);
            assertTrue(exit.missed());
        }
        assertFalse(exit.due(quest, account));
    }

    @Test
    public void thePluginUsesIt() {
        assertTrue(Arrays.stream(F2pAscentPlugin.preps(null, null)).anyMatch(ElvargExit.class::isInstance));
    }
}
