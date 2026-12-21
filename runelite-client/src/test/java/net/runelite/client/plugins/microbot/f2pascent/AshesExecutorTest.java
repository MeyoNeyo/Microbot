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
import net.runelite.api.gameval.ItemID;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.api.tileitem.Rs2TileItemCache;
import net.runelite.client.plugins.microbot.api.tileitem.Rs2TileItemQueryable;
import net.runelite.client.plugins.microbot.api.tileobject.Rs2TileObjectCache;
import net.runelite.client.plugins.microbot.api.tileobject.Rs2TileObjectQueryable;
import net.runelite.client.plugins.microbot.util.Global;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import net.runelite.client.plugins.microbot.util.player.Rs2Player;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

public class AshesExecutorTest {
    private final Step step = new Step(F2pRoute.GATHER_ASHES, "Ashes", Step.Kind.GATHER, Requirements.bankKnown(),
            List.of());
    private final Rs2TileObjectCache objects = mock(Rs2TileObjectCache.class);
    private final Rs2TileObjectQueryable objectQuery = mock(Rs2TileObjectQueryable.class, RETURNS_SELF);
    private final Rs2TileItemCache items = mock(Rs2TileItemCache.class);
    private final Rs2TileItemQueryable itemQuery = mock(Rs2TileItemQueryable.class, RETURNS_SELF);

    private final Map<Integer, Integer> carried = new HashMap<>(Map.of(ItemID.BRONZE_AXE, 1, ItemID.TINDERBOX, 1));
    private long now;
    private boolean ashesOnGround;
    private MockedStatic<Microbot> microbot;
    private MockedStatic<Rs2Inventory> inventory;
    private MockedStatic<Rs2Player> player;
    private MockedStatic<Global> global;
    private final AshesExecutor executor = new AshesExecutor(F2pRoute.DRAYNOR_BANK_TREES, () -> now);

    @Before
    public void setUp() {
        when(objects.query()).thenReturn(objectQuery);
        when(objectQuery.interact(anyString())).thenAnswer(i -> {
            carried.put(ItemID.LOGS, 1);
            return true;
        });
        when(items.query()).thenReturn(itemQuery);
        when(itemQuery.interact(anyString())).thenAnswer(i -> {
            if (!ashesOnGround) {
                return false;
            }
            ashesOnGround = false;
            carried.put(ItemID.ASHES, 1);
            return true;
        });
        microbot = Mockito.mockStatic(Microbot.class);
        microbot.when(Microbot::getRs2TileObjectCache).thenReturn(objects);
        microbot.when(Microbot::getRs2TileItemCache).thenReturn(items);
        inventory = Mockito.mockStatic(Rs2Inventory.class);
        inventory.when(() -> Rs2Inventory.hasItem(anyInt())).thenAnswer(i -> carried.getOrDefault(i.<Integer>getArgument(0), 0) > 0);
        inventory.when(() -> Rs2Inventory.count(anyInt())).thenAnswer(i -> carried.getOrDefault(i.<Integer>getArgument(0), 0));
        inventory.when(() -> Rs2Inventory.combine(ItemID.TINDERBOX, ItemID.LOGS)).thenAnswer(i -> {
            carried.remove(ItemID.LOGS);
            return true;
        });
        player = Mockito.mockStatic(Rs2Player.class);
        player.when(Rs2Player::getWorldLocation).thenReturn(F2pRoute.DRAYNOR_BANK_TREES);
        global = Mockito.mockStatic(Global.class);
        global.when(() -> Global.sleepUntil(any(BooleanSupplier.class), anyInt()))
                .thenAnswer(i -> i.<BooleanSupplier>getArgument(0).getAsBoolean());
    }

    @After
    public void tearDown() {
        global.close();
        player.close();
        inventory.close();
        microbot.close();
    }

    @Test
    public void chopsLightsWaitsForTheFireAndTakesTheAshes() {
        assertEquals(StepExecutor.Result.WORKING, executor.execute(step));
        assertEquals(1, (int) carried.get(ItemID.LOGS));
        assertEquals(StepExecutor.Result.WORKING, executor.execute(step));
        assertEquals("Lit a fire", executor.status());
        now += 30_000;
        assertEquals(StepExecutor.Result.WORKING, executor.execute(step));
        assertEquals("Waiting for the fire to burn out (30 s)", executor.status());

        ashesOnGround = true;
        executor.execute(step);

        assertEquals(StepExecutor.Result.DONE, executor.execute(step));
    }

    @Test
    public void withoutAnAxeOrTinderboxItFailsAtOnce() {
        carried.remove(ItemID.TINDERBOX);

        assertEquals(StepExecutor.Result.FAILED, executor.execute(step));
    }

    @Test
    public void aFireThatLeavesNoAshesEndsAsFailedInTime() {
        StepExecutor.Result result = StepExecutor.Result.WORKING;
        for (int tick = 0; tick < 2000 && result == StepExecutor.Result.WORKING; tick++) {
            result = executor.execute(step);
            now += 600;
        }

        assertEquals(StepExecutor.Result.FAILED, result);
    }
}
