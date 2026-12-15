package net.runelite.client.plugins.microbot.f2pascent;

import static org.junit.Assert.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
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

public class BankItemsExecutorTest {
    private final Step step = new Step(F2pRoute.BANK_FOR_CLAY, "Bank", Step.Kind.GATHER,
            Requirements.itemCarried(ItemID.BRONZE_PICKAXE, "Bronze pickaxe"), List.of());
    private final BankItemsExecutor executor = new BankItemsExecutor(Set.of(ItemID.ONION, ItemID.POT_FLOUR),
            Map.of(ItemID.BRONZE_PICKAXE, 1), "ledger banked");

    private final Map<Integer, Integer> inventory = new HashMap<>();
    private final Map<Integer, Integer> bank = new HashMap<>();
    private boolean open;
    private MockedStatic<Rs2Inventory> rs2Inventory;
    private MockedStatic<Rs2Bank> rs2Bank;
    private MockedStatic<Global> global;

    @Before
    public void setUp() {
        inventory.put(ItemID.ONION, 5);
        inventory.put(ItemID.POT_FLOUR, 3);
        inventory.put(ItemID.SPADE, 1); // a quest tool: stays carried
        bank.put(ItemID.BRONZE_PICKAXE, 1);
        rs2Inventory = Mockito.mockStatic(Rs2Inventory.class);
        rs2Inventory.when(() -> Rs2Inventory.count(anyInt())).thenAnswer(i -> inventory.getOrDefault(i.<Integer>getArgument(0), 0));
        rs2Inventory.when(() -> Rs2Inventory.hasItem(anyInt())).thenAnswer(i -> inventory.getOrDefault(i.<Integer>getArgument(0), 0) > 0);
        rs2Bank = Mockito.mockStatic(Rs2Bank.class);
        rs2Bank.when(Rs2Bank::isOpen).thenAnswer(i -> open);
        rs2Bank.when(Rs2Bank::walkToBankAndUseBank).thenAnswer(i -> open = true);
        rs2Bank.when(Rs2Bank::closeBank).thenAnswer(i -> {
            open = false;
            return true;
        });
        rs2Bank.when(() -> Rs2Bank.count(anyInt())).thenAnswer(i -> bank.getOrDefault(i.<Integer>getArgument(0), 0));
        rs2Bank.when(() -> Rs2Bank.depositAll(anyInt())).thenAnswer(i -> {
            Integer id = i.getArgument(0);
            bank.merge(id, inventory.remove(id), Integer::sum);
            return true;
        });
        rs2Bank.when(() -> Rs2Bank.withdrawX(anyInt(), anyInt())).thenAnswer(i -> {
            Integer id = i.getArgument(0);
            int amount = i.getArgument(1);
            bank.merge(id, -amount, Integer::sum);
            inventory.merge(id, amount, Integer::sum);
            return true;
        });
        global = Mockito.mockStatic(Global.class);
        global.when(() -> Global.sleepUntil(any(BooleanSupplier.class), anyInt()))
                .thenAnswer(i -> i.<BooleanSupplier>getArgument(0).getAsBoolean());
    }

    @After
    public void tearDown() {
        global.close();
        rs2Bank.close();
        rs2Inventory.close();
    }

    private StepExecutor.Result runToEnd() {
        StepExecutor.Result result = StepExecutor.Result.WORKING;
        for (int call = 0; call < 10 && result == StepExecutor.Result.WORKING; call++) {
            result = executor.execute(step);
        }
        return result;
    }

    @Test
    public void banksTheNamedItemsTakesThePickaxeAndKeepsTheRest() {
        assertEquals(StepExecutor.Result.DONE, runToEnd());

        assertEquals(Map.of(ItemID.SPADE, 1, ItemID.BRONZE_PICKAXE, 1), inventory);
        assertEquals(5, (int) bank.get(ItemID.ONION));
        assertEquals(false, open);
    }

    @Test
    public void aPickaxeMissingFromTheBankFailsAtOnce() {
        bank.remove(ItemID.BRONZE_PICKAXE);

        assertEquals(StepExecutor.Result.FAILED, runToEnd());
        assertEquals("Not enough of item " + ItemID.BRONZE_PICKAXE + " in the bank for: ledger banked", executor.status());
        assertEquals(false, open);
    }

    @Test
    public void aBankThatCannotBeReachedFailsAfterThreeTries() {
        rs2Bank.when(Rs2Bank::walkToBankAndUseBank).thenReturn(false);
        open = false; // stubbing ran the earlier answer once

        assertEquals(StepExecutor.Result.FAILED, runToEnd());
        assertEquals("Could not reach or open the nearest bank (3/3)", executor.status());
    }
}
