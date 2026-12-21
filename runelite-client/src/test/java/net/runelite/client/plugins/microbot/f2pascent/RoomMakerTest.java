package net.runelite.client.plugins.microbot.f2pascent;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.never;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.plugins.microbot.util.Global;
import net.runelite.client.plugins.microbot.util.bank.Rs2Bank;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import net.runelite.client.plugins.microbot.util.inventory.Rs2ItemModel;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

public class RoomMakerTest {
    /** A quest item outside the ledger, which must stay carried. */
    private static final int QUEST_ITEM = ItemID.CHEST_KEY;
    private final List<Step> route = F2pRoute.build();
    private final Step clay = route.stream().filter(s -> s.getId().equals(F2pRoute.GATHER_CLAY)).findFirst()
            .orElseThrow();
    private final RoomMaker room = new RoomMaker(route);

    /** Carried item id to count; every item takes one slot. */
    private final Map<Integer, Integer> carried = new HashMap<>();
    private int otherSlots;
    private final List<Integer> dropped = new java.util.ArrayList<>();
    private boolean bankOpen;
    private boolean bankReachable = true;
    private MockedStatic<Rs2Inventory> inventory;
    private MockedStatic<Rs2Bank> bank;
    private MockedStatic<Global> global;

    /** Items the game would call tradeable; everything else counts as a quest item. */
    private static final java.util.Set<Integer> TRADEABLE = java.util.Set.of(ItemID.COW_HIDE, ItemID.BURNT_CHICKEN,
            ItemID.BEER, ItemID.EYE_OF_NEWT, ItemID.GARLIC);

    private static Rs2ItemModel item(int id) {
        Rs2ItemModel model = Mockito.mock(Rs2ItemModel.class);
        Mockito.when(model.getId()).thenReturn(id);
        Mockito.when(model.isTradeable()).thenReturn(TRADEABLE.contains(id));
        return model;
    }

    @Before
    public void setUp() {
        inventory = Mockito.mockStatic(Rs2Inventory.class);
        inventory.when(() -> Rs2Inventory.count(anyInt())).thenAnswer(i -> carried.getOrDefault(i.<Integer>getArgument(0), 0));
        inventory.when(() -> Rs2Inventory.hasItem(anyInt())).thenAnswer(i -> carried.containsKey(i.<Integer>getArgument(0)));
        inventory.when(Rs2Inventory::emptySlotCount).thenAnswer(i ->
                28 - otherSlots - carried.values().stream().mapToInt(Integer::intValue).sum());
        inventory.when(Rs2Inventory::items).thenAnswer(i -> carried.entrySet().stream()
                .flatMap(e -> java.util.Collections.nCopies(e.getValue(), e.getKey()).stream())
                .map(RoomMakerTest::item));
        bank = Mockito.mockStatic(Rs2Bank.class);
        bank.when(Rs2Bank::isOpen).thenAnswer(i -> bankOpen);
        bank.when(Rs2Bank::walkToBankAndUseBank).thenAnswer(i -> bankOpen = bankReachable);
        bank.when(Rs2Bank::closeBank).thenAnswer(i -> {
            bankOpen = false;
            return true;
        });
        bank.when(() -> Rs2Bank.depositAll(anyInt())).thenAnswer(i -> {
            carried.remove(i.<Integer>getArgument(0));
            return true;
        });
        inventory.when(() -> Rs2Inventory.drop(anyInt())).thenAnswer(i -> {
            dropped.add(i.<Integer>getArgument(0));
            carried.computeIfPresent(i.<Integer>getArgument(0), (id, n) -> n > 1 ? n - 1 : null);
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

    private void makeRoomWhileDue() {
        for (int tick = 0; tick < 20 && room.due(clay); tick++) {
            room.make(clay);
        }
    }

    @Test
    public void withRoomEnoughNothingIsBanked() {
        carried.put(ItemID.BEER, 3);
        carried.put(ItemID.BRONZE_PICKAXE, 1);

        assertFalse(room.due(clay));
    }

    @Test
    public void banksWhatTheComingStepsDoNotUseAndClosesTheBank() {
        carried.put(ItemID.BEER, 3);
        carried.put(ItemID.EYE_OF_NEWT, 1);
        carried.put(ItemID.BRONZE_PICKAXE, 1);
        carried.put(ItemID.BUCKET_WATER, 2);
        carried.put(ItemID.REDBERRIES, 5);
        carried.put(QUEST_ITEM, 1);
        otherSlots = 12;

        assertTrue(room.due(clay));
        makeRoomWhileDue();

        assertFalse(carried.containsKey(ItemID.BEER));
        assertTrue(carried.containsKey(ItemID.BRONZE_PICKAXE));
        assertTrue(carried.containsKey(ItemID.BUCKET_WATER));
        assertTrue(carried.containsKey(ItemID.REDBERRIES));
        assertTrue(carried.containsKey(QUEST_ITEM));
        assertFalse(bankOpen);
        assertTrue(Rs2Inventory.emptySlotCount() >= 7);
    }

    @Test
    public void onlyNonLedgerItemsLeftMeansNoRoomCanBeMadeHere() {
        carried.put(QUEST_ITEM, 1);
        carried.put(ItemID.BRONZE_PICKAXE, 1);
        otherSlots = 24;

        assertFalse(room.due(clay));
        bank.verify(Rs2Bank::walkToBankAndUseBank, never());
    }

    @Test
    public void anUnreachableBankIsGivenUpOnForThatStep() {
        carried.put(ItemID.BEER, 3);
        carried.put(ItemID.BRONZE_PICKAXE, 1);
        otherSlots = 22;
        bankReachable = false;

        makeRoomWhileDue();

        assertFalse(room.due(clay));
        assertEquals(3, (int) carried.get(ItemID.BEER));
    }

    /** A quest step fills no slots itself, but its kit does: room is made for the banked kit. */
    @Test
    public void roomIsMadeForAKitTheBankHolds() {
        Step princeAli = route.stream().filter(s -> s.getId().equals("quest-prince-ali-rescue")).findFirst()
                .orElseThrow();
        bank.when(() -> Rs2Bank.count(anyInt())).thenAnswer(i ->
                Ledger.KITS.get("quest-prince-ali-rescue").containsKey(i.<Integer>getArgument(0)) ? 5 : 0);
        // Vampyre Slayer's garlic is used within the look-ahead and stays; the eye of newt waits
        // for Witch's Potion.
        carried.put(ItemID.GARLIC, 1);
        carried.put(ItemID.EYE_OF_NEWT, 1);
        otherSlots = 14;

        assertTrue(room.due(princeAli));
        for (int tick = 0; tick < 20 && room.due(princeAli); tick++) {
            room.make(princeAli);
        }
        assertFalse(carried.containsKey(ItemID.EYE_OF_NEWT));
        assertTrue(carried.containsKey(ItemID.GARLIC));
    }

    @Test
    public void junkIsDroppedWithoutWalkingToABank() {
        carried.put(ItemID.BURNT_CHICKEN, 2);
        carried.put(ItemID.BRONZE_PICKAXE, 1);
        otherSlots = 20;

        assertTrue(room.due(clay));
        makeRoomWhileDue();

        assertEquals(List.of(ItemID.BURNT_CHICKEN, ItemID.BURNT_CHICKEN), dropped);
        bank.verify(Rs2Bank::walkToBankAndUseBank, never());
    }

    /** A drop such as a cow hide, which no step uses, may go to the bank; untradeable quest items never do. */
    @Test
    public void aTradeableItemNoStepUsesIsBankedButQuestItemsStay() {
        carried.put(ItemID.COW_HIDE, 2);
        carried.put(QUEST_ITEM, 1);
        carried.put(ItemID.BRONZE_PICKAXE, 1);
        otherSlots = 21;

        assertTrue(room.due(clay));
        makeRoomWhileDue();

        assertFalse(carried.containsKey(ItemID.COW_HIDE));
        assertTrue(carried.containsKey(QUEST_ITEM));
        assertTrue(dropped.isEmpty());
    }

    @Test
    public void ledgerItemsAreBankedBeforeUnknownOnes() {
        carried.put(ItemID.COW_HIDE, 1);
        carried.put(ItemID.BEER, 3);
        carried.put(ItemID.BRONZE_PICKAXE, 1);
        // 4 free; banking the beer alone gives the clay step its 7.
        otherSlots = 19;

        makeRoomWhileDue();

        assertFalse(carried.containsKey(ItemID.BEER));
        assertTrue(carried.containsKey(ItemID.COW_HIDE));
    }

    /** Seen in a real run: Rune Mysteries started with 28 of 28 slots full. */
    @Test
    public void aQuestStepGetsAFewFreeSlotsBeforeItStarts() {
        Step runeMysteries = route.stream().filter(s -> s.getId().equals("quest-rune-mysteries")).findFirst()
                .orElseThrow();
        carried.put(ItemID.CLAY, 7);
        carried.put(QUEST_ITEM, 1);
        otherSlots = 20;

        assertTrue(room.due(runeMysteries));
        for (int tick = 0; tick < 20 && room.due(runeMysteries); tick++) {
            room.make(runeMysteries);
        }

        assertTrue(Rs2Inventory.emptySlotCount() >= RoomMaker.QUEST_ROOM);
        assertTrue(carried.containsKey(QUEST_ITEM));
    }
}
