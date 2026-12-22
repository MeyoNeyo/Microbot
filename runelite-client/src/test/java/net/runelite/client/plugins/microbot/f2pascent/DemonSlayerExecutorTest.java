package net.runelite.client.plugins.microbot.f2pascent;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.plugins.microbot.util.Global;
import net.runelite.client.plugins.microbot.util.bank.Rs2Bank;
import net.runelite.client.plugins.microbot.util.dialogues.Rs2Dialogue;
import net.runelite.client.plugins.microbot.util.equipment.Rs2Equipment;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

public class DemonSlayerExecutorTest {
    private final Step step = new Step("quest-demon-slayer", "Demon Slayer", Step.Kind.QUEST,
            Requirements.bankKnown(), List.of());
    private final StepExecutor quest = mock(StepExecutor.class);
    private final FarmDropExecutor bones = mock(FarmDropExecutor.class);
    private final DemonSlayerExecutor executor = new DemonSlayerExecutor(quest, bones);
    private final Map<Integer, Integer> carried = new HashMap<>();
    private int emptySlots = 20;
    private boolean inDialogue;
    private MockedStatic<Rs2Inventory> inventory;
    private MockedStatic<Rs2Dialogue> dialogue;
    private MockedStatic<Rs2Equipment> equipment;
    private MockedStatic<Rs2Bank> bank;
    private MockedStatic<Global> global;
    private int banked;
    private boolean bankOpen;
    private boolean bankReached = true;

    @Before
    public void setUp() {
        when(quest.execute(any())).thenReturn(StepExecutor.Result.WORKING);
        when(bones.execute(anyInt())).thenReturn(StepExecutor.Result.WORKING);
        inventory = Mockito.mockStatic(Rs2Inventory.class);
        inventory.when(() -> Rs2Inventory.count(anyInt())).thenAnswer(i -> carried.getOrDefault(i.<Integer>getArgument(0), 0));
        inventory.when(() -> Rs2Inventory.hasItem(anyInt())).thenAnswer(i -> carried.getOrDefault(i.<Integer>getArgument(0), 0) > 0);
        inventory.when(Rs2Inventory::emptySlotCount).thenAnswer(i -> emptySlots);
        dialogue = Mockito.mockStatic(Rs2Dialogue.class);
        dialogue.when(Rs2Dialogue::isInDialogue).thenAnswer(i -> inDialogue);
        equipment = Mockito.mockStatic(Rs2Equipment.class);
        bank = Mockito.mockStatic(Rs2Bank.class);
        bank.when(() -> Rs2Bank.count(ItemID.BONES)).thenAnswer(i -> banked);
        bank.when(Rs2Bank::isOpen).thenAnswer(i -> bankOpen);
        bank.when(Rs2Bank::walkToBankAndUseBank).thenAnswer(i -> bankOpen = bankReached);
        bank.when(Rs2Bank::closeBank).thenAnswer(i -> !(bankOpen = false));
        bank.when(() -> Rs2Bank.withdrawX(anyInt(), anyInt())).thenAnswer(i -> {
            int amount = i.getArgument(1);
            banked -= amount;
            emptySlots -= amount;
            carried.merge(i.getArgument(0), amount, Integer::sum);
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
        equipment.close();
        dialogue.close();
        inventory.close();
    }

    private void twoKeys() {
        carried.put(F2pRoute.ROVIN_KEY, 1);
        carried.put(F2pRoute.DRAIN_KEY, 1);
    }

    @Test
    public void beforeTheKeysTheQuestHelperRuns() {
        executor.execute(step);

        verify(quest).execute(step);
        verify(bones, never()).execute(anyInt());
    }

    @Test
    public void withTwoKeysBonesAreFarmedForAsManyAsFit() {
        twoKeys();
        emptySlots = 12;

        executor.execute(step);

        verify(bones).execute(12);
        verify(quest, never()).execute(any());
    }

    @Test
    public void savedBonesComeOutOfTheBankAndOnlyTheRestIsFarmed() {
        twoKeys();
        emptySlots = 26;
        banked = 10;

        executor.execute(step); // to the bank
        executor.execute(step); // takes them
        verify(bones, never()).execute(anyInt());
        assertEquals(10, (int) carried.get(ItemID.BONES));
        assertFalse(bankOpen);

        executor.execute(step);
        verify(bones).execute(F2pRoute.BONES);
    }

    @Test
    public void allTwentyFiveSavedNeedNoFarming() {
        twoKeys();
        emptySlots = 26;
        banked = 30;

        for (int tick = 0; tick < 3; tick++) {
            executor.execute(step);
        }

        assertEquals(5, banked);
        verify(bones, never()).execute(anyInt());
        verify(quest).execute(step);
    }

    /** Verifier finding: coins, keys and food leave 19 slots; the second trip then farmed 13 bones too many. */
    @Test
    public void savedBonesThatTakeTwoTripsNeedNoFarming() {
        twoKeys();
        emptySlots = 19;
        banked = 25;
        when(quest.execute(any())).thenAnswer(i -> {
            int bonesCarried = carried.getOrDefault(ItemID.BONES, 0);
            if (bonesCarried > 0) {
                emptySlots += bonesCarried;
                carried.put(ItemID.BONES, 0);
            }
            return StepExecutor.Result.WORKING;
        });

        for (int tick = 0; tick < DemonSlayerExecutor.HANDOVER_GRACE_TICKS + 10; tick++) {
            executor.execute(step);
        }

        assertEquals(0, banked);
        assertEquals(0, (int) carried.get(ItemID.BONES));
        verify(bones, never()).execute(anyInt());
    }

    @Test
    public void aCountThatProvesWrongStartsAgain() {
        twoKeys();
        carried.put(ItemID.BONES, F2pRoute.BONES);
        executor.execute(step);
        carried.put(ItemID.BONES, 0);

        for (int tick = 0; tick <= DemonSlayerExecutor.HANDOVER_GRACE_TICKS; tick++) {
            executor.execute(step);
        }

        verify(bones).execute(20);
    }

    @Test
    public void beforeTheKeysTheBonesStayInTheBank() {
        banked = 25;

        executor.execute(step);

        bank.verify(Rs2Bank::walkToBankAndUseBank, never());
    }

    @Test
    public void aBankThatCannotBeReachedLeavesTheBonesToTheChickens() {
        twoKeys();
        banked = 10;
        bankReached = false;

        for (int tick = 0; tick < DemonSlayerExecutor.MAX_FAILED_FETCHES; tick++) {
            executor.execute(step);
            assertTrue(executor.missed());
        }
        executor.execute(step);

        verify(bones).execute(20);
    }

    @Test
    public void aFullLoadOfBonesGoesToTraibornThenMoreAreFarmed() {
        twoKeys();
        carried.put(ItemID.BONES, 12);
        emptySlots = 0;

        executor.execute(step);
        verify(quest, times(1)).execute(step);

        // Handed over, no key yet: the Quest Helper keeps the turn for the grace period.
        carried.put(ItemID.BONES, 0);
        emptySlots = 12;
        for (int tick = 0; tick < DemonSlayerExecutor.HANDOVER_GRACE_TICKS; tick++) {
            executor.execute(step);
        }
        verify(quest, times(DemonSlayerExecutor.HANDOVER_GRACE_TICKS + 1)).execute(step);
        verify(bones, never()).execute(anyInt());

        executor.execute(step);
        verify(bones).execute(12);
    }

    @Test
    public void aDialogueIsNeverLeftForTheChickens() {
        twoKeys();
        inDialogue = true;

        executor.execute(step);

        verify(quest).execute(step);
        verify(bones, never()).execute(anyInt());
    }

    @Test
    public void traibornsKeyEndsTheBones() {
        twoKeys();
        carried.put(F2pRoute.TRAIBORN_KEY, 1);

        executor.execute(step);

        verify(quest).execute(step);
        verify(bones, never()).execute(anyInt());
    }

    @Test
    public void aFullInventoryWithoutBonesFailsInsteadOfLooping() {
        twoKeys();
        emptySlots = 0;
        when(bones.execute(0)).thenReturn(StepExecutor.Result.DONE);

        assertEquals(StepExecutor.Result.FAILED, executor.execute(step));
        verify(bones, never()).execute(anyInt());
    }

    @Test
    public void twentyFiveBonesAreHandedInWithRoomLeft() {
        twoKeys();
        carried.put(ItemID.BONES, F2pRoute.BONES);

        executor.execute(step);

        verify(quest).execute(step);
        verify(bones, never()).execute(anyInt());
    }
}
