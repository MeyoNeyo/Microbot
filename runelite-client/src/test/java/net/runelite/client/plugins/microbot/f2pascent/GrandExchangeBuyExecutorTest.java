package net.runelite.client.plugins.microbot.f2pascent;

import static org.junit.Assert.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.plugins.microbot.util.Global;
import net.runelite.client.plugins.microbot.util.bank.Rs2Bank;
import net.runelite.client.plugins.microbot.util.equipment.Rs2Equipment;
import net.runelite.client.plugins.microbot.util.grandexchange.Rs2GrandExchange;
import net.runelite.client.plugins.microbot.util.grandexchange.models.WikiPrice;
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
    /** Item id to quantity of the offers in the slots. */
    private final Map<Integer, Integer> offers = new HashMap<>();
    /** Whether a placed offer fills at once. */
    private boolean sellers = true;
    private MockedStatic<Rs2GrandExchange> ge;
    private MockedStatic<Rs2Inventory> inventory;
    private MockedStatic<Rs2Equipment> equipment;
    private MockedStatic<Rs2Player> player;
    private MockedStatic<Rs2Walker> walker;
    private MockedStatic<Global> global;
    private MockedStatic<Rs2Bank> bank;

    private final GrandExchangeBuyExecutor executor = new GrandExchangeBuyExecutor(List.of(
            new GrandExchangeBuyExecutor.Purchase(ItemID.RED_BEAD, "Red bead", 1, 1000),
            new GrandExchangeBuyExecutor.Purchase(ItemID.YELLOW_BEAD, "Yellow bead", 1, 1000),
            new GrandExchangeBuyExecutor.Purchase(ItemID.IRON_BAR, "Iron bar", 2, 400)), () -> now, () -> Set.copyOf(offers.keySet()));

    @Before
    public void setUp() {
        ge = Mockito.mockStatic(Rs2GrandExchange.class);
        ge.when(Rs2GrandExchange::isOpen).thenAnswer(i -> open);
        ge.when(Rs2GrandExchange::openExchange).thenAnswer(i -> open = true);
        ge.when(Rs2GrandExchange::hasBoughtOffer).thenAnswer(i -> sellers && !offers.isEmpty());
        ge.when(() -> Rs2GrandExchange.buyItem(anyString(), anyInt(), anyInt())).thenAnswer(i -> {
            offers.put(IDS.get(i.<String>getArgument(0)), i.getArgument(2));
            return true;
        });
        ge.when(Rs2GrandExchange::collectAllToInventory).thenAnswer(i -> {
            offers.forEach((id, quantity) -> carried.merge(id, quantity, Integer::sum));
            offers.clear();
            return true;
        });
        bank = Mockito.mockStatic(Rs2Bank.class);
        bank.when(Rs2Bank::getBankLiveEpoch).thenReturn(1);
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
        bank.close();
        walker.close();
        player.close();
        inventory.close();
        equipment.close();
        ge.close();
    }

    /** The bars come as a note, which The Knight's Sword cannot use. */
    @Test
    public void notesAreBanked() {
        carried.put(ItemID.RED_BEAD, 1);
        carried.put(ItemID.YELLOW_BEAD, 1);
        int[] notes = {2};
        boolean[] bankOpen = new boolean[1];
        inventory.when(() -> Rs2Inventory.itemQuantity(ItemID.Cert.IRON_BAR)).thenAnswer(i -> notes[0]);
        bank.when(Rs2Bank::isOpen).thenAnswer(i -> bankOpen[0]);
        bank.when(Rs2Bank::walkToBankAndUseBank).thenAnswer(i -> bankOpen[0] = true);
        bank.when(() -> Rs2Bank.depositAll(ItemID.Cert.IRON_BAR)).thenAnswer(i -> {
            notes[0] = 0;
            carried.put(ItemID.IRON_BAR, 2); // stands for the bank's two: the reader counts those
            return true;
        });

        assertEquals(StepExecutor.Result.DONE, run(10));
        bank.verify(() -> Rs2Bank.depositAll(ItemID.Cert.IRON_BAR));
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

    /** Run 2026-12-25T00-40-20: the bank remembered from the last run missed the planks bought in it. */
    @Test
    public void nothingIsBoughtOnARememberedBankAlone() {
        int[] epoch = new int[1];
        bank.when(Rs2Bank::getBankLiveEpoch).thenAnswer(i -> epoch[0]);
        bank.when(Rs2Bank::walkToBankAndUseBank).thenAnswer(i -> {
            epoch[0] = 1;
            IDS.values().forEach(id -> carried.put(id, 2)); // stands for what the real bank holds
            return true;
        });

        assertEquals(StepExecutor.Result.DONE, run(10));

        bank.verify(Rs2Bank::walkToBankAndUseBank, times(1));
        ge.verify(() -> Rs2GrandExchange.buyItem(anyString(), anyInt(), anyInt()), never());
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
        offers.put(ItemID.RED_BEAD, 1);
        sellers = false;

        run(10);

        ge.verify(() -> Rs2GrandExchange.buyItem(eq("Red bead"), anyInt(), anyInt()), never());
    }

    @Test
    public void anOfferNoOneFillsEndsTheStepAfterThePatience() {
        sellers = false;

        assertEquals(StepExecutor.Result.FAILED, run(2000));

        ge.verify(() -> Rs2GrandExchange.buyItem(anyString(), anyInt(), anyInt()), times(3));
    }

    /** The user's wish of 2026-12-25: every item is on offer before any is waited for, a little above the live price. */
    @Test
    public void allOffersArePlacedAtOnceJustAboveTheLivePrice() {
        sellers = false;
        ge.when(() -> Rs2GrandExchange.getRealTimePrices(ItemID.RED_BEAD)).thenReturn(new WikiPrice(420, 376, 0));
        ge.when(() -> Rs2GrandExchange.getRealTimePrices(ItemID.IRON_BAR)).thenReturn(new WikiPrice(399, 390, 0));

        run(4);

        assertEquals(Set.of(ItemID.RED_BEAD, ItemID.YELLOW_BEAD, ItemID.IRON_BAR), offers.keySet());
        ge.verify(() -> Rs2GrandExchange.buyItem("Red bead", 441, 1));
        ge.verify(() -> Rs2GrandExchange.buyItem("Yellow bead", 1000, 1));
        ge.verify(() -> Rs2GrandExchange.buyItem("Iron bar", 400, 2));
    }
}
