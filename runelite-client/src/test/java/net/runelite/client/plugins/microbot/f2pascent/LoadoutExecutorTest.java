package net.runelite.client.plugins.microbot.f2pascent;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;
import net.runelite.api.EquipmentInventorySlot;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.plugins.microbot.util.Global;
import net.runelite.client.plugins.microbot.util.bank.Rs2Bank;
import net.runelite.client.plugins.microbot.util.equipment.Rs2Equipment;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import net.runelite.client.plugins.microbot.util.inventory.Rs2ItemModel;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

public class LoadoutExecutorTest {
    private final Step step = F2pRoute.build().stream()
            .filter(s -> s.getId().equals(F2pRoute.STARTER_KIT)).findFirst().orElseThrow();
    private final LoadoutExecutor executor = new LoadoutExecutor(F2pRoute.STARTER_LOADOUT);

    /** The fake game: what is worn and what the inventory holds. */
    private final Set<EquipmentInventorySlot> worn = EnumSet.noneOf(EquipmentInventorySlot.class);
    private final List<Integer> inventory = new ArrayList<>();
    private boolean bankOpen;

    private MockedStatic<Rs2Bank> bank;
    private MockedStatic<Rs2Equipment> equipment;
    private MockedStatic<Rs2Inventory> inv;
    private MockedStatic<Global> global;

    @Before
    public void setUp() {
        bank = Mockito.mockStatic(Rs2Bank.class);
        bank.when(Rs2Bank::isOpen).thenAnswer(i -> bankOpen);
        bank.when(Rs2Bank::closeBank).thenAnswer(i -> {
            bankOpen = false;
            return true;
        });
        bank.when(Rs2Bank::walkToBankAndUseBank).thenAnswer(i -> {
            bankOpen = true;
            return true;
        });
        bank.when(() -> Rs2Bank.depositAllExcept(any(Integer[].class))).thenAnswer(i -> {
            Set<Object> keep = new HashSet<>(Arrays.asList(i.getArguments()));
            inventory.removeIf(id -> !keep.contains(id));
            return true;
        });

        equipment = Mockito.mockStatic(Rs2Equipment.class);
        equipment.when(() -> Rs2Equipment.isWearing(any(EquipmentInventorySlot.class)))
                .thenAnswer(i -> worn.contains(i.<EquipmentInventorySlot>getArgument(0)));

        inv = Mockito.mockStatic(Rs2Inventory.class);
        inv.when(() -> Rs2Inventory.hasItem(any(int[].class))).thenAnswer(i -> holdsAny(i.getArguments()));
        inv.when(() -> Rs2Inventory.wield(any(int[].class))).thenAnswer(i -> {
            if (!holdsAny(i.getArguments())) {
                return false;
            }
            Integer id = (Integer) i.getArguments()[0];
            inventory.remove(id);
            worn.add(id == ItemID.BRONZE_SWORD ? EquipmentInventorySlot.WEAPON : EquipmentInventorySlot.SHIELD);
            return true;
        });
        inv.when(Rs2Inventory::items).thenAnswer(i -> inventory.stream().map(LoadoutExecutorTest::item));

        global = Mockito.mockStatic(Global.class);
        // One look at the condition stands in for waiting it out.
        global.when(() -> Global.sleepUntil(any(BooleanSupplier.class), anyInt()))
                .thenAnswer(i -> i.<BooleanSupplier>getArgument(0).getAsBoolean());

        inventory.addAll(List.of(ItemID.BRONZE_SWORD, ItemID.WOODEN_SHIELD, ItemID.POT_EMPTY, ItemID.BUCKET_EMPTY,
                ItemID.COINS, ItemID.BRONZE_AXE, ItemID.SHRIMP));
    }

    @After
    public void tearDown() {
        global.close();
        inv.close();
        equipment.close();
        bank.close();
    }

    private boolean holdsAny(Object[] ids) {
        return Arrays.stream(ids).anyMatch(inventory::contains);
    }

    private static Rs2ItemModel item(int id) {
        Rs2ItemModel model = mock(Rs2ItemModel.class);
        when(model.getId()).thenReturn(id);
        return model;
    }

    private StepExecutor.Result runUntilFinished() {
        for (int tick = 0; tick < 20; tick++) {
            StepExecutor.Result result = executor.execute(step);
            if (result != StepExecutor.Result.WORKING) {
                return result;
            }
        }
        throw new AssertionError("still working after 20 ticks: " + executor.status());
    }

    @Test
    public void freshTutorialKitIsWornThenBankedDownToTheCarryItems() {
        assertEquals(StepExecutor.Result.DONE, runUntilFinished());

        assertEquals(EnumSet.of(EquipmentInventorySlot.WEAPON, EquipmentInventorySlot.SHIELD), worn);
        assertEquals(Set.of(ItemID.POT_EMPTY, ItemID.BUCKET_EMPTY, ItemID.COINS), new HashSet<>(inventory));
        assertTrue("bank left open", !bankOpen);
        assertEquals("Wearing gear, carrying pot, bucket, coins", executor.status());
    }

    @Test
    public void wearsTheSwordBeforeTheBankIsOpened() {
        assertEquals(StepExecutor.Result.WORKING, executor.execute(step));

        assertEquals("Wearing the bronze sword", executor.status());
        bank.verify(Rs2Bank::walkToBankAndUseBank, never());
    }

    @Test
    public void closesAnOpenBankBeforeWearingGear() {
        bankOpen = true;

        assertEquals(StepExecutor.Result.WORKING, executor.execute(step));

        assertEquals("Closed the bank", executor.status());
        assertTrue(worn.isEmpty());
    }

    @Test
    public void missingSwordFailsAtOnceWithTheReason() {
        inventory.remove(Integer.valueOf(ItemID.BRONZE_SWORD));

        assertEquals(StepExecutor.Result.FAILED, executor.execute(step));
        assertEquals("No bronze sword in the inventory to wear", executor.status());
        bank.verify(() -> Rs2Bank.depositAllExcept(any(Integer[].class)), never());
    }

    @Test
    public void wearingThatIsNeverObservedGivesUpAfterThreeAttempts() {
        inv.when(() -> Rs2Inventory.wield(any(int[].class))).thenReturn(true);

        for (int attempt = 1; attempt < LoadoutExecutor.MAX_FAILED_ATTEMPTS; attempt++) {
            assertEquals(StepExecutor.Result.WORKING, executor.execute(step));
        }
        assertEquals(StepExecutor.Result.FAILED, executor.execute(step));
        assertEquals("Could not wear the bronze sword (3/3)", executor.status());
    }

    @Test
    public void depositThatLeavesItemsBehindGivesUpAndClosesTheBank() {
        worn.addAll(EnumSet.of(EquipmentInventorySlot.WEAPON, EquipmentInventorySlot.SHIELD));
        bank.when(() -> Rs2Bank.depositAllExcept(any(Integer[].class))).thenReturn(true);

        StepExecutor.Result result = runUntilFinished();

        assertEquals(StepExecutor.Result.FAILED, result);
        assertEquals("Could not bank the items that are not carried (3/3)", executor.status());
        assertTrue("bank left open", !bankOpen);
        bank.verify(() -> Rs2Bank.depositAllExcept(any(Integer[].class)), times(3));
    }

    @Test
    public void alreadyReadyIsDoneWithoutTouchingTheBank() {
        worn.addAll(EnumSet.of(EquipmentInventorySlot.WEAPON, EquipmentInventorySlot.SHIELD));
        inventory.retainAll(F2pRoute.STARTER_LOADOUT.getCarry());

        assertEquals(StepExecutor.Result.DONE, executor.execute(step));
        bank.verify(Rs2Bank::walkToBankAndUseBank, never());
    }
}
