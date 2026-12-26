package net.runelite.client.plugins.microbot.f2pascent;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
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

public class KitFetcherTest {
    private final AccountState account = AccountState.builder().build();
    private final Step smelt = F2pRoute.build().stream().filter(s -> s.getId().equals(F2pRoute.SMELT_BRONZE_BAR))
            .findFirst().orElseThrow();
    private final Step noKit = new Step("no-kit", "No kit", Step.Kind.GATHER, Requirements.bankKnown(), List.of());
    private final KitFetcher kit = new KitFetcher();

    private final Map<Integer, Integer> carried = new HashMap<>();
    private final Map<Integer, Integer> banked = new HashMap<>();
    private boolean bankOpen;
    private boolean bankReachable = true;
    private MockedStatic<Rs2Inventory> inventory;
    private MockedStatic<Rs2Bank> bank;
    private MockedStatic<Global> global;

    @Before
    public void setUp() {
        inventory = Mockito.mockStatic(Rs2Inventory.class);
        inventory.when(() -> Rs2Inventory.count(anyInt())).thenAnswer(i -> carried.getOrDefault(i.<Integer>getArgument(0), 0));
        // As the real one: a stack counts as one item.
        inventory.when(() -> Rs2Inventory.itemQuantity(anyInt())).thenAnswer(i -> carried.getOrDefault(i.<Integer>getArgument(0), 0));
        inventory.when(() -> Rs2Inventory.count(ItemID.NAILS)).thenAnswer(i -> carried.containsKey(ItemID.NAILS) ? 1 : 0);
        inventory.when(() -> Rs2Inventory.count(ItemID.COINS)).thenAnswer(i -> carried.containsKey(ItemID.COINS) ? 1 : 0);
        bank = Mockito.mockStatic(Rs2Bank.class);
        bank.when(() -> Rs2Bank.count(anyInt())).thenAnswer(i -> banked.getOrDefault(i.<Integer>getArgument(0), 0));
        bank.when(Rs2Bank::isOpen).thenAnswer(i -> bankOpen);
        bank.when(Rs2Bank::walkToBankAndUseBank).thenAnswer(i -> bankOpen = bankReachable);
        bank.when(Rs2Bank::closeBank).thenAnswer(i -> {
            bankOpen = false;
            return true;
        });
        bank.when(() -> Rs2Bank.withdrawX(anyInt(), anyInt())).thenAnswer(i -> {
            int id = i.getArgument(0);
            int amount = i.getArgument(1);
            carried.merge(id, amount, Integer::sum);
            banked.merge(id, -amount, Integer::sum);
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

    private void fetchWhileDue(Step step) {
        for (int tick = 0; tick < 20 && kit.due(step, account); tick++) {
            kit.make(step, account);
        }
    }

    @Test
    public void takesTheKitOutOfTheBankAndClosesIt() {
        banked.put(ItemID.COPPER_ORE, 5);
        banked.put(ItemID.TIN_ORE, 1);

        assertTrue(kit.due(smelt, account));
        fetchWhileDue(smelt);

        assertEquals(1, (int) carried.get(ItemID.COPPER_ORE));
        assertEquals(1, (int) carried.get(ItemID.TIN_ORE));
        assertEquals(4, (int) banked.get(ItemID.COPPER_ORE));
        assertFalse(bankOpen);
    }

    /** Run of 2026-12-24: broke after a death, with the price of the helmet in the bank. */
    @Test
    public void aStepThatPaysTakesAllCoinsOutOfTheBank() {
        Step helmet = F2pRoute.build().stream().filter(s -> s.getId().equals(F2pRoute.BUY_MED_HELM)).findFirst().orElseThrow();
        carried.put(ItemID.COINS, 3);
        banked.put(ItemID.COINS, 25);

        fetchWhileDue(helmet);

        assertEquals(28, (int) carried.get(ItemID.COINS));
        assertFalse(bankOpen);
        assertFalse(kit.due(helmet, account));
    }

    @Test
    public void aKitAlreadyCarriedOrNotInTheBankFetchesNothing() {
        carried.put(ItemID.COPPER_ORE, 1);

        assertFalse(kit.due(smelt, account));
        assertFalse(kit.due(noKit, account));
    }

    @Test
    public void anUnreachableBankIsGivenUpOnForThatStep() {
        banked.put(ItemID.COPPER_ORE, 5);
        bankReachable = false;

        fetchWhileDue(smelt);

        assertFalse(kit.due(smelt, account));
        assertFalse(carried.containsKey(ItemID.COPPER_ORE));
    }

    /** Verifier finding 2026-12-21: a full inventory kept the fetcher due forever. */
    @Test
    public void aFullInventoryIsGivenUpOnInsteadOfHoldingTheStepForever() {
        banked.put(ItemID.COPPER_ORE, 5);
        inventory.when(Rs2Inventory::isFull).thenReturn(true);

        fetchWhileDue(smelt);

        assertFalse(kit.due(smelt, account));
        assertFalse(bankOpen);
    }

    /** Prince Ali uses 3 of the 4 beers: a helper restart must not send the player back for the fourth. */
    @Test
    public void aQuestsKitIsNotFetchedAgainOnceTheQuestUsesItUp() {
        Step princeAli = F2pRoute.build().stream()
                .filter(s -> s.getId().equals(F2pRoute.questId(net.runelite.api.Quest.PRINCE_ALI_RESCUE)))
                .findFirst().orElseThrow();
        banked.put(ItemID.BEER, 4);
        fetchWhileDue(princeAli);
        assertEquals(3, (int) carried.get(ItemID.BEER));

        carried.put(ItemID.BEER, 0);

        assertFalse(kit.due(princeAli, account));
    }

    /** Run of 2026-12-26: Burntof's ale costs 3 coins, all coins sat in the bank and the barmaid was asked forever. */
    @Test
    public void belowIceMountainTakesTheCoinsForTheAleAlong() {
        Step quest = F2pRoute.build().stream()
                .filter(s -> s.getId().equals(F2pRoute.questId(net.runelite.api.Quest.BELOW_ICE_MOUNTAIN)))
                .findFirst().orElseThrow();
        carried.put(ItemID.COINS, 1);
        banked.put(ItemID.COINS, 250);

        fetchWhileDue(quest);

        assertEquals(3, (int) carried.get(ItemID.COINS));
        assertFalse(bankOpen);

        carried.remove(ItemID.COINS);

        assertFalse(kit.due(quest, account));
    }

    /** Steel nails stack: 90 of them are one inventory slot. */
    @Test
    public void aStackIsCountedByItsQuantity() {
        Step quest = F2pRoute.build().stream()
                .filter(s -> s.getId().equals(F2pRoute.questId(net.runelite.api.Quest.DRAGON_SLAYER_I)))
                .findFirst().orElseThrow();
        carried.put(ItemID.NAILS, 30);
        banked.put(ItemID.NAILS, 200);

        fetchWhileDue(quest);

        assertEquals(F2pRoute.STEEL_NAILS, (int) carried.get(ItemID.NAILS));
        assertFalse(bankOpen);
    }
}
