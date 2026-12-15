package net.runelite.client.plugins.microbot.f2pascent;

import static org.junit.Assert.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;

import java.util.List;
import java.util.function.BooleanSupplier;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.plugins.microbot.util.Global;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

public class DropExecutorTest {
    private final Step step = new Step("drop-shears", "Drop the shears", Step.Kind.GATHER,
            Requirements.itemNotCarried(ItemID.SHEARS, "Shears"), List.of());
    private final DropExecutor executor = new DropExecutor(ItemID.SHEARS, "shears");

    private int shears = 1;
    private boolean drops = true;
    private MockedStatic<Rs2Inventory> inventory;
    private MockedStatic<Global> global;

    @Before
    public void setUp() {
        inventory = Mockito.mockStatic(Rs2Inventory.class);
        inventory.when(() -> Rs2Inventory.count(ItemID.SHEARS)).thenAnswer(i -> shears);
        inventory.when(() -> Rs2Inventory.drop(ItemID.SHEARS)).thenAnswer(i -> {
            if (drops) {
                shears--;
            }
            return true;
        });
        global = Mockito.mockStatic(Global.class);
        global.when(() -> Global.sleepUntil(any(BooleanSupplier.class), anyInt()))
                .thenAnswer(i -> i.<BooleanSupplier>getArgument(0).getAsBoolean());
    }

    @After
    public void tearDown() {
        global.close();
        inventory.close();
    }

    @Test
    public void dropsTheItemThenIsDone() {
        assertEquals(StepExecutor.Result.WORKING, executor.execute(step));
        assertEquals(StepExecutor.Result.DONE, executor.execute(step));
        assertEquals("Dropped the shears", executor.status());
    }

    @Test
    public void nothingToDropIsDoneAtOnce() {
        shears = 0;

        assertEquals(StepExecutor.Result.DONE, executor.execute(step));
        inventory.verify(() -> Rs2Inventory.drop(anyInt()), Mockito.never());
    }

    @Test
    public void dropsThatDoNotLandFailAfterThreeAttempts() {
        drops = false;

        assertEquals(StepExecutor.Result.WORKING, executor.execute(step));
        assertEquals(StepExecutor.Result.WORKING, executor.execute(step));
        assertEquals(StepExecutor.Result.FAILED, executor.execute(step));
        assertEquals("Could not drop the shears (3/3)", executor.status());
    }
}
