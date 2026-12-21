package net.runelite.client.plugins.microbot.f2pascent;

import static org.junit.Assert.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.function.BooleanSupplier;
import net.runelite.api.Skill;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.plugins.microbot.util.Global;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import net.runelite.client.plugins.microbot.util.player.Rs2Player;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

public class MiningTrainerTest {
    private final Step step = new Step(F2pRoute.TRAIN_MINING, "Mining", Step.Kind.TRAIN, Requirements.bankKnown(), List.of());
    private final StepExecutor mine = mock(StepExecutor.class);
    private final MiningTrainer trainer = new MiningTrainer(mine, 15);
    private int mining = 10;
    private int tin;
    private boolean full;
    private MockedStatic<Rs2Inventory> inventory;
    private MockedStatic<Rs2Player> player;
    private MockedStatic<Global> global;

    @Before
    public void setUp() {
        when(mine.execute(any())).thenReturn(StepExecutor.Result.WORKING);
        when(mine.status()).thenReturn("tin ore 3");
        inventory = Mockito.mockStatic(Rs2Inventory.class);
        inventory.when(() -> Rs2Inventory.count(ItemID.TIN_ORE)).thenAnswer(i -> tin);
        inventory.when(Rs2Inventory::isFull).thenAnswer(i -> full);
        inventory.when(() -> Rs2Inventory.dropAll(anyInt())).thenAnswer(i -> {
            if (i.<Integer>getArgument(0) == ItemID.TIN_ORE) {
                tin = 0;
                full = false;
            }
            return true;
        });
        player = Mockito.mockStatic(Rs2Player.class);
        player.when(() -> Rs2Player.getRealSkillLevel(Skill.MINING)).thenAnswer(i -> mining);
        global = Mockito.mockStatic(Global.class);
        global.when(() -> Global.sleepUntil(any(BooleanSupplier.class), anyInt()))
                .thenAnswer(i -> i.<BooleanSupplier>getArgument(0).getAsBoolean());
    }

    @After
    public void tearDown() {
        global.close();
        player.close();
        inventory.close();
    }

    @Test
    public void minesWhileBelowTheLevel() {
        assertEquals(StepExecutor.Result.WORKING, trainer.execute(step));
        verify(mine).execute(step);
    }

    @Test
    public void aFullInventoryDropsOnlyTheTin() {
        tin = 20;
        full = true;

        assertEquals(StepExecutor.Result.WORKING, trainer.execute(step));

        inventory.verify(() -> Rs2Inventory.dropAll(ItemID.TIN_ORE));
        inventory.verify(() -> Rs2Inventory.dropAll(ItemID.COPPER_ORE), never());
        verify(mine, never()).execute(any());
        assertEquals(0, tin);
    }

    @Test
    public void doneAtTheLevel() {
        mining = 15;

        assertEquals(StepExecutor.Result.DONE, trainer.execute(step));
        verify(mine, never()).execute(any());
    }

    @Test
    public void aFailingMineFailsTheStep() {
        when(mine.execute(any())).thenReturn(StepExecutor.Result.FAILED);

        assertEquals(StepExecutor.Result.FAILED, trainer.execute(step));
    }
}
