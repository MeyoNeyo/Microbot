package net.runelite.client.plugins.microbot.f2pascent;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;

import java.util.Arrays;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.plugins.microbot.shortestpath.pathfinder.PathfinderConfig;
import net.runelite.client.plugins.microbot.util.walker.Rs2PathApi;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

public class OneWayDoorsTest {
    private static final WorldPoint HALL = new WorldPoint(3108, 3354, 0);
    private static final WorldPoint DOORSTEP = new WorldPoint(3108, 3353, 0);
    private final Step step = F2pRoute.build().get(0);
    private final OneWayDoors doors = new OneWayDoors();
    private MockedStatic<Rs2PathApi> paths;

    @Before
    public void setUp() {
        paths = Mockito.mockStatic(Rs2PathApi.class);
    }

    @After
    public void tearDown() {
        paths.close();
    }

    @Test
    public void waitsForTheWalkersMapThenTellsItOnce() {
        assertFalse(doors.due(step, null));

        paths.when(Rs2PathApi::getPathfinderConfig).thenReturn(mock(PathfinderConfig.class));
        assertTrue(doors.due(step, null));
        doors.make(step, null);

        assertFalse(doors.due(step, null));
    }

    /** The quests go in through the front door, so only the way out may be shut. */
    @Test
    public void theManorsFrontDoorIsShutFromTheInsideOnly() {
        doors.make(step, null);

        paths.verify(() -> Rs2PathApi.learnBlockedEdge(eq(HALL), eq(DOORSTEP), anyString()));
        paths.verify(() -> Rs2PathApi.learnBlockedEdge(eq(HALL.dx(1)), eq(DOORSTEP.dx(1)), anyString()));
        paths.verify(() -> Rs2PathApi.learnBlockedEdge(eq(DOORSTEP), any(), anyString()), Mockito.never());
        paths.verify(() -> Rs2PathApi.learnBlockedEdge(eq(DOORSTEP.dx(1)), any(), anyString()), Mockito.never());
    }

    /** Before any prep that may walk to a bank or a grave from inside the manor. */
    @Test
    public void theWalkerIsToldBeforeAnythingWalks() {
        assertEquals(OneWayDoors.class, Arrays.stream(F2pAscentPlugin.preps(null, null)).findFirst().orElseThrow().getClass());
    }
}
