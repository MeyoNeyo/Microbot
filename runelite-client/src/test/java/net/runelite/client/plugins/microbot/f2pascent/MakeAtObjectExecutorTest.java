package net.runelite.client.plugins.microbot.f2pascent;

import static org.junit.Assert.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.function.BooleanSupplier;
import net.runelite.api.TileObject;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.api.tileobject.Rs2TileObjectCache;
import net.runelite.client.plugins.microbot.api.tileobject.Rs2TileObjectQueryable;
import net.runelite.client.plugins.microbot.api.tileobject.models.Rs2TileObjectModel;
import net.runelite.client.plugins.microbot.util.Global;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import net.runelite.client.plugins.microbot.util.player.Rs2Player;
import net.runelite.client.plugins.microbot.util.tile.Rs2Tile;
import net.runelite.client.plugins.microbot.util.walker.Rs2Walker;
import net.runelite.client.plugins.microbot.util.walker.WalkerState;
import net.runelite.client.plugins.microbot.util.widget.Rs2Widget;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

public class MakeAtObjectExecutorTest {
    private static final WorldPoint WHEEL = F2pRoute.LUMBRIDGE_SPINNING_WHEEL;

    private final Step step = new Step(F2pRoute.SPIN_WOOL, "Spin", Step.Kind.GATHER,
            Requirements.itemOwned(ItemID.BALL_OF_WOOL, 3, "Ball of wool"), List.of());
    private final MakeAtObjectExecutor executor = new MakeAtObjectExecutor(WHEEL, "Spinning wheel", "Spin",
            ItemID.WOOL, ItemID.BALL_OF_WOOL, 3, "Ball of wool");

    private int wool = 3;
    private int balls;
    private boolean widgetOpen;
    private boolean spinning;
    private WorldPoint player = WHEEL;
    private final Rs2TileObjectQueryable query = mock(Rs2TileObjectQueryable.class, RETURNS_SELF);
    private MockedStatic<Microbot> microbot;
    private MockedStatic<Rs2Inventory> inventory;
    private MockedStatic<Rs2Player> rs2Player;
    private MockedStatic<Rs2Walker> walker;
    private MockedStatic<Rs2Widget> widget;
    private MockedStatic<Global> global;
    private boolean wheelReachable = true;
    private MockedStatic<Rs2Tile> tile;

    @Before
    public void setUp() {
        Rs2TileObjectCache cache = mock(Rs2TileObjectCache.class);
        when(cache.query()).thenReturn(query);
        Rs2TileObjectModel wheel = mock(Rs2TileObjectModel.class);
        TileObject wheelObject = mock(TileObject.class);
        when(wheel.getTileObject()).thenReturn(wheelObject);
        // Live, the model's own check answered "reachable" from the corridor behind the wall: it
        // looks at the tiles beside the wheel, not at the wall edge between them.
        when(wheel.isReachable()).thenReturn(true);
        tile = Mockito.mockStatic(Rs2Tile.class);
        tile.when(() -> Rs2Tile.isTileObjectReachable(wheelObject)).thenAnswer(i -> wheelReachable);
        when(query.nearestOnClientThread()).thenReturn(wheel);
        when(query.interact(anyString())).thenAnswer(i -> {
            if (!wheelReachable) {
                return false; // the game answers "I can't reach that"
            }
            widgetOpen = true;
            return true;
        });
        microbot = Mockito.mockStatic(Microbot.class);
        microbot.when(Microbot::getRs2TileObjectCache).thenReturn(cache);
        inventory = Mockito.mockStatic(Rs2Inventory.class);
        inventory.when(() -> Rs2Inventory.count(ItemID.BALL_OF_WOOL)).thenAnswer(i -> balls);
        inventory.when(() -> Rs2Inventory.hasItem(ItemID.WOOL)).thenAnswer(i -> wool > 0);
        rs2Player = Mockito.mockStatic(Rs2Player.class);
        rs2Player.when(Rs2Player::getWorldLocation).thenAnswer(i -> player);
        // Spinning makes one ball per look while wool lasts.
        rs2Player.when(Rs2Player::isAnimating).thenAnswer(i -> spinning && wool > 0);
        walker = Mockito.mockStatic(Rs2Walker.class);
        widget = Mockito.mockStatic(Rs2Widget.class);
        widget.when(Rs2Widget::isProductionWidgetOpen).thenAnswer(i -> widgetOpen);
        widget.when(() -> Rs2Widget.handleProcessingInterface("Ball of wool")).thenAnswer(i -> {
            widgetOpen = false;
            spinning = true;
            spin();
            return true;
        });
        global = Mockito.mockStatic(Global.class);
        global.when(() -> Global.sleepUntil(any(BooleanSupplier.class), anyInt())).thenAnswer(i -> {
            if (spinning) {
                spin();
            }
            return i.<BooleanSupplier>getArgument(0).getAsBoolean();
        });
    }

    private void spin() {
        if (wool > 0) {
            wool--;
            balls++;
        }
    }

    @After
    public void tearDown() {
        tile.close();
        global.close();
        widget.close();
        walker.close();
        rs2Player.close();
        inventory.close();
        microbot.close();
    }

    /**
     * Run of 2026-12-21: the walker left the player in the castle corridor, three tiles from the
     * wheel but on the far side of the spinning room's wall and door; every Spin was "can't reach".
     */
    @Test
    public void aShutDoorIsWalkedThroughBeforeUsingTheWheel() {
        wheelReachable = false;
        walker.when(() -> Rs2Walker.walkTo(WHEEL, MakeAtObjectExecutor.THROUGH_DOOR_DISTANCE)).thenAnswer(i -> {
            wheelReachable = true;
            return true;
        });

        assertEquals(StepExecutor.Result.WORKING, executor.execute(step));

        walker.verify(() -> Rs2Walker.walkTo(WHEEL, MakeAtObjectExecutor.THROUGH_DOOR_DISTANCE));
        assertEquals("Using the Spinning wheel", executor.status());
    }

    @Test
    public void aDoorThatCannotBePassedIsAFailedAttemptWithoutAClick() {
        wheelReachable = false;
        walker.when(() -> Rs2Walker.walkTo(WHEEL, MakeAtObjectExecutor.THROUGH_DOOR_DISTANCE)).thenReturn(false);

        assertEquals(StepExecutor.Result.WORKING, executor.execute(step));

        assertEquals("Could not get past the door to the Spinning wheel (1/" + MakeAtObjectExecutor.MAX_FAILED_ATTEMPTS + ")",
                executor.status());
        verify(query, never()).interact(anyString());
    }

    @Test
    public void usesTheWheelPicksBallsAndWaitsWhileSpinning() {
        StepExecutor.Result result = StepExecutor.Result.WORKING;
        int calls = 0;
        while (result == StepExecutor.Result.WORKING && calls++ < 10) {
            result = executor.execute(step);
        }

        assertEquals(executor.status(), StepExecutor.Result.DONE, result);
        assertEquals(3, balls);
        // Clicked the wheel once; while spinning it only waited.
        verify(query, Mockito.times(1)).interact("Spin");
    }

    @Test
    public void walksToTheWheelFirst() {
        player = new WorldPoint(3222, 3218, 0);
        walker.when(() -> Rs2Walker.walkStep(any(WorldPoint.class), anyInt())).thenReturn(WalkerState.MOVING);

        assertEquals(StepExecutor.Result.WORKING, executor.execute(step));
        assertEquals("Walking to the Spinning wheel", executor.status());
        verify(query, never()).interact(anyString());
    }

    @Test
    public void runningOutOfWoolBeforeTheTargetFails() {
        wool = 0;

        assertEquals(StepExecutor.Result.FAILED, executor.execute(step));
        assertEquals("Nothing left to make Ball of wool from (0/3)", executor.status());
    }

    @Test
    public void aWheelThatShowsNoOptionsFailsAfterFourTries() {
        Mockito.doReturn(false).when(query).interact(anyString());

        for (int attempt = 1; attempt < MakeAtObjectExecutor.MAX_FAILED_ATTEMPTS; attempt++) {
            assertEquals(StepExecutor.Result.WORKING, executor.execute(step));
        }
        assertEquals(StepExecutor.Result.FAILED, executor.execute(step));
    }

    /** Run 2026-12-22: the furnace made the bronze bar at once, and waiting for a menu took ten seconds twice. */
    @Test
    public void aProductMadeWithoutAMenuIsNoFailure() {
        Mockito.doAnswer(i -> {
            spin();
            return true;
        }).when(query).interact(anyString());

        assertEquals(StepExecutor.Result.WORKING, executor.execute(step));

        assertEquals("Ball of wool 1/3", executor.status());
    }

    @Test
    public void aWheelReachableFromAFewTilesAwayIsClickedFromThere() {
        player = WHEEL.dx(-8);

        assertEquals(StepExecutor.Result.WORKING, executor.execute(step));

        walker.verify(() -> Rs2Walker.walkStep(any(WorldPoint.class), anyInt()), never());
        verify(query).interact(anyString());
    }

    @Test
    public void aWheelBehindAWallIsWalkedToNotClickedFromAfar() {
        player = WHEEL.dx(-8);
        wheelReachable = false;
        walker.when(() -> Rs2Walker.walkStep(any(WorldPoint.class), anyInt())).thenReturn(WalkerState.MOVING);

        executor.execute(step);

        walker.verify(() -> Rs2Walker.walkStep(any(WorldPoint.class), anyInt()));
        verify(query, never()).interact(anyString());
    }
}
