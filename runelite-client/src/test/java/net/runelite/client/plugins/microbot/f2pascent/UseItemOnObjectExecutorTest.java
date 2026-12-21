package net.runelite.client.plugins.microbot.f2pascent;

import static org.junit.Assert.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.function.BooleanSupplier;
import net.runelite.api.TileObject;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.ObjectID;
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
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

public class UseItemOnObjectExecutorTest {
    private final Step step = new Step(F2pRoute.FILL_BUCKETS, "Fill", Step.Kind.GATHER,
            Requirements.itemOwned(ItemID.BUCKET_WATER, 2, "Bucket of water"), List.of());
    private final UseItemOnObjectExecutor executor = new UseItemOnObjectExecutor(F2pRoute.VARROCK_PALACE_SINK,
            ObjectID.FAI_VARROCK_POSH_SINK, "sink", ItemID.BUCKET_EMPTY, ItemID.BUCKET_WATER, 2, "bucket of water");
    private final Rs2TileObjectCache cache = mock(Rs2TileObjectCache.class);
    private final Rs2TileObjectQueryable query = mock(Rs2TileObjectQueryable.class, RETURNS_SELF);
    private final Rs2TileObjectModel sink = mock(Rs2TileObjectModel.class);
    private final TileObject sinkObject = mock(TileObject.class);

    private int empty = 2;
    private int full;
    private boolean fills = true;
    private MockedStatic<Microbot> microbot;
    private MockedStatic<Rs2Inventory> inventory;
    private MockedStatic<Rs2Player> player;
    private MockedStatic<Rs2Walker> walker;
    private MockedStatic<Rs2Tile> tile;
    private MockedStatic<Global> global;

    @Before
    public void setUp() {
        when(cache.query()).thenReturn(query);
        when(query.nearestOnClientThread()).thenReturn(sink);
        when(sink.getTileObject()).thenReturn(sinkObject);
        microbot = Mockito.mockStatic(Microbot.class);
        microbot.when(Microbot::getRs2TileObjectCache).thenReturn(cache);
        inventory = Mockito.mockStatic(Rs2Inventory.class);
        inventory.when(() -> Rs2Inventory.count(ItemID.BUCKET_WATER)).thenAnswer(i -> full);
        inventory.when(() -> Rs2Inventory.hasItem(ItemID.BUCKET_EMPTY)).thenAnswer(i -> empty > 0);
        inventory.when(() -> Rs2Inventory.useItemOnObject(ItemID.BUCKET_EMPTY, ObjectID.FAI_VARROCK_POSH_SINK))
                .thenAnswer(i -> {
                    if (fills) {
                        empty--;
                        full++;
                    }
                    return true;
                });
        player = Mockito.mockStatic(Rs2Player.class);
        player.when(Rs2Player::getWorldLocation).thenReturn(F2pRoute.VARROCK_PALACE_SINK);
        walker = Mockito.mockStatic(Rs2Walker.class);
        walker.when(() -> Rs2Walker.walkStep(any(WorldPoint.class), anyInt())).thenReturn(WalkerState.ARRIVED);
        tile = Mockito.mockStatic(Rs2Tile.class);
        tile.when(() -> Rs2Tile.isTileObjectReachable(sinkObject)).thenReturn(true);
        global = Mockito.mockStatic(Global.class);
        global.when(() -> Global.sleepUntil(any(BooleanSupplier.class), anyInt()))
                .thenAnswer(i -> i.<BooleanSupplier>getArgument(0).getAsBoolean());
    }

    @After
    public void tearDown() {
        global.close();
        tile.close();
        walker.close();
        player.close();
        inventory.close();
        microbot.close();
    }

    private StepExecutor.Result run() {
        StepExecutor.Result result = StepExecutor.Result.WORKING;
        for (int tick = 0; tick < 50 && result == StepExecutor.Result.WORKING; tick++) {
            result = executor.execute(step);
        }
        return result;
    }

    @Test
    public void fillsBucketsAtTheSinkUntilTwoAreFull() {
        assertEquals(StepExecutor.Result.DONE, run());

        assertEquals(2, full);
    }

    @Test
    public void usesThatFillNothingEndAsFailed() {
        fills = false;

        assertEquals(StepExecutor.Result.FAILED, run());
    }

    @Test
    public void noEmptyBucketLeftBeforeTheTargetFailsAtOnce() {
        empty = 1;

        assertEquals(StepExecutor.Result.FAILED, run());
        assertEquals(1, full);
    }

    @Test
    public void aSinkBehindAWallSendsTheFullWalkerFirst() {
        tile.when(() -> Rs2Tile.isTileObjectReachable(sinkObject)).thenReturn(false);
        walker.when(() -> Rs2Walker.walkTo(any(WorldPoint.class), anyInt())).thenReturn(false);

        assertEquals(StepExecutor.Result.FAILED, run());

        assertEquals(0, full);
    }
}
