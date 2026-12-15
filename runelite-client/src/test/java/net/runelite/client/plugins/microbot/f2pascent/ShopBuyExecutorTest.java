package net.runelite.client.plugins.microbot.f2pascent;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.junit.Assert.assertEquals;

import java.util.List;
import java.util.function.BooleanSupplier;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.plugins.microbot.util.Global;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import net.runelite.client.plugins.microbot.util.inventory.Rs2ItemModel;
import net.runelite.client.plugins.microbot.util.shop.Rs2Shop;
import net.runelite.client.plugins.microbot.util.walker.Rs2Walker;
import net.runelite.client.plugins.microbot.util.walker.WalkerState;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

public class ShopBuyExecutorTest {
    private final Step step = F2pRoute.build().stream()
            .filter(s -> s.getId().equals(F2pRoute.BUY_SPADE)).findFirst().orElseThrow();
    private final ShopBuyExecutor executor =
            new ShopBuyExecutor(F2pRoute.LUMBRIDGE_GENERAL_STORE, "Shop keeper", ItemID.SPADE, "spade");

    private boolean shopOpen;
    private boolean hasSpade;
    private MockedStatic<Rs2Shop> shop;
    private MockedStatic<Rs2Walker> walker;
    private MockedStatic<Rs2Inventory> inventory;
    private MockedStatic<Global> global;

    private static Rs2ItemModel shopItem(int id, int quantity) {
        Rs2ItemModel item = Mockito.mock(Rs2ItemModel.class);
        Mockito.when(item.getId()).thenReturn(id);
        Mockito.when(item.getQuantity()).thenReturn(quantity);
        return item;
    }

    @Before
    public void setUp() {
        Rs2Shop.shopItems = List.of(shopItem(ItemID.SPADE, 5));
        shop = Mockito.mockStatic(Rs2Shop.class);
        shop.when(Rs2Shop::isOpen).thenAnswer(i -> shopOpen);
        shop.when(Rs2Shop::closeShop).thenAnswer(i -> {
            shopOpen = false;
            return null;
        });
        shop.when(() -> Rs2Shop.openShop(anyString())).thenAnswer(i -> {
            shopOpen = true;
            return true;
        });
        shop.when(() -> Rs2Shop.buyItem(eq(ItemID.SPADE), eq("1"))).thenAnswer(i -> {
            hasSpade = true;
            return true;
        });
        walker = Mockito.mockStatic(Rs2Walker.class);
        walker.when(() -> Rs2Walker.walkStep(any(WorldPoint.class), anyInt())).thenReturn(WalkerState.ARRIVED);
        inventory = Mockito.mockStatic(Rs2Inventory.class);
        inventory.when(() -> Rs2Inventory.count(ItemID.SPADE)).thenAnswer(i -> hasSpade ? 1 : 0);
        global = Mockito.mockStatic(Global.class);
        // One look at the condition stands in for waiting it out.
        global.when(() -> Global.sleepUntil(any(BooleanSupplier.class), anyInt()))
                .thenAnswer(i -> i.<BooleanSupplier>getArgument(0).getAsBoolean());
    }

    @After
    public void tearDown() {
        Rs2Shop.shopItems = new java.util.ArrayList<>();
        global.close();
        inventory.close();
        walker.close();
        shop.close();
    }

    @Test
    public void walksWhileTheWalkerIsMovingAndDoesNotOpenTheShopYet() {
        walker.when(() -> Rs2Walker.walkStep(any(WorldPoint.class), anyInt())).thenReturn(WalkerState.MOVING);

        assertEquals(StepExecutor.Result.WORKING, executor.execute(step));

        assertEquals("Walking to the shop for a spade", executor.status());
        shop.verify(() -> Rs2Shop.openShop(anyString()), never());
    }

    @Test
    public void opensTheShopBuysAndIsDoneOnceTheSpadeIsSeen() {
        assertEquals(StepExecutor.Result.WORKING, executor.execute(step));
        assertEquals("Shop opened", executor.status());
        assertEquals(StepExecutor.Result.WORKING, executor.execute(step));
        assertEquals(StepExecutor.Result.DONE, executor.execute(step));

        shop.verify(Rs2Shop::closeShop);
    }

    @Test
    public void buyThatNeverShowsUpFailsAfterThreeAttempts() {
        shopOpen = true;
        shop.when(() -> Rs2Shop.buyItem(anyInt(), anyString())).thenReturn(true);

        assertEquals(StepExecutor.Result.WORKING, executor.execute(step));
        assertEquals(StepExecutor.Result.WORKING, executor.execute(step));
        assertEquals(StepExecutor.Result.FAILED, executor.execute(step));
        assertEquals("Could not buy a spade (out of stock or coins?) (3/3)", executor.status());
    }

    @Test
    public void closesAnOpenShopThatDoesNotSellTheItemInsteadOfBuyingThere() {
        shopOpen = true;
        Rs2Shop.shopItems = List.of(shopItem(ItemID.POT_EMPTY, 5));

        assertEquals(StepExecutor.Result.WORKING, executor.execute(step));

        assertEquals("Closed a shop that does not sell a spade", executor.status());
        shop.verify(() -> Rs2Shop.buyItem(anyInt(), anyString()), never());
        shop.verify(Rs2Shop::closeShop);
    }

    @Test
    public void keepsClosingTheWrongShopOnlyUpToTheFailureLimit() {
        Rs2Shop.shopItems = List.of(shopItem(ItemID.POT_EMPTY, 5));

        for (int i = 1; i < ShopBuyExecutor.MAX_FAILED_ATTEMPTS * 3; i++) {
            if (executor.execute(step) == StepExecutor.Result.FAILED) {
                assertEquals("Closed a shop that does not sell a spade (3/3)", executor.status());
                return;
            }
        }
        throw new AssertionError("opening and closing a shop without the item never failed");
    }

    @Test
    public void soldOutItemFailsWithAnOutOfStockReason() {
        shopOpen = true;
        Rs2Shop.shopItems = List.of(shopItem(ItemID.SPADE, 0));

        executor.execute(step);
        executor.execute(step);

        assertEquals(StepExecutor.Result.FAILED, executor.execute(step));
        assertEquals("The shop is out of spade (3/3)", executor.status());
        shop.verify(() -> Rs2Shop.buyItem(anyInt(), anyString()), never());
    }

    @Test
    public void unreachableShopFailsAfterThreeAttempts() {
        walker.when(() -> Rs2Walker.walkStep(any(WorldPoint.class), anyInt())).thenReturn(WalkerState.UNREACHABLE);

        executor.execute(step);
        executor.execute(step);

        assertEquals(StepExecutor.Result.FAILED, executor.execute(step));
        assertEquals("No route to the shop (UNREACHABLE) (3/3)", executor.status());
    }
}
