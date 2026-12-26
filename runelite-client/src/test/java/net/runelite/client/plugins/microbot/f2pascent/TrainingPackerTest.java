package net.runelite.client.plugins.microbot.f2pascent;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import net.runelite.api.EquipmentInventorySlot;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.plugins.microbot.util.Global;
import net.runelite.client.plugins.microbot.util.bank.Rs2Bank;
import net.runelite.client.plugins.microbot.util.equipment.Rs2Equipment;
import net.runelite.client.plugins.microbot.util.grandexchange.Rs2GrandExchange;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import net.runelite.client.plugins.microbot.util.inventory.Rs2ItemModel;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

public class TrainingPackerTest {
    private static final int QUEST_ITEM = ItemID.CHEST_KEY;
    private static final Map<Integer, EquipmentInventorySlot> SLOTS = Map.of(
            ItemID.BRONZE_SWORD, EquipmentInventorySlot.WEAPON, ItemID.WOODEN_SHIELD, EquipmentInventorySlot.SHIELD);

    private final Step melee = step(F2pRoute.MELEE_20);
    private final GearKeeper keeper = new GearKeeper(F2pRoute.STARTER_LOADOUT);
    private final TrainingPacker packer = new TrainingPacker(F2pRoute.STARTER_LOADOUT);
    private final Set<Integer> carried = new TreeSet<>();
    private final Set<Integer> banked = new TreeSet<>();
    private final Set<EquipmentInventorySlot> worn = EnumSet.noneOf(EquipmentInventorySlot.class);
    private final List<String> actions = new ArrayList<>();
    private AccountState account = AccountState.builder().build();
    private boolean bankOpen;
    private boolean bankReachable = true;
    private boolean depositWorks = true;
    private int bankVisits;
    private MockedStatic<Rs2Inventory> inventory;
    private MockedStatic<Rs2Equipment> equipment;
    private MockedStatic<Rs2Bank> bank;
    private MockedStatic<Rs2GrandExchange> exchange;
    private MockedStatic<Global> global;

    private static Step step(String id) {
        return new Step(id, "Melee", Step.Kind.TRAIN, Requirements.bankKnown(), List.of());
    }

    private static Rs2ItemModel item(int id) {
        Rs2ItemModel model = Mockito.mock(Rs2ItemModel.class);
        Mockito.when(model.getId()).thenReturn(id);
        Mockito.when(model.isTradeable()).thenReturn(id != QUEST_ITEM);
        return model;
    }

    @Before
    public void setUp() {
        inventory = Mockito.mockStatic(Rs2Inventory.class);
        inventory.when(Rs2Inventory::items).thenAnswer(i -> List.copyOf(carried).stream().map(TrainingPackerTest::item));
        inventory.when(() -> Rs2Inventory.hasItem(anyInt())).thenAnswer(i -> carried.contains(i.<Integer>getArgument(0)));
        for (int gear : SLOTS.keySet()) {
            inventory.when(() -> Rs2Inventory.hasItem(new int[] {gear})).thenAnswer(i -> carried.contains(gear));
            inventory.when(() -> Rs2Inventory.wield(new int[] {gear})).thenAnswer(i -> {
                worn.add(SLOTS.get(gear));
                return carried.remove(gear);
            });
        }
        equipment = Mockito.mockStatic(Rs2Equipment.class);
        equipment.when(() -> Rs2Equipment.isWearing(any(EquipmentInventorySlot.class)))
                .thenAnswer(i -> worn.contains(i.<EquipmentInventorySlot>getArgument(0)));
        bank = Mockito.mockStatic(Rs2Bank.class);
        exchange = Mockito.mockStatic(Rs2GrandExchange.class);
        bank.when(Rs2Bank::isOpen).thenAnswer(i -> bankOpen);
        bank.when(Rs2Bank::walkToBankAndUseBank).thenAnswer(i -> {
            bankVisits++;
            return bankOpen = bankReachable;
        });
        bank.when(Rs2Bank::closeBank).thenAnswer(i -> {
            bankOpen = false;
            return true;
        });
        bank.when(() -> Rs2Bank.count(anyInt())).thenAnswer(i -> banked.contains(i.<Integer>getArgument(0)) ? 1 : 0);
        bank.when(() -> Rs2Bank.depositAllExcept(Mockito.<Predicate<Rs2ItemModel>>any())).thenAnswer(i -> {
            Predicate<Rs2ItemModel> keep = i.getArgument(0);
            for (int id : List.copyOf(carried)) {
                if (depositWorks && !keep.test(item(id))) {
                    carried.remove(id);
                    banked.add(id);
                }
            }
            return true;
        });
        bank.when(() -> Rs2Bank.withdrawOne(anyInt())).thenAnswer(i -> {
            banked.remove(i.<Integer>getArgument(0));
            return carried.add(i.getArgument(0));
        });
        global = Mockito.mockStatic(Global.class);
        global.when(() -> Global.sleepUntil(any(BooleanSupplier.class), anyInt()))
                .thenAnswer(i -> i.<BooleanSupplier>getArgument(0).getAsBoolean());
    }

    @After
    public void tearDown() {
        global.close();
        exchange.close();
        bank.close();
        equipment.close();
        inventory.close();
    }

    /** Bought before it can be worn: it waits in the bank for the level, then the old sword goes there. */
    @Test
    public void gearInTheBankIsFetchedAtItsLevel() {
        TrainingPacker upgrading = new TrainingPacker(F2pRoute.GEAR);
        worn.addAll(EnumSet.allOf(EquipmentInventorySlot.class));
        equipment.when(() -> Rs2Equipment.isWearing(ItemID.MITHRIL_SCIMITAR)).thenReturn(true);
        banked.add(ItemID.ADAMANT_SCIMITAR);
        AccountState low = AccountState.builder().levels(java.util.Map.of(net.runelite.api.Skill.ATTACK, 29)).build();
        AccountState high = AccountState.builder().levels(java.util.Map.of(net.runelite.api.Skill.ATTACK, 30)).build();

        assertFalse(upgrading.due(melee, low));
        assertTrue(upgrading.due(melee, high));
        upgrading.make(melee, high);
        upgrading.make(melee, high);
        assertTrue(carried.contains(ItemID.ADAMANT_SCIMITAR));

        // GearKeeper puts it on; the old one is banked and the bank closed.
        carried.remove(ItemID.ADAMANT_SCIMITAR);
        carried.add(ItemID.MITHRIL_SCIMITAR);
        equipment.when(() -> Rs2Equipment.isWearing(ItemID.ADAMANT_SCIMITAR)).thenReturn(true);
        for (int tick = 0; tick < 5 && upgrading.due(melee, high); tick++) {
            upgrading.make(melee, high);
        }
        assertTrue(banked.contains(ItemID.MITHRIL_SCIMITAR));
        assertFalse(bankOpen);
        assertFalse(upgrading.due(melee, high));
    }

    /**
     * Run 2026-12-25T22-22-38: the adamant armour stayed carried for its empty slots at Defence 25, and as it is
     * worth more than the sword and shield, a death took those instead.
     */
    @Test
    public void gearTheLevelsDoNotAllowYetIsBankedAlthoughItsSlotIsEmpty() {
        TrainingPacker upgrading = new TrainingPacker(F2pRoute.GEAR);
        carried.addAll(Set.of(ItemID.ADAMANT_PLATEBODY, ItemID.ADAMANT_PLATELEGS, ItemID.ADAMANT_FULL_HELM));
        AccountState low = AccountState.builder().levels(Map.of(net.runelite.api.Skill.DEFENCE, 29)).build();

        for (int tick = 0; tick < 5 && upgrading.due(melee, low); tick++) {
            upgrading.make(melee, low);
        }

        assertEquals(Set.of(), carried);
        assertFalse(bankOpen);
    }

    @Test
    public void gearTheLevelsAllowStaysCarriedForItsEmptySlot() {
        TrainingPacker upgrading = new TrainingPacker(F2pRoute.GEAR);
        carried.add(ItemID.ADAMANT_PLATEBODY);
        AccountState high = AccountState.builder().levels(Map.of(net.runelite.api.Skill.DEFENCE, 30)).build();

        assertFalse(upgrading.due(melee, high));
    }

    /** In the plugin's order: gear first, then the bank; as the runner does, until neither is due. */
    private void prepare(Step step) {
        for (int tick = 0; tick < 30; tick++) {
            Prep due = keeper.due(step, account) ? keeper : packer.due(step, account) ? packer : null;
            if (due == null) {
                return;
            }
            actions.add(due.make(step, account));
        }
        throw new AssertionError("never ready: " + actions);
    }

    @Test
    public void gearGoesOnFirstThenTheRestIsBankedThenTheFightCanStart() {
        carried.addAll(Set.of(ItemID.BRONZE_SWORD, ItemID.WOODEN_SHIELD, ItemID.COINS, ItemID.SPADE,
                ItemID.BRONZE_PICKAXE, ItemID.BEER, ItemID.FEATHER, QUEST_ITEM));

        prepare(melee);

        assertEquals(List.of("Put the bronze sword back on", "Put the wooden shield back on",
                "Bank opened to pack for the training", "Banked what the training does not use",
                "Packed for Melee"), actions);
        assertEquals(Set.of(ItemID.FEATHER), carried);
        assertFalse(bankOpen);
    }

    @Test
    public void bankedGearIsTakenOutAndWorn() {
        banked.addAll(Set.of(ItemID.BRONZE_SWORD, ItemID.WOODEN_SHIELD));
        carried.add(ItemID.SPADE);

        prepare(melee);

        assertEquals(EnumSet.of(EquipmentInventorySlot.WEAPON, EquipmentInventorySlot.SHIELD), worn);
        assertEquals(Set.of(), carried);
        assertFalse(bankOpen);
    }

    @Test
    public void aDepositThatFailsStillGetsTheSwordOutOfTheBank() {
        depositWorks = false;
        banked.add(ItemID.BRONZE_SWORD);
        carried.add(ItemID.SPADE);

        prepare(melee);

        assertTrue(worn.contains(EquipmentInventorySlot.WEAPON));
        assertFalse(bankOpen);
    }

    @Test
    public void aQuestInProgressKeepsItsItemsCarried() {
        account = AccountState.builder().quests(Map.of(Quest.PRINCE_ALI_RESCUE, QuestState.IN_PROGRESS)).build();
        carried.addAll(Set.of(QUEST_ITEM, ItemID.SPADE));

        prepare(melee);

        assertEquals(Set.of(QUEST_ITEM), carried);
    }

    @Test
    public void nothingToPackMeansNoBankTripAndLaterLootDoesNotCauseOne() {
        carried.add(ItemID.BONES);
        prepare(melee);
        carried.add(ItemID.EGG);
        prepare(melee);

        assertEquals(0, bankVisits);
    }

    /**
     * Run 2026-12-25T23-14-07: the last level of Melee 30 allowed the adamant armour, but the next steps are
     * quests, so it stayed in the bank for Ithoi's fight.
     */
    @Test
    public void aQuestWithAFightGetsItsGearOutOfTheBankAndKeepsWhatIsCarried() {
        Step quest = step(F2pRoute.questId(Quest.THE_CORSAIR_CURSE));
        TrainingPacker upgrading = new TrainingPacker(F2pRoute.GEAR);
        banked.add(ItemID.ADAMANT_PLATEBODY);
        carried.add(ItemID.SPADE);
        AccountState high = AccountState.builder().levels(Map.of(net.runelite.api.Skill.DEFENCE, 30)).build();

        for (int tick = 0; tick < 5 && upgrading.due(quest, high); tick++) {
            upgrading.make(quest, high);
        }

        assertEquals(Set.of(ItemID.ADAMANT_PLATEBODY, ItemID.SPADE), carried);
        assertFalse(bankOpen);
    }

    /**
     * Seen by the user in run 2026-12-26T00-26-36: the bank was opened again for each of the three pieces, as
     * GearKeeper puts on what is carried first and closes the bank for it.
     */
    @Test
    public void allGearComesOutOfTheBankBeforeAnyIsPutOn() {
        TrainingPacker upgrading = new TrainingPacker(F2pRoute.GEAR);
        Set<Integer> armour = Set.of(ItemID.ADAMANT_FULL_HELM, ItemID.ADAMANT_PLATEBODY, ItemID.ADAMANT_PLATELEGS);
        banked.addAll(armour);
        AccountState high = AccountState.builder().levels(Map.of(net.runelite.api.Skill.DEFENCE, 30)).build();

        assertTrue(upgrading.due(melee, high));
        upgrading.make(melee, high);
        upgrading.make(melee, high);

        assertEquals("in one go, so GearKeeper does not come in between", armour, carried);
        assertEquals(1, bankVisits);
    }

    @Test
    public void otherStepsAreLeftAlone() {
        carried.add(ItemID.SPADE);

        assertFalse(packer.due(step(F2pRoute.GATHER_CLAY), account));
        assertTrue(packer.due(step(F2pRoute.MELEE_30), account));
    }

    @Test
    public void anUnreachableBankIsGivenUpSoTheTrainingStillStarts() {
        bankReachable = false;
        carried.add(ItemID.SPADE);

        prepare(melee);

        assertEquals(TrainingPacker.MAX_FAILED_ATTEMPTS, bankVisits);
    }
}
