package net.runelite.client.plugins.microbot.f2pascent;

import static org.junit.Assert.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.plugins.microbot.util.Global;
import net.runelite.client.plugins.microbot.util.equipment.Rs2Equipment;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

public class WearExecutorTest {
    private final Step step = new Step(F2pRoute.WEAR_BKF_DISGUISE, "Wear", Step.Kind.GATHER,
            Requirements.itemWorn(ItemID.IRON_CHAINBODY, "Iron chainbody"), List.of());
    private final Set<Integer> carried = new HashSet<>();
    private final Set<Integer> worn = new HashSet<>();
    private boolean wearWorks = true;
    private MockedStatic<Rs2Inventory> inventory;
    private MockedStatic<Rs2Equipment> equipment;
    private MockedStatic<Global> global;
    private final WearExecutor executor = new WearExecutor(List.of(ItemID.BRONZE_MED_HELM, ItemID.IRON_CHAINBODY),
            "the disguise");

    @Before
    public void setUp() {
        inventory = Mockito.mockStatic(Rs2Inventory.class);
        inventory.when(() -> Rs2Inventory.hasItem(anyInt())).thenAnswer(i -> carried.contains(i.<Integer>getArgument(0)));
        inventory.when(() -> Rs2Inventory.interact(anyInt(), anyString())).thenAnswer(i -> {
            int id = i.getArgument(0);
            if (wearWorks && carried.remove(id)) {
                worn.add(id);
            }
            return true;
        });
        equipment = Mockito.mockStatic(Rs2Equipment.class);
        equipment.when(() -> Rs2Equipment.isWearing(anyInt())).thenAnswer(i -> worn.contains(i.<Integer>getArgument(0)));
        global = Mockito.mockStatic(Global.class);
        global.when(() -> Global.sleepUntil(any(BooleanSupplier.class), anyInt()))
                .thenAnswer(i -> i.<BooleanSupplier>getArgument(0).getAsBoolean());
    }

    @After
    public void tearDown() {
        global.close();
        equipment.close();
        inventory.close();
    }

    @Test
    public void putsOnEachItemThenIsDone() {
        carried.add(ItemID.BRONZE_MED_HELM);
        carried.add(ItemID.IRON_CHAINBODY);

        assertEquals(StepExecutor.Result.WORKING, executor.execute(step));
        assertEquals(StepExecutor.Result.WORKING, executor.execute(step));
        assertEquals(StepExecutor.Result.DONE, executor.execute(step));
        assertEquals(Set.of(ItemID.BRONZE_MED_HELM, ItemID.IRON_CHAINBODY), worn);
    }

    @Test
    public void anItemNeitherWornNorCarriedFails() {
        carried.add(ItemID.BRONZE_MED_HELM);

        executor.execute(step);

        assertEquals(StepExecutor.Result.FAILED, executor.execute(step));
    }

    @Test
    public void aWearNotSeenOnThePlayerCountsAsAFailure() {
        carried.add(ItemID.BRONZE_MED_HELM);
        wearWorks = false;

        assertEquals(StepExecutor.Result.WORKING, executor.execute(step));
        assertEquals(StepExecutor.Result.WORKING, executor.execute(step));
        assertEquals(StepExecutor.Result.FAILED, executor.execute(step));
    }
}
