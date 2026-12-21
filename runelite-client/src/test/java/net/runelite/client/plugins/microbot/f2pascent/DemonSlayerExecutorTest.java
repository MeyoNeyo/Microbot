package net.runelite.client.plugins.microbot.f2pascent;

import static org.junit.Assert.assertEquals;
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
import net.runelite.api.gameval.ItemID;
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
    }

    @After
    public void tearDown() {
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
