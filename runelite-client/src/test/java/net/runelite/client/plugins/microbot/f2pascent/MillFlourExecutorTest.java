package net.runelite.client.plugins.microbot.f2pascent;

import static org.junit.Assert.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.ObjectID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.api.tileobject.Rs2TileObjectCache;
import net.runelite.client.plugins.microbot.api.tileobject.Rs2TileObjectQueryable;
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

/** A small simulated mill: wheat field, hopper, controls and bin react like the game. */
public class MillFlourExecutorTest {
    private final Step step = new Step(F2pRoute.MILL_FLOUR, "Mill flour", Step.Kind.GATHER,
            Requirements.itemOwned(ItemID.POT_FLOUR, 4, "Pot of flour"), List.of());
    private final MillFlourExecutor executor = new MillFlourExecutor(4);

    private final Map<Integer, Integer> inventory = new HashMap<>();
    private int inBin;
    private int inHopper;
    private WorldPoint player = MillFlourExecutor.HOPPER;
    private Integer lastQueriedId;
    private final Rs2TileObjectQueryable query = mock(Rs2TileObjectQueryable.class, RETURNS_SELF);
    private MockedStatic<Microbot> microbot;
    private MockedStatic<Rs2Inventory> rs2Inventory;
    private MockedStatic<Rs2Player> rs2Player;
    private MockedStatic<Rs2Walker> walker;
    private MockedStatic<Global> global;
    /** The wheat field's gate stands open; GatherExecutorTest covers a shut one. */
    private MockedStatic<Rs2Tile> tile;

    @Before
    public void setUp() {
        inventory.put(ItemID.POT_EMPTY, 3);
        inventory.put(ItemID.POT_FLOUR, 1);
        Rs2TileObjectCache cache = mock(Rs2TileObjectCache.class);
        when(cache.query()).thenReturn(query);
        when(query.withId(anyInt())).thenAnswer(i -> {
            lastQueriedId = i.getArgument(0);
            return query;
        });
        when(query.withIds(any(int[].class))).thenAnswer(i -> {
            // Varargs arrive expanded. The scene holds the bin by its base id; the flour form is its
            // impostor (run 2026-12-21).
            boolean bin = java.util.Arrays.stream(i.getArguments())
                    .anyMatch(id -> Integer.valueOf(ObjectID.MILLBASE).equals(id));
            lastQueriedId = bin ? ObjectID.MILLBASE : null;
            return query;
        });
        when(query.withName(anyString())).thenAnswer(i -> {
            lastQueriedId = null;
            return query;
        });
        when(query.interact(anyString())).thenAnswer(i -> act(i.getArgument(0)));
        microbot = Mockito.mockStatic(Microbot.class);
        microbot.when(Microbot::getRs2TileObjectCache).thenReturn(cache);
        microbot.when(() -> Microbot.getVarbitValue(VarbitID.MILL_FLOUR)).thenAnswer(i -> inBin);
        rs2Inventory = Mockito.mockStatic(Rs2Inventory.class);
        rs2Inventory.when(() -> Rs2Inventory.count(anyInt())).thenAnswer(i -> inventory.getOrDefault(i.<Integer>getArgument(0), 0));
        rs2Inventory.when(() -> Rs2Inventory.hasItem(anyInt())).thenAnswer(i -> inventory.getOrDefault(i.<Integer>getArgument(0), 0) > 0);
        rs2Inventory.when(() -> Rs2Inventory.useItemOnObject(ItemID.GRAIN, ObjectID.HOPPER1)).thenAnswer(i -> {
            if (inventory.getOrDefault(ItemID.GRAIN, 0) == 0 || inHopper > 0 || !player.equals(MillFlourExecutor.HOPPER)) {
                return false;
            }
            inventory.merge(ItemID.GRAIN, -1, Integer::sum);
            inHopper++;
            return true;
        });
        rs2Player = Mockito.mockStatic(Rs2Player.class);
        rs2Player.when(Rs2Player::getWorldLocation).thenAnswer(i -> player);
        walker = Mockito.mockStatic(Rs2Walker.class);
        walker.when(() -> Rs2Walker.walkStep(any(WorldPoint.class), anyInt())).thenAnswer(i -> {
            player = i.getArgument(0); // one call takes the character there
            return WalkerState.MOVING;
        });
        tile = Mockito.mockStatic(Rs2Tile.class);
        tile.when(() -> Rs2Tile.isTileReachable(any(WorldPoint.class))).thenReturn(true);
        global = Mockito.mockStatic(Global.class);
        global.when(() -> Global.sleepUntil(any(BooleanSupplier.class), anyInt()))
                .thenAnswer(i -> i.<BooleanSupplier>getArgument(0).getAsBoolean());
    }

    private boolean act(String action) {
        if ("Pick".equals(action) && lastQueriedId == null) {
            inventory.merge(ItemID.GRAIN, 1, Integer::sum);
            return true;
        }
        if ("Operate".equals(action) && Integer.valueOf(ObjectID.HOPPERLEVERS1).equals(lastQueriedId) && inHopper > 0) {
            inHopper--;
            inBin++;
            return true;
        }
        if ("Empty".equals(action) && Integer.valueOf(ObjectID.MILLBASE).equals(lastQueriedId)
                && inBin > 0 && player.equals(MillFlourExecutor.FLOUR_BIN)) {
            inBin--;
            inventory.merge(ItemID.POT_EMPTY, -1, Integer::sum);
            inventory.merge(ItemID.POT_FLOUR, 1, Integer::sum);
            return true;
        }
        return false;
    }

    @After
    public void tearDown() {
        tile.close();
        global.close();
        walker.close();
        rs2Player.close();
        rs2Inventory.close();
        microbot.close();
    }

    @Test
    public void millsUntilEveryPotIsFlourThenIsDone() {
        StepExecutor.Result result = StepExecutor.Result.WORKING;
        for (int call = 0; call < 40 && result == StepExecutor.Result.WORKING; call++) {
            result = executor.execute(step);
        }

        assertEquals(executor.status(), StepExecutor.Result.DONE, result);
        assertEquals(4, (int) inventory.get(ItemID.POT_FLOUR));
        assertEquals(0, inBin);
        assertEquals(0, (int) inventory.getOrDefault(ItemID.GRAIN, 0));
    }

    @Test
    public void flourAlreadyInTheBinIsCollectedNotMilledAgain() {
        inBin = 3;
        player = MillFlourExecutor.FLOUR_BIN;

        StepExecutor.Result result = StepExecutor.Result.WORKING;
        for (int call = 0; call < 10 && result == StepExecutor.Result.WORKING; call++) {
            result = executor.execute(step);
        }

        assertEquals(StepExecutor.Result.DONE, result);
        assertEquals(0, (int) inventory.getOrDefault(ItemID.GRAIN, 0));
    }

    @Test
    public void withoutAnEmptyPotItFailsAtOnce() {
        inventory.put(ItemID.POT_EMPTY, 0);

        assertEquals(StepExecutor.Result.FAILED, executor.execute(step));
        assertEquals("No empty pot for flour (1/4)", executor.status());
    }

    @Test
    public void controlsThatMillNothingFailAfterFiveTries() {
        inventory.put(ItemID.GRAIN, 3);
        executor.execute(step); // grain into the hopper
        inHopper = 0; // ...but the game lost it

        StepExecutor.Result result = StepExecutor.Result.WORKING;
        for (int call = 0; call < MillFlourExecutor.MAX_FAILED_ATTEMPTS; call++) {
            result = executor.execute(step);
        }

        assertEquals(StepExecutor.Result.FAILED, result);
        assertEquals("Operating the hopper controls milled nothing (5/5)", executor.status());
    }
}
