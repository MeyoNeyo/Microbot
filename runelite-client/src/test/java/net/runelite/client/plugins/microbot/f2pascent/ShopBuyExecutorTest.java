package net.runelite.client.plugins.microbot.f2pascent;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.junit.Assert.assertEquals;

import java.util.function.BooleanSupplier;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.plugins.microbot.util.Global;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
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

    @Before
    public void setUp() {
        shop = Mockito.mockStatic(Rs2Shop.class);
        shop.when(Rs2Shop::isOpen).thenAnswer(i -> shopOpen);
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
    public void unreachableShopFailsAfterThreeAttempts() {
        walker.when(() -> Rs2Walker.walkStep(any(WorldPoint.class), anyInt())).thenReturn(WalkerState.UNREACHABLE);

        executor.execute(step);
        executor.execute(step);

        assertEquals(StepExecutor.Result.FAILED, executor.execute(step));
        assertEquals("No route to the shop (UNREACHABLE) (3/3)", executor.status());
    }
}
