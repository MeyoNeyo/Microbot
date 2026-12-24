package net.runelite.client.plugins.microbot.f2pascent;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.ObjectID;
import net.runelite.client.plugins.microbot.util.player.Rs2Player;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

public class FortressExitTest {
    private static final WorldPoint AT_THE_HOLE = new WorldPoint(3030, 3507, 1);
    private static final WorldPoint BEHIND_THE_WALL = new WorldPoint(3030, 3511, 1);
    private static final WorldPoint MEETING_ROOM = new WorldPoint(3022, 3517, 0);

    private final AccountState account = AccountState.builder().build();
    private final List<Integer> clicked = new ArrayList<>();
    private WorldPoint here = AT_THE_HOLE;
    private boolean clicksLand = true;
    private final FortressExit exit = new FortressExit((id, at) -> {
        clicked.add(id);
        if (clicksLand) {
            here = id == ObjectID.BKSECRETDOOR ? BEHIND_THE_WALL : MEETING_ROOM;
        }
        return clicksLand;
    });
    private MockedStatic<Rs2Player> player;

    @Before
    public void setUp() {
        player = Mockito.mockStatic(Rs2Player.class);
        player.when(Rs2Player::getWorldLocation).thenAnswer(i -> here);
    }

    @After
    public void tearDown() {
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
        assertEquals(MEETING_ROOM, here);
    }

    @Test
    public void duringTheQuestItselfThePlayerStays() {
        assertFalse(exit.due(step("quest-black-knights-fortress"), account));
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
