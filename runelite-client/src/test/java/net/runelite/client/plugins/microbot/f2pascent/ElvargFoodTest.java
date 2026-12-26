package net.runelite.client.plugins.microbot.f2pascent;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;

import java.util.HashMap;
import java.util.Map;
import java.util.function.BooleanSupplier;
import net.runelite.api.Quest;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.plugins.microbot.util.Global;
import net.runelite.client.plugins.microbot.util.bank.Rs2Bank;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

public class ElvargFoodTest {
    private final Map<Integer, Integer> inventory = new HashMap<>();
    private final Map<Integer, Integer> bank = new HashMap<>();
    private final AccountState account = AccountState.builder().build();
    private final Step quest = step(F2pRoute.questId(Quest.DRAGON_SLAYER_I));
    private int stage = 6;
    /** Everything carried but the lobsters: maps, planks, nails, hammer, coins, key. */
    private int otherSlots = 9;
    private int bought;
    private StepExecutor.Result result = StepExecutor.Result.WORKING;
    /** Hands over the missing lobsters as notes, as the exchange does. */
    private final ElvargFood food = new ElvargFood(quantity -> new StepExecutor() {
        @Override
        public Result execute(Step step) {
            bought++;
            if (result == Result.WORKING) {
                inventory.put(ItemID.Cert.LOBSTER, quantity - inventory.getOrDefault(ItemID.LOBSTER, 0));
            }
            return result;
        }

        @Override
        public String status() {
            return "offer";
        }
    }, () -> stage);
    private MockedStatic<Rs2Inventory> carried;
    private MockedStatic<Rs2Bank> banked;
    private MockedStatic<Global> global;
    private boolean bankOpen;

    @Before
    public void setUp() {
        inventory.putAll(Map.of(ItemID.LOBSTER, 3, ItemID.COINS, 9211, ItemID.MAPPART2, 1));
        carried = Mockito.mockStatic(Rs2Inventory.class);
        carried.when(() -> Rs2Inventory.itemQuantity(anyInt())).thenAnswer(i -> inventory.getOrDefault(i.<Integer>getArgument(0), 0));
        carried.when(Rs2Inventory::emptySlotCount).thenAnswer(i -> 28 - otherSlots - inventory.getOrDefault(ItemID.LOBSTER, 0));
        banked = Mockito.mockStatic(Rs2Bank.class);
        banked.when(Rs2Bank::isOpen).thenAnswer(i -> bankOpen);
        banked.when(Rs2Bank::closeBank).thenAnswer(i -> !(bankOpen = false));
        banked.when(Rs2Bank::walkToBankAndUseBank).thenAnswer(i -> bankOpen = true);
        banked.when(() -> Rs2Bank.count(anyInt())).thenAnswer(i -> bank.getOrDefault(i.<Integer>getArgument(0), 0));
        banked.when(() -> Rs2Bank.depositAll(ItemID.Cert.LOBSTER)).thenAnswer(i -> {
            bank.merge(ItemID.LOBSTER, inventory.remove(ItemID.Cert.LOBSTER), Integer::sum);
            return true;
        });
        banked.when(() -> Rs2Bank.withdrawX(anyInt(), anyInt())).thenAnswer(i -> {
            int amount = i.getArgument(1);
            bank.merge(ItemID.LOBSTER, -amount, Integer::sum);
            inventory.merge(ItemID.LOBSTER, amount, Integer::sum);
            return true;
        });
        global = Mockito.mockStatic(Global.class);
        global.when(() -> Global.sleepUntil(any(BooleanSupplier.class), anyInt()))
                .thenAnswer(i -> i.<BooleanSupplier>getArgument(0).getAsBoolean());
    }

    @After
    public void tearDown() {
        global.close();
        banked.close();
        carried.close();
    }

    private static Step step(String id) {
        return F2pRoute.build().stream().filter(s -> s.getId().equals(id)).findFirst().orElseThrow();
    }

    private void stockUp() {
        for (int tick = 0; tick < 20 && food.due(quest, account); tick++) {
            food.make(quest, account);
        }
        assertFalse("settled", food.due(quest, account));
        assertFalse(bankOpen);
    }

    /** The user's wish: twice the route's twenty, as many carried as fit and the rest in the bank as a reserve. */
    @Test
    public void theStockIsBoughtOnceCarriedAsFarAsItFitsAndTheRestBanked() {
        stockUp();

        assertEquals(40, F2pRoute.LOBSTERS);
        assertEquals(28 - otherSlots - ElvargFood.FREE_SLOTS, (int) inventory.get(ItemID.LOBSTER));
        assertEquals(40 - 16, (int) bank.get(ItemID.LOBSTER));
        assertEquals(1, bought);
    }

    /** The ship's planks, nails and hammer are gone by then: room for more, out of the bank. */
    @Test
    public void beforeTheVoyageTheInventoryIsFilledFromTheReserve() {
        inventory.put(ItemID.DRAGONMAP, 1);
        inventory.put(ItemID.LOBSTER, 12);
        bank.put(ItemID.LOBSTER, 24);
        otherSlots = 4;

        stockUp();

        assertEquals(21, (int) inventory.get(ItemID.LOBSTER));
        assertEquals(0, bought);
    }

    @Test
    public void itOnlyActsWhileElvargLivesAndWhatTheQuestCostsCanStillBePaid() {
        inventory.remove(ItemID.MAPPART2);
        assertFalse("Wormbrain goes first", food.due(quest, account));
        inventory.put(ItemID.MAPPART2, 1);
        assertTrue(food.due(quest, account));
        inventory.put(ItemID.LOBSTER, ElvargFood.FOR_THE_MAZE);
        assertFalse("enough for the maze", food.due(quest, account));
        inventory.put(ItemID.MAPPART1, 1);
        assertTrue("not enough for what comes after it", food.due(quest, account));
        inventory.put(ItemID.COINS, ElvargFood.BOAT + 500);
        assertFalse("the boat goes first", food.due(quest, account));
        inventory.put(ItemID.COINS, 9211);
        stage = 9;
        assertFalse("Elvarg is dead", food.due(quest, account));
    }

    @Test
    public void whenNobodySellsTheQuestGoesOn() {
        result = StepExecutor.Result.FAILED;
        food.make(quest, account);
        assertFalse(food.due(quest, account));
    }

    /** Before the bank trips of the kit, and never from inside the maze or on Crandor. */
    @Test
    public void itIsHeldBackWhereNoBankIs() {
        assertEquals(3, java.util.Arrays.stream(F2pAscentPlugin.preps(null, null)).filter(NearBanks.class::isInstance).count());
    }
}
