package net.runelite.client.plugins.microbot.f2pascent;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;

import java.util.List;
import java.util.function.BooleanSupplier;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.plugins.microbot.util.Global;
import net.runelite.client.plugins.microbot.util.bank.Rs2Bank;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

public class FarmLoadsExecutorTest {
    private final Step step = new Step(F2pRoute.FARM_BIG_BONES, "Farm", Step.Kind.GATHER, Requirements.bankKnown(), List.of());
    private final FarmLoadsExecutor executor = new FarmLoadsExecutor(F2pRoute.GIANT_FROGS, "Giant frog",
            ItemID.BIG_BONES, 52, "big bones", 2);
    private int carried = 28;
    private int banked;
    private boolean bankOpen;
    private MockedStatic<Rs2Inventory> inventory;
    private MockedStatic<Rs2Bank> bank;
    private MockedStatic<Global> global;

    @Before
    public void setUp() {
        inventory = Mockito.mockStatic(Rs2Inventory.class);
        inventory.when(() -> Rs2Inventory.count(ItemID.BIG_BONES)).thenAnswer(i -> carried);
        inventory.when(Rs2Inventory::isFull).thenAnswer(i -> carried == 28);
        bank = Mockito.mockStatic(Rs2Bank.class);
        bank.when(() -> Rs2Bank.count(ItemID.BIG_BONES)).thenAnswer(i -> banked);
        bank.when(Rs2Bank::isOpen).thenAnswer(i -> bankOpen);
        bank.when(Rs2Bank::walkToBankAndUseBank).thenAnswer(i -> bankOpen = true);
        bank.when(Rs2Bank::closeBank).thenAnswer(i -> !(bankOpen = false));
        bank.when(() -> Rs2Bank.depositAll(ItemID.BIG_BONES)).thenAnswer(i -> {
            banked += carried;
            carried = 0;
            return true;
        });
        global = Mockito.mockStatic(Global.class);
        global.when(() -> Global.sleepUntil(any(BooleanSupplier.class), anyInt()))
                .thenAnswer(i -> i.<BooleanSupplier>getArgument(0).getAsBoolean());
    }

    @After
    public void tearDown() {
        global.close();
        bank.close();
        inventory.close();
    }

    @Test
    public void theFirstFullInventoryIsBanked() {
        assertEquals(StepExecutor.Result.WORKING, executor.execute(step));
        assertEquals(StepExecutor.Result.WORKING, executor.execute(step));

        assertEquals(28, banked);
        assertEquals(0, carried);
    }

    /** The user's choice: at the frogs he fights until he dies. */
    @Test
    public void neverRests() {
        assertEquals(0, executor.restBelow());
        assertEquals(0, TrainMeleeExecutor.GIANT_FROGS.getRestBelow());
        assertEquals(PenExecutor.REST_BELOW_HITPOINTS, TrainMeleeExecutor.CHICKENS.getRestBelow());
    }

    @Test
    public void theLastLoadStaysCarried() {
        banked = 28;
        carried = 24;
        bankOpen = true;

        assertEquals(StepExecutor.Result.DONE, executor.execute(step));

        assertEquals(24, carried);
        assertFalse(bankOpen);
    }
}
