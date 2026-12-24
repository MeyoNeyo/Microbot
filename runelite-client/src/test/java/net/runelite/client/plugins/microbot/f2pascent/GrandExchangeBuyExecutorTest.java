package net.runelite.client.plugins.microbot.f2pascent;

import static org.junit.Assert.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.plugins.microbot.util.Global;
import net.runelite.client.plugins.microbot.util.equipment.Rs2Equipment;
import net.runelite.client.plugins.microbot.util.grandexchange.Rs2GrandExchange;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import net.runelite.client.plugins.microbot.util.player.Rs2Player;
import net.runelite.client.plugins.microbot.util.walker.Rs2Walker;
import net.runelite.client.plugins.microbot.util.walker.WalkerState;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

public class GrandExchangeBuyExecutorTest {
    private static final Map<String, Integer> IDS = Map.of("Red bead", ItemID.RED_BEAD, "Yellow bead",
            ItemID.YELLOW_BEAD, "Iron bar", ItemID.IRON_BAR);
    private final Step step = new Step(F2pRoute.BUY_BEADS, "Beads", Step.Kind.GATHER,
            Requirements.itemOwned(ItemID.RED_BEAD, 1, "Red bead"), List.of());

    private final Map<Integer, Integer> carried = new HashMap<>();
    private long now;
    private boolean open;
    /** Item id of the offer in a slot; 0 for none. */
    private int offer;
    private int offerQuantity;
    private boolean bought;
    /** Whether a placed offer fills at once. */
    private boolean sellers = true;
    private MockedStatic<Rs2GrandExchange> ge;
    private MockedStatic<Rs2Inventory> inventory;
    private MockedStatic<Rs2Equipment> equipment;
    private MockedStatic<Rs2Player> player;
    private MockedStatic<Rs2Walker> walker;
    private MockedStatic<Global> global;

    private final GrandExchangeBuyExecutor executor = new GrandExchangeBuyExecutor(List.of(
            new GrandExchangeBuyExecutor.Purchase(ItemID.RED_BEAD, "Red bead", 1, 1000),
            new GrandExchangeBuyExecutor.Purchase(ItemID.YELLOW_BEAD, "Yellow bead", 1, 1000),
            new GrandExchangeBuyExecutor.Purchase(ItemID.IRON_BAR, "Iron bar", 2, 400)), () -> now);

    @Before
    public void setUp() {
        ge = Mockito.mockStatic(Rs2GrandExchange.class);
        ge.when(Rs2GrandExchange::isOpen).thenAnswer(i -> open);
        ge.when(Rs2GrandExchange::openExchange).thenAnswer(i -> open = true);
        ge.when(Rs2GrandExchange::isAllSlotsEmpty).thenAnswer(i -> offer == 0);
        ge.when(Rs2GrandExchange::hasBoughtOffer).thenAnswer(i -> bought);
        ge.when(() -> Rs2GrandExchange.buyItem(anyString(), anyInt(), anyInt())).thenAnswer(i -> {
            offer = IDS.get(i.<String>getArgument(0));
            offerQuantity = i.<Integer>getArgument(2);
            bought = sellers;
            return true;
        });
        ge.when(Rs2GrandExchange::collectAllToInventory).thenAnswer(i -> {
            carried.merge(offer, offerQuantity, Integer::sum);
            offer = 0;
            bought = false;
            return true;
        });
        equipment = Mockito.mockStatic(Rs2Equipment.class);
        inventory = Mockito.mockStatic(Rs2Inventory.class);
        inventory.when(() -> Rs2Inventory.count(anyInt())).thenAnswer(i -> carried.getOrDefault(i.<Integer>getArgument(0), 0));
        player = Mockito.mockStatic(Rs2Player.class);
        player.when(Rs2Player::getWorldLocation).thenReturn(GrandExchangeBuyExecutor.GRAND_EXCHANGE);
        walker = Mockito.mockStatic(Rs2Walker.class);
        walker.when(() -> Rs2Walker.walkStep(any(WorldPoint.class), anyInt())).thenReturn(WalkerState.ARRIVED);
        global = Mockito.mockStatic(Global.class);
        global.when(() -> Global.sleepUntil(any(BooleanSupplier.class), anyInt()))
                .thenAnswer(i -> i.<BooleanSupplier>getArgument(0).getAsBoolean());
    }

    @After
    public void tearDown() {
        global.close();
        walker.close();
        player.close();
        inventory.close();
        equipment.close();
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
    public void buysAndCollectsEachItemOnce() {
        assertEquals(StepExecutor.Result.DONE, run(30));

        assertEquals(Map.of(ItemID.RED_BEAD, 1, ItemID.YELLOW_BEAD, 1, ItemID.IRON_BAR, 2), carried);
        ge.verify(() -> Rs2GrandExchange.buyItem("Red bead", 1000, 1), times(1));
        ge.verify(() -> Rs2GrandExchange.buyItem("Yellow bead", 1000, 1), times(1));
        ge.verify(() -> Rs2GrandExchange.buyItem("Iron bar", 400, 2), times(1));
    }

    @Test
    public void onlyTheMissingPartOfAnItemIsBought() {
        carried.put(ItemID.RED_BEAD, 1);
        carried.put(ItemID.YELLOW_BEAD, 1);
        carried.put(ItemID.IRON_BAR, 1);

        assertEquals(StepExecutor.Result.DONE, run(30));

        ge.verify(() -> Rs2GrandExchange.buyItem("Iron bar", 400, 1), times(1));
        assertEquals(2, (int) carried.get(ItemID.IRON_BAR));
    }

    @Test
    public void anOfferStillOpenAfterARestartIsWaitedOnNotDoubled() {
        open = true;
        offer = ItemID.RED_BEAD;
        sellers = false;

        executor.execute(step);
        executor.execute(step);

        ge.verify(() -> Rs2GrandExchange.buyItem(anyString(), anyInt(), anyInt()), never());
    }

    @Test
    public void anOfferNoOneFillsEndsTheStepAfterThePatience() {
        sellers = false;

        assertEquals(StepExecutor.Result.FAILED, run(2000));

        ge.verify(() -> Rs2GrandExchange.buyItem(anyString(), anyInt(), anyInt()), times(1));
    }
}
