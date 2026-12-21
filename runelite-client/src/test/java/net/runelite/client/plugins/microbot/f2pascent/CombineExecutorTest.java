package net.runelite.client.plugins.microbot.f2pascent;

import static org.junit.Assert.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;

import java.util.List;
import java.util.function.BooleanSupplier;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.plugins.microbot.util.Global;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import net.runelite.client.plugins.microbot.util.widget.Rs2Widget;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

public class CombineExecutorTest {
    private final Step step = new Step(F2pRoute.MAKE_SOFT_CLAY, "Soft clay", Step.Kind.GATHER,
            Requirements.itemOwned(ItemID.SOFTCLAY, 1, "Soft clay"), List.of());
    private final CombineExecutor executor =
            new CombineExecutor(ItemID.BUCKET_WATER, ItemID.CLAY, ItemID.SOFTCLAY, 1, "Soft clay");

    private int water = 2;
    private int clay = 7;
    private int soft;
    private boolean makeInterface;
    private boolean interfaceOpen;
    /** Whether a combine makes anything (false: the game ignores it). */
    private boolean makes = true;
    private MockedStatic<Rs2Inventory> inventory;
    private MockedStatic<Rs2Widget> widget;
    private MockedStatic<Global> global;

    @Before
    public void setUp() {
        inventory = Mockito.mockStatic(Rs2Inventory.class);
        inventory.when(() -> Rs2Inventory.count(ItemID.SOFTCLAY)).thenAnswer(i -> soft);
        inventory.when(() -> Rs2Inventory.hasItem(ItemID.BUCKET_WATER)).thenAnswer(i -> water > 0);
        inventory.when(() -> Rs2Inventory.hasItem(ItemID.CLAY)).thenAnswer(i -> clay > 0);
        inventory.when(() -> Rs2Inventory.combine(ItemID.BUCKET_WATER, ItemID.CLAY)).thenAnswer(i -> {
            if (makeInterface) {
                interfaceOpen = true;
            } else if (makes) {
                make();
            }
            return true;
        });
        widget = Mockito.mockStatic(Rs2Widget.class);
        widget.when(Rs2Widget::isProductionWidgetOpen).thenAnswer(i -> interfaceOpen);
        widget.when(() -> Rs2Widget.enableQuantityOption("1")).thenAnswer(i -> quantityOne = true);
        // The game remembers "All": without a quantity of one, every bucket of water is used.
        widget.when(() -> Rs2Widget.handleProcessingInterface("Soft clay")).thenAnswer(i -> {
            interfaceOpen = false;
            do {
                make();
            } while (!quantityOne && water > 0 && clay > 0);
            return true;
        });
        global = Mockito.mockStatic(Global.class);
        global.when(() -> Global.sleepUntil(any(BooleanSupplier.class), anyInt()))
                .thenAnswer(i -> i.<BooleanSupplier>getArgument(0).getAsBoolean());
    }

    private boolean quantityOne;

    private void make() {
        water--;
        clay--;
        soft++;
    }

    @After
    public void tearDown() {
        global.close();
        widget.close();
        inventory.close();
    }

    private StepExecutor.Result run() {
        StepExecutor.Result result = StepExecutor.Result.WORKING;
        for (int tick = 0; tick < 20 && result == StepExecutor.Result.WORKING; tick++) {
            result = executor.execute(step);
        }
        return result;
    }

    @Test
    public void usesWaterOnClayForOneSoftClayAndLeavesTheRest() {
        assertEquals(StepExecutor.Result.DONE, run());

        assertEquals(1, soft);
        assertEquals(6, clay);
        assertEquals(1, water);
    }

    @Test
    public void answersAMakeInterfaceWithTheProduct() {
        makeInterface = true;

        assertEquals(StepExecutor.Result.DONE, run());

        assertEquals(1, soft);
    }

    /** Run of 2026-12-22: the make menu softened clay with both buckets, leaving Doric's clay short. */
    @Test
    public void aMakeMenuOnAllStillMakesOnlyTheOneSoftClay() {
        makeInterface = true;
        water = 2;

        assertEquals(StepExecutor.Result.DONE, run());

        assertEquals(1, soft);
        assertEquals(1, water);
    }

    @Test
    public void withoutWaterItFailsAtOnce() {
        water = 0;

        assertEquals(StepExecutor.Result.FAILED, executor.execute(step));
    }

    @Test
    public void combinesThatMakeNothingEndAsFailed() {
        makes = false;

        assertEquals(StepExecutor.Result.FAILED, run());
    }
}
