package net.runelite.client.plugins.microbot.f2pascent;

import static org.junit.Assert.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.plugins.microbot.util.Global;
import net.runelite.client.plugins.microbot.util.bank.Rs2Bank;
import net.runelite.client.plugins.microbot.util.grandexchange.Rs2GrandExchange;
import net.runelite.client.plugins.microbot.util.grandexchange.models.WikiPrice;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

public class GrandExchangeSellExecutorTest {
    private static final Map<String, Integer> IDS = Map.of("Uncut ruby", ItemID.UNCUT_RUBY, "Gold bar", ItemID.GOLD_BAR);
    private final Step step = new Step(F2pRoute.SELL_BONES, "Sell", Step.Kind.GATHER,
            Requirements.sold(Set.of(ItemID.UNCUT_RUBY)), List.of());
    private final Map<Integer, Integer> carried = new HashMap<>(Map.of(ItemID.UNCUT_RUBY, 1, ItemID.GOLD_BAR, 1));
    private final Map<Integer, Integer> offers = new HashMap<>();
    private long now;
    private boolean buyers = true;
    private MockedStatic<Rs2GrandExchange> ge;
    private MockedStatic<Rs2Inventory> inventory;
    private MockedStatic<Global> global;
    private MockedStatic<Rs2Bank> bank;
    private boolean bankOpen;
    private int bankedRubies;
    private final GrandExchangeSellExecutor executor = new GrandExchangeSellExecutor(
            Map.of(ItemID.UNCUT_RUBY, "Uncut ruby", ItemID.GOLD_BAR, "Gold bar"), () -> now, () -> Set.copyOf(offers.keySet()));

    @Before
    public void setUp() {
        ge = Mockito.mockStatic(Rs2GrandExchange.class);
        ge.when(Rs2GrandExchange::isOpen).thenReturn(true);
        ge.when(() -> Rs2GrandExchange.getRealTimePrices(anyInt())).thenReturn(new WikiPrice(1000, 900, 0));
        ge.when(Rs2GrandExchange::hasSoldOffer).thenAnswer(i -> buyers && !offers.isEmpty());
        ge.when(() -> Rs2GrandExchange.sellItem(anyString(), anyInt(), anyInt())).thenAnswer(i -> {
            int id = IDS.get(i.<String>getArgument(0));
            carried.remove(id);
            offers.put(id, i.getArgument(2));
            return true;
        });
        ge.when(Rs2GrandExchange::collectAllToInventory).thenAnswer(i -> {
            offers.values().forEach(price -> carried.merge(ItemID.COINS, price, Integer::sum));
            offers.clear();
            return true;
        });
        inventory = Mockito.mockStatic(Rs2Inventory.class);
        inventory.when(() -> Rs2Inventory.count(anyInt())).thenAnswer(i -> carried.getOrDefault(i.<Integer>getArgument(0), 0));
        inventory.when(() -> Rs2Inventory.itemQuantity(anyInt())).thenAnswer(i -> carried.getOrDefault(i.<Integer>getArgument(0), 0));
        bank = Mockito.mockStatic(Rs2Bank.class);
        bank.when(Rs2Bank::isOpen).thenAnswer(i -> bankOpen);
        bank.when(Rs2Bank::walkToBankAndUseBank).thenAnswer(i -> bankOpen = true);
        bank.when(Rs2Bank::closeBank).thenAnswer(i -> !(bankOpen = false));
        bank.when(() -> Rs2Bank.count(ItemID.UNCUT_RUBY)).thenAnswer(i -> bankedRubies);
        bank.when(() -> Rs2Bank.withdrawAll(ItemID.UNCUT_RUBY)).thenAnswer(i -> {
            carried.put(ItemID.UNCUT_RUBY, bankedRubies);
            bankedRubies = 0;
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
        ge.close();
    }

    private StepExecutor.Result run(int maxTicks) {
        StepExecutor.Result result = StepExecutor.Result.WORKING;
        for (int tick = 0; tick < maxTicks && result == StepExecutor.Result.WORKING; tick++) {
            result = executor.execute(step);
            now += 600;
        }
        return result;
    }

    @Test
    public void everythingIsSoldJustBelowTheLivePriceAndTheCoinsCollected() {
        assertEquals(StepExecutor.Result.DONE, run(20));

        assertEquals(Map.of(ItemID.COINS, 2 * 855), carried);
    }

    @Test
    public void theBankedLoadIsOfferedAfterTheCarriedOne() {
        bankedRubies = 5;

        assertEquals(StepExecutor.Result.DONE, run(20));

        ge.verify(() -> Rs2GrandExchange.sellItem("Uncut ruby", 1, 855));
        ge.verify(() -> Rs2GrandExchange.sellItem("Uncut ruby", 5, 855));
        assertEquals(0, bankedRubies);
    }

    /** Five loads of one item: read as one id, but each takes a slot. */
    @Test
    public void noMoreOffersThanSlotsAreOpen() {
        buyers = false;
        bank.when(() -> Rs2Bank.withdrawAll(ItemID.UNCUT_RUBY)).thenAnswer(i -> {
            carried.put(ItemID.UNCUT_RUBY, 28); // the bank never runs out
            return true;
        });
        bankedRubies = 1;

        run(60);

        ge.verify(() -> Rs2GrandExchange.sellItem(anyString(), anyInt(), anyInt()), Mockito.times(3));
    }

    @Test
    public void whatNobodyBuysEndsTheStepAfterThePatience() {
        buyers = false;

        assertEquals(StepExecutor.Result.FAILED, run(2000));
    }

    @Test
    public void nothingIsSoldWithoutALivePrice() {
        ge.when(() -> Rs2GrandExchange.getRealTimePrices(anyInt())).thenReturn(null);

        assertEquals(StepExecutor.Result.FAILED, run(20));
        ge.verify(() -> Rs2GrandExchange.sellItem(anyString(), anyInt(), anyInt()), Mockito.never());
    }
}
