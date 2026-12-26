package net.runelite.client.plugins.microbot.f2pascent;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.stream.Collectors;
import net.runelite.api.Quest;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.plugins.microbot.util.Global;
import net.runelite.client.plugins.microbot.util.player.Rs2Player;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

public class ShipExitTest {
    private static final WorldPoint IN_THE_HULL = new WorldPoint(3047, 9640, 1);
    private static final WorldPoint ON_DECK = new WorldPoint(3048, 3208, 1);
    private static final WorldPoint DOCK = new WorldPoint(3047, 3204, 0);

    private final Step quest = F2pRoute.build().stream()
            .filter(s -> s.getId().equals(F2pRoute.questId(Quest.DRAGON_SLAYER_I))).findFirst().orElseThrow();
    private final AccountState account = AccountState.builder().build();
    private WorldPoint here = IN_THE_HULL;
    private boolean clicksLand = true;
    private boolean map = true;
    private int stage = 6;
    private final ShipExit exit = new ShipExit(() -> goTo(ON_DECK), () -> goTo(DOCK), () -> map, () -> stage);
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
    public void withTheMapItLeavesTheHullAndThenTheDeck() {
        assertTrue(exit.due(quest, account));
        exit.make(quest, account);
        assertEquals(ON_DECK, here);
        assertTrue(exit.due(quest, account));
        exit.make(quest, account);
        assertEquals(DOCK, here);
        assertFalse(exit.due(quest, account));
    }

    @Test
    public void itStaysAboardToRepairTheHull() {
        map = false;
        assertFalse(exit.due(quest, account));
    }

    @Test
    public void itStaysAboardToSailWithNed() {
        here = ON_DECK;
        stage = ShipExit.READY_TO_SAIL;
        assertFalse(exit.due(quest, account));
    }

    @Test
    public void clicksThatDoNotLandAreGivenUp() {
        clicksLand = false;
        for (int i = 0; i < ShipExit.MAX_FAILED_ATTEMPTS; i++) {
            assertTrue(exit.due(quest, account));
            exit.make(quest, account);
            assertTrue(exit.missed());
        }
        assertFalse(exit.due(quest, account));
    }

    /** With the map in hand {@link ElvargFood} wants to go to a bank, over a gangplank the walker does not know. */
    @Test
    public void theMapIsJoinedAndTheShipLeftBeforeAnythingWalksToABank() {
        List<Class<?>> order = Arrays.stream(F2pAscentPlugin.preps(null, null)).map(Prep::getClass).collect(Collectors.toList());
        int left = order.indexOf(ShipExit.class);
        assertTrue(order.indexOf(CrandorMap.class) >= 0 && order.indexOf(CrandorMap.class) < left);
        assertTrue(left < order.indexOf(NearBanks.class));
    }
}
