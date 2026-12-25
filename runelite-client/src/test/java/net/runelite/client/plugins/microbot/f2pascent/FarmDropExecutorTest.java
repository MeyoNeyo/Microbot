package net.runelite.client.plugins.microbot.f2pascent;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import net.runelite.api.Skill;
import net.runelite.api.TileItem;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.api.npc.Rs2NpcCache;
import net.runelite.client.plugins.microbot.api.npc.Rs2NpcQueryable;
import net.runelite.client.plugins.microbot.api.npc.models.Rs2NpcModel;
import net.runelite.client.plugins.microbot.api.tileitem.Rs2TileItemCache;
import net.runelite.client.plugins.microbot.api.tileitem.Rs2TileItemQueryable;
import net.runelite.client.plugins.microbot.api.tileitem.models.Rs2TileItemModel;
import net.runelite.client.plugins.microbot.util.Global;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import net.runelite.client.plugins.microbot.util.player.Rs2Player;
import net.runelite.client.plugins.microbot.util.tile.Rs2Tile;
import net.runelite.client.plugins.microbot.util.walker.Rs2Walker;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

public class FarmDropExecutorTest {
    private final Step step = new Step("quest-demon-slayer", "Bones", Step.Kind.GATHER, Requirements.bankKnown(), List.of());
    private final FarmDropExecutor executor = new FarmDropExecutor(TrainMeleeExecutor.CHICKEN_PEN, "Chicken",
            ItemID.BONES, 2, "bones");
    private final Rs2NpcCache npcs = mock(Rs2NpcCache.class);
    private final Rs2NpcModel animal = mock(Rs2NpcModel.class);
    private final Rs2NpcQueryable npcQuery = mock(Rs2NpcQueryable.class, RETURNS_SELF);
    private final Rs2TileItemCache items = mock(Rs2TileItemCache.class);
    private final Rs2TileItemQueryable itemQuery = mock(Rs2TileItemQueryable.class, RETURNS_SELF);
    private final Rs2TileItemModel drop = mock(Rs2TileItemModel.class);
    private int bones;
    private boolean boneOnGround;
    private boolean pickUpWorks = true;
    private boolean full;
    private MockedStatic<Microbot> microbot;
    private MockedStatic<Rs2Player> player;
    private MockedStatic<Rs2Inventory> inventory;
    private MockedStatic<Rs2Tile> tile;
    private MockedStatic<Rs2Walker> walker;
    private MockedStatic<Global> global;

    @Before
    public void setUp() {
        when(npcs.query()).thenReturn(npcQuery);
        when(npcQuery.nearestReachableOnClientThread()).thenReturn(animal);
        when(animal.click(anyString())).thenAnswer(i -> {
            boneOnGround = true;
            return true;
        });
        when(items.query()).thenReturn(itemQuery);
        when(drop.getId()).thenReturn(ItemID.BONES);
        when(itemQuery.nearestReachableOnClientThread()).thenAnswer(i -> boneOnGround ? drop : null);
        when(drop.click("Take")).thenAnswer(i -> {
            boneOnGround = false;
            if (pickUpWorks) {
                bones++;
            }
            return true;
        });
        microbot = Mockito.mockStatic(Microbot.class);
        microbot.when(Microbot::getRs2NpcCache).thenReturn(npcs);
        microbot.when(Microbot::getRs2TileItemCache).thenReturn(items);
        player = Mockito.mockStatic(Rs2Player.class);
        player.when(() -> Rs2Player.getBoostedSkillLevel(Skill.HITPOINTS)).thenReturn(10);
        // Each kill is over by the next tick.
        player.when(Rs2Player::isInteracting).thenReturn(false);
        player.when(Rs2Player::getWorldLocation).thenReturn(TrainMeleeExecutor.CHICKEN_PEN);
        inventory = Mockito.mockStatic(Rs2Inventory.class);
        inventory.when(() -> Rs2Inventory.count(ItemID.BONES)).thenAnswer(i -> bones);
        inventory.when(() -> Rs2Inventory.itemQuantity(ItemID.BONES)).thenAnswer(i -> bones);
        inventory.when(Rs2Inventory::isFull).thenAnswer(i -> full);
        tile = Mockito.mockStatic(Rs2Tile.class);
        tile.when(() -> Rs2Tile.isTileReachable(TrainMeleeExecutor.CHICKEN_PEN)).thenReturn(true);
        walker = Mockito.mockStatic(Rs2Walker.class);
        global = Mockito.mockStatic(Global.class);
        global.when(() -> Global.sleepUntil(any(BooleanSupplier.class), anyInt()))
                .thenAnswer(i -> i.<BooleanSupplier>getArgument(0).getAsBoolean());
    }

    @After
    public void tearDown() {
        global.close();
        walker.close();
        tile.close();
        inventory.close();
        player.close();
        microbot.close();
    }

    @Test
    public void killsAndPicksUpUntilEnoughAreCarried() {
        // Attacking is seen as combat starting, though the tick after shows it over.
        global.when(() -> Global.sleepUntil(any(BooleanSupplier.class), anyInt())).thenAnswer(i -> true);

        StepExecutor.Result result = StepExecutor.Result.WORKING;
        for (int tick = 0; tick < 10 && result == StepExecutor.Result.WORKING; tick++) {
            result = executor.execute(step);
        }

        assertEquals(StepExecutor.Result.DONE, result);
        assertEquals(2, bones);
    }

    /** The user's wish for the giant frogs: others leave bones too, all of them go before the next fight. */
    @Test
    public void everythingThatLiesThereGoesBeforeTheNextFight() {
        int[] lying = {3};
        Mockito.doAnswer(i -> lying[0] > 0 ? drop : null).when(itemQuery).nearestReachableOnClientThread();
        Mockito.doAnswer(i -> {
            lying[0]--;
            bones++;
            return true;
        }).when(drop).click("Take");
        FarmDropExecutor farm = new FarmDropExecutor(TrainMeleeExecutor.CHICKEN_PEN, "Chicken", ItemID.BONES, 9, "bones", 12);

        for (int tick = 0; tick < 3; tick++) {
            farm.execute(step);
        }
        verify(animal, never()).click("Attack");
        assertEquals(3, bones);

        farm.execute(step);
        verify(animal).click("Attack");
    }

    @Test
    public void aBoneSomeoneElseTookIsNoFailedAttempt() {
        boneOnGround = true;
        pickUpWorks = false;
        when(drop.getTileItem()).thenReturn(mock(TileItem.class));
        when(items.getStream()).thenAnswer(i -> java.util.stream.Stream.empty());

        executor.execute(step);

        assertEquals("Someone else took the bones", executor.status());
        assertFalse(executor.missed());
    }

    /** Farming a drop loots after every kill, so each dying animal is waited for. */
    @Test
    public void aDyingAnimalIsWaitedForAfterEveryKill() {
        when(npcQuery.nearestOnClientThread(Mockito.anyInt())).thenReturn(animal);

        executor.execute(step);

        assertEquals("Waiting for the chicken's drop", executor.status());
        verify(animal, never()).click(anyString());

        // Gone, the drop not there yet (run 34 went on to the next frog in that moment).
        when(npcQuery.nearestOnClientThread(Mockito.anyInt())).thenReturn(null);
        executor.execute(step);
        verify(animal, never()).click(anyString());
    }

    @Test
    public void aPickUpNotSeenInTheInventoryIsAFailedAttempt() {
        boneOnGround = true;
        pickUpWorks = false;

        // It still lies there.
        when(items.getStream()).thenAnswer(i -> java.util.stream.Stream.of(drop));
        executor.execute(step);

        assertEquals("Could not pick up the bones (1/" + FarmDropExecutor.MAX_FAILED_ATTEMPTS + ")", executor.status());
    }

    /** Run 2026-12-22: raw beef behind the chatbox cost four of the eight attempts within five seconds. */
    @Test
    public void aDropThatCannotBeClickedIsLeftUntilTheNextAttack() {
        boneOnGround = true;
        AtomicReference<Predicate<Rs2TileItemModel>> wanted = new AtomicReference<>(item -> true);
        Mockito.doAnswer(i -> {
            wanted.set(i.getArgument(0));
            return itemQuery;
        }).when(itemQuery).where(any());
        Mockito.doAnswer(i -> wanted.get().test(drop) ? drop : null).when(itemQuery).nearestReachableOnClientThread();
        Mockito.doReturn(false).when(drop).click("Take");
        when(drop.getTileItem()).thenReturn(mock(TileItem.class));
        global.when(() -> Global.sleepUntil(any(BooleanSupplier.class), anyInt())).thenReturn(true);

        executor.execute(step);
        assertEquals("Leaving the bones, it cannot be clicked", executor.status());
        assertFalse(executor.missed());

        executor.execute(step);
        verify(animal).click("Attack");

        executor.execute(step);
        verify(drop, Mockito.times(2)).click("Take");
    }

    @Test
    public void aFullInventoryBeforeTheTargetFails() {
        full = true;

        assertEquals(StepExecutor.Result.FAILED, executor.execute(step));
        verify(animal, never()).click(anyString());
    }
}
