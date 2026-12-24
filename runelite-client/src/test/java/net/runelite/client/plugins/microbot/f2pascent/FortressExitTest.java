package net.runelite.client.plugins.microbot.f2pascent;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.function.BooleanSupplier;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.runelite.api.Quest;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.ObjectID;
import net.runelite.client.plugins.microbot.util.player.Rs2Player;
import net.runelite.client.plugins.microbot.util.Global;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

public class FortressExitTest {
    private static final WorldPoint AT_THE_HOLE = new WorldPoint(3030, 3507, 1);
    private static final WorldPoint BEHIND_THE_WALL = new WorldPoint(3030, 3511, 1);
    private static final WorldPoint MEETING_ROOM = new WorldPoint(3022, 3517, 0);

    private final Step quest = step("quest-black-knights-fortress");
    private final AccountState account = AccountState.builder().build();
    private final List<Integer> clicked = new ArrayList<>();
    private WorldPoint here = AT_THE_HOLE;
    private boolean clicksLand = true;
    private int hungry;
    private final FortressExit exit = new FortressExit((id, at) -> {
        clicked.add(id);
        if (clicksLand) {
            here = id == ObjectID.BKSECRETDOOR ? BEHIND_THE_WALL : MEETING_ROOM;
        }
        return clicksLand;
    }, door -> {
        here = door;
        return true;
    }, new Food() {
        @Override
        public boolean due() {
            return hungry > 0;
        }

        @Override
        public String eat() {
            hungry--;
            return "Ate";
        }
    });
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

    /** Run of 2026-12-24: at the hole without a cabbage. */
    @Test
    public void itLeavesThroughTheWallAndDownTheLadder() {
        Step cabbage = step(F2pRoute.GATHER_CABBAGE);
        while (exit.due(cabbage, account)) {
            exit.make(cabbage, account);
        }

        assertEquals(List.of(ObjectID.BKSECRETDOOR, ObjectID.DK_MEETING_LADDERTOP), clicked);
        assertEquals("at the door, where the walker goes on", new WorldPoint(3020, 3515, 0), here);
    }

    /** Run of 2026-12-24: went out among the knights at a third of full health. */
    @Test
    public void itEatsInTheStorageRoomBeforeItLeaves() {
        hungry = 2;
        Step cabbage = step(F2pRoute.GATHER_CABBAGE);
        for (int bite = 0; bite < 2; bite++) {
            assertTrue(exit.due(cabbage, account));
            assertEquals("Ate", exit.make(cabbage, account));
        }
        assertTrue(clicked.isEmpty());
        assertTrue(exit.due(cabbage, account));
        exit.make(cabbage, account);
        assertEquals(List.of(ObjectID.BKSECRETDOOR), clicked);
    }

    @Test
    public void onTheWayToTheHoleItEatsBeforeTheFortressAndNotInside() {
        hungry = 1;
        here = MEETING_ROOM;
        assertFalse(exit.due(quest, account));

        here = new WorldPoint(3024, 3490, 0);
        assertTrue(exit.due(quest, account));
        assertEquals("Ate", exit.make(quest, account));
        assertFalse(exit.due(quest, account));
    }

    @Test
    public void withTheCabbageInTheHoleTheQuestLeavesToo() {
        assertTrue(exit.due(quest, AccountState.builder().questStages(Map.of(Quest.BLACK_KNIGHTS_FORTRESS, 3)).build()));
    }

    @Test
    public void duringTheQuestItselfThePlayerStays() {
        assertFalse(exit.due(quest, account));
    }

    @Test
    public void itGivesUpWhenTheClicksDoNotLand() {
        clicksLand = false;
        Step cabbage = step(F2pRoute.GATHER_CABBAGE);
        for (int attempt = 0; attempt < FortressExit.MAX_FAILED_ATTEMPTS; attempt++) {
            assertTrue(exit.due(cabbage, account));
            exit.make(cabbage, account);
            assertTrue(exit.missed());
        }
        assertFalse(exit.due(cabbage, account));
    }
}
