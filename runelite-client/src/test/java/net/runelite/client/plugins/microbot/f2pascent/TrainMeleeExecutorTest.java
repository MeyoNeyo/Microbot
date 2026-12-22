package net.runelite.client.plugins.microbot.f2pascent;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import net.runelite.api.Skill;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.VarPlayerID;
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
import net.runelite.client.plugins.microbot.util.tabs.Rs2Tab;
import net.runelite.client.plugins.microbot.util.tile.Rs2Tile;
import net.runelite.client.plugins.microbot.util.walker.Rs2Walker;
import net.runelite.client.plugins.microbot.util.walker.WalkerState;
import net.runelite.client.plugins.microbot.util.widget.Rs2Widget;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

public class TrainMeleeExecutorTest {
    private final Step step = new Step(F2pRoute.MELEE_20, "Melee", Step.Kind.TRAIN, Requirements.bankKnown(), List.of());
    private final TrainMeleeExecutor executor = new TrainMeleeExecutor(
            Map.of(Skill.STRENGTH, 20, Skill.ATTACK, 20, Skill.DEFENCE, 20), () -> this.nanos);
    private final Rs2NpcCache npcs = mock(Rs2NpcCache.class);
    private final Rs2NpcQueryable npcQuery = mock(Rs2NpcQueryable.class, RETURNS_SELF);
    private final Rs2NpcModel animal = mock(Rs2NpcModel.class);
    private final Rs2TileItemCache items = mock(Rs2TileItemCache.class);
    private final Rs2TileItemQueryable itemQuery = mock(Rs2TileItemQueryable.class, RETURNS_SELF);

    private final Map<Skill, Integer> levels = new EnumMap<>(Map.of(Skill.ATTACK, 20, Skill.STRENGTH, 12,
            Skill.DEFENCE, 15, Skill.HITPOINTS, 15));
    private int style;
    private boolean inCombat;
    private long nanos;
    private boolean full;
    private boolean picksLand = true;
    private final Rs2TileItemModel drop = mock(Rs2TileItemModel.class);
    /** Item ids on the ground, nearest first, and what is carried (id to quantity). */
    private final List<Integer> ground = new ArrayList<>();
    private final Map<Integer, Integer> carried = new HashMap<>();
    private MockedStatic<Microbot> microbot;
    private MockedStatic<Rs2Player> player;
    private MockedStatic<Rs2Inventory> inventory;
    private MockedStatic<Rs2Widget> widget;
    private MockedStatic<Rs2Tab> tab;
    private MockedStatic<Rs2Tile> tile;
    private MockedStatic<Rs2Walker> walker;
    private MockedStatic<Global> global;

    @Before
    public void setUp() {
        when(npcs.query()).thenReturn(npcQuery);
        when(npcQuery.nearestReachableOnClientThread()).thenReturn(animal);
        when(animal.click("Attack")).thenAnswer(i -> inCombat = true);
        when(items.query()).thenReturn(itemQuery);
        when(itemQuery.nearestReachableOnClientThread()).thenAnswer(i -> ground.isEmpty() ? null : drop);
        when(drop.getId()).thenAnswer(i -> ground.get(0));
        when(drop.click("Take")).thenAnswer(i -> {
            if (picksLand) {
                carried.merge(ground.remove(0), 1, Integer::sum);
            }
            return true;
        });
        microbot = Mockito.mockStatic(Microbot.class);
        microbot.when(Microbot::getRs2NpcCache).thenReturn(npcs);
        microbot.when(Microbot::getRs2TileItemCache).thenReturn(items);
        microbot.when(() -> Microbot.getVarbitPlayerValue(VarPlayerID.COM_MODE)).thenAnswer(i -> style);
        player = Mockito.mockStatic(Rs2Player.class);
        player.when(() -> Rs2Player.getRealSkillLevel(any(Skill.class))).thenAnswer(i -> levels.get(i.<Skill>getArgument(0)));
        player.when(() -> Rs2Player.getBoostedSkillLevel(Skill.HITPOINTS)).thenAnswer(i -> levels.get(Skill.HITPOINTS));
        player.when(Rs2Player::isInteracting).thenAnswer(i -> inCombat);
        player.when(Rs2Player::getWorldLocation).thenReturn(TrainMeleeExecutor.COW_PEN);
        inventory = Mockito.mockStatic(Rs2Inventory.class);
        inventory.when(() -> Rs2Inventory.itemQuantity(anyInt()))
                .thenAnswer(i -> carried.getOrDefault(i.<Integer>getArgument(0), 0));
        // Slots, as in the game: a stack is one.
        inventory.when(() -> Rs2Inventory.count(ItemID.FEATHER)).thenAnswer(i -> carried.containsKey(ItemID.FEATHER) ? 1 : 0);
        inventory.when(() -> Rs2Inventory.hasItem(ItemID.FEATHER)).thenAnswer(i -> carried.containsKey(ItemID.FEATHER));
        inventory.when(() -> Rs2Inventory.count(ItemID.BONES)).thenAnswer(i -> carried.getOrDefault(ItemID.BONES, 0));
        inventory.when(() -> Rs2Inventory.interact(ItemID.BONES, "Bury"))
                .thenAnswer(i -> carried.merge(ItemID.BONES, -1, Integer::sum) >= 0);
        inventory.when(Rs2Inventory::isFull).thenAnswer(i -> full);
        widget = Mockito.mockStatic(Rs2Widget.class);
        widget.when(() -> Rs2Widget.clickWidget(InterfaceID.CombatInterface._1)).thenAnswer(i -> {
            style = 1;
            return true;
        });
        tab = Mockito.mockStatic(Rs2Tab.class);
        tile = Mockito.mockStatic(Rs2Tile.class);
        tile.when(() -> Rs2Tile.isTileReachable(TrainMeleeExecutor.COW_PEN)).thenReturn(true);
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
        tab.close();
        widget.close();
        inventory.close();
        player.close();
        microbot.close();
    }

    @Test
    public void trainsInRoundsOfFiveStrengthFirst() {
        levels.putAll(Map.of(Skill.STRENGTH, 1, Skill.ATTACK, 1, Skill.DEFENCE, 1));
        assertEquals(Skill.STRENGTH, executor.skillToTrain().orElseThrow());
        levels.put(Skill.STRENGTH, 5);
        assertEquals(Skill.ATTACK, executor.skillToTrain().orElseThrow());
        levels.put(Skill.ATTACK, 5);
        assertEquals(Skill.DEFENCE, executor.skillToTrain().orElseThrow());
        levels.put(Skill.DEFENCE, 5);
        assertEquals("the next round starts with Strength again", Skill.STRENGTH, executor.skillToTrain().orElseThrow());
    }

    @Test
    public void aSkillAtItsOwnTargetSitsOutTheLaterRounds() {
        TrainMeleeExecutor beforeVampyre = new TrainMeleeExecutor(F2pRoute.MELEE_20_TARGETS);
        levels.putAll(Map.of(Skill.STRENGTH, 15, Skill.ATTACK, 15, Skill.DEFENCE, 15));
        assertEquals(Skill.STRENGTH, beforeVampyre.skillToTrain().orElseThrow());
        levels.put(Skill.STRENGTH, 20);
        assertEquals("Attack stops at 15 before Vampyre Slayer", Skill.DEFENCE, beforeVampyre.skillToTrain().orElseThrow());
        levels.put(Skill.DEFENCE, 20);
        assertTrue(beforeVampyre.skillToTrain().isEmpty());
    }

    @Test
    public void setsTheStyleFirstThenAttacksACow() {
        assertEquals(StepExecutor.Result.WORKING, executor.execute(step));
        assertEquals(1, style);
        Mockito.verify(animal, never()).click(anyString());

        assertEquals(StepExecutor.Result.WORKING, executor.execute(step));
        Mockito.verify(animal).click("Attack");
    }

    @Test
    public void buriesBonesBeforeTheNextCow() {
        carryBones(1);

        assertEquals(StepExecutor.Result.WORKING, executor.execute(step));

        assertEquals("Buried bones", executor.status());
        Mockito.verify(animal, never()).click(anyString());
    }

    /** Demon Slayer leaves bones behind: from nine on, burying them one by one failed the step. */
    @Test
    public void manyBonesAreBuriedOneByOneWithoutAFailure() {
        int[] bones = carryBones(12);

        for (int bone = 0; bone < 12; bone++) {
            assertEquals(StepExecutor.Result.WORKING, executor.execute(step));
            assertEquals("Buried bones", executor.status());
        }
        assertEquals(0, bones[0]);
    }

    private int[] carryBones(int count) {
        int[] bones = {count};
        inventory.when(() -> Rs2Inventory.hasItem(ItemID.BONES)).thenAnswer(i -> bones[0] > 0);
        inventory.when(() -> Rs2Inventory.count(ItemID.BONES)).thenAnswer(i -> bones[0]);
        inventory.when(() -> Rs2Inventory.interact(ItemID.BONES, "Bury")).thenAnswer(i -> bones[0]-- > 0);
        return bones;
    }

    /** Rs2Player.isInCombat stays true for ten seconds after the last hit; the next cow need not wait for that. */
    @Test
    public void theNextAnimalIsAttackedAsSoonAsTheLastOneIsGone() {
        style = 1;
        player.when(Rs2Player::isInCombat).thenReturn(true);
        player.when(Rs2Player::isInteracting).thenReturn(false);

        executor.execute(step);

        Mockito.verify(animal).click("Attack");
    }

    @Test
    public void doneWhenAllThreeReachTheTarget() {
        levels.put(Skill.STRENGTH, 20);
        levels.put(Skill.DEFENCE, 21);

        assertEquals(StepExecutor.Result.DONE, executor.execute(step));
    }

    @Test
    public void lowHitpointsRestInsteadOfAttacking() {
        style = 1;
        levels.put(Skill.HITPOINTS, TrainMeleeExecutor.REST_BELOW_HITPOINTS - 1);

        assertEquals(StepExecutor.Result.WORKING, executor.execute(step));

        Mockito.verify(animal, never()).click(anyString());
        levels.put(Skill.HITPOINTS, 6);
        executor.execute(step);
        assertEquals("Attacking a cow for Strength with 6 hitpoints", executor.status());
    }

    @Test
    public void lowLevelsFightChickensAndHigherOnesCows() {
        style = 1;
        player.when(Rs2Player::getWorldLocation).thenReturn(TrainMeleeExecutor.CHICKEN_PEN);
        tile.when(() -> Rs2Tile.isTileReachable(TrainMeleeExecutor.CHICKEN_PEN)).thenReturn(true);
        levels.put(Skill.STRENGTH, 5);

        executor.execute(step);

        Mockito.verify(animal).click("Attack");
        Mockito.verify(npcQuery, Mockito.atLeastOnce()).withName("Chicken");
        Mockito.verify(npcQuery, never()).withName("Cow");
    }

    @Test
    public void fromLevelTenTheTrainedSkillFightsCows() {
        style = 1;

        executor.execute(step);

        Mockito.verify(animal).click("Attack");
        Mockito.verify(npcQuery, Mockito.atLeastOnce()).withName("Cow");
        Mockito.verify(npcQuery, never()).withName("Chicken");
    }

    @Test
    public void feathersArePickedUpEvenWithAFullInventoryWhenSomeAreCarried() {
        carried.put(ItemID.FEATHER, 3);
        full = true;
        ground.add(ItemID.FEATHER);

        kill(TrainMeleeExecutor.KILLS_PER_ROUND);
        executor.execute(step);

        assertEquals("Picked up feathers", executor.status());
        assertEquals(4, (int) carried.get(ItemID.FEATHER));
    }

    @Test
    public void aPickUpThatGainsNothingIsAFailedAttemptNotSuccess() {
        ground.add(ItemID.FEATHER);
        picksLand = false;

        kill(TrainMeleeExecutor.KILLS_PER_ROUND);
        executor.execute(step);

        assertEquals("Could not pick up the feathers (1/" + TrainMeleeExecutor.MAX_FAILED_ATTEMPTS + ")",
                executor.status());
    }

    /** Run 2026-12-22: a stack stays one slot, so every pick after the first waited three seconds and "failed". */
    @Test
    public void aGrowingStackOfFeathersIsAPickUpThatLanded() {
        ground.addAll(List.of(ItemID.FEATHER, ItemID.FEATHER));

        kill(TrainMeleeExecutor.KILLS_PER_ROUND);
        executor.execute(step);
        executor.execute(step);

        assertEquals("Picked up feathers", executor.status());
        assertEquals(2, (int) carried.get(ItemID.FEATHER));
    }

    @Test
    public void lootIsLeftUntilTheThirdKill() {
        ground.addAll(List.of(ItemID.BONES, ItemID.BONES));

        kill(TrainMeleeExecutor.KILLS_PER_ROUND - 1);
        executor.execute(step);

        assertEquals("Attacking a cow for Strength with 15 hitpoints", executor.status());
        assertEquals(2, ground.size());
    }

    /** Other players leave their drops: the round ends anyway, the bones are buried and the fight goes on. */
    @Test
    public void aFieldFullOfDropsDoesNotKeepTheTrainingFromFighting() {
        ground.addAll(java.util.Collections.nCopies(50, ItemID.BONES));

        kill(TrainMeleeExecutor.KILLS_PER_ROUND);
        int actions = 0;
        while (!inCombat && actions < 100) {
            executor.execute(step);
            actions++;
        }

        assertEquals(50 - TrainMeleeExecutor.MAX_PICKS, ground.size());
        assertEquals("all bones buried", 0, carried.getOrDefault(ItemID.BONES, 0).intValue());
        assertEquals(TrainMeleeExecutor.MAX_PICKS * 2 + 1, actions);
    }

    @Test
    public void aSlowLootRoundEndsOnTime() {
        ground.addAll(java.util.Collections.nCopies(50, ItemID.FEATHER));

        kill(TrainMeleeExecutor.KILLS_PER_ROUND);
        executor.execute(step);
        nanos += java.util.concurrent.TimeUnit.SECONDS.toNanos(TrainMeleeExecutor.ROUND_SECONDS);
        executor.execute(step);

        assertEquals("Attacking a cow for Strength with 15 hitpoints", executor.status());
        assertEquals(49, ground.size());
    }

    /** The drop lies there only once the dead animal is gone: the last kill of a round is waited for. */
    @Test
    public void onlyTheLastKillOfARoundIsWaitedFor() {
        style = 1;
        for (int kill = 1; kill < TrainMeleeExecutor.KILLS_PER_ROUND; kill++) {
            fightUntilItDies();
            assertEquals("Attacking a cow for Strength with 15 hitpoints", executor.status());
        }
        fightUntilItDies();
        assertEquals("Waiting for the cow's drop", executor.status());

        when(npcQuery.nearestOnClientThread(anyInt())).thenReturn(null);
        executor.execute(step);
        assertEquals("Attacking a cow for Strength with 15 hitpoints", executor.status());
    }

    /** One dying animal seen for several ticks is one kill. */
    @Test
    public void aDyingAnimalCountsOnce() {
        ground.add(ItemID.BONES);
        style = 1;
        when(animal.click("Attack")).thenReturn(false);
        fightUntilItDies();
        for (int tick = 0; tick < 5; tick++) {
            executor.execute(step);
        }
        // Counted per tick this would be a full round by now, looted once the corpse is gone.
        when(npcQuery.nearestOnClientThread(anyInt())).thenReturn(null);
        executor.execute(step);

        assertEquals(1, ground.size());
    }

    /** One tick facing the animal, one with it dead beside the player. */
    private void fightUntilItDies() {
        inCombat = true;
        executor.execute(step);
        inCombat = false;
        when(npcQuery.nearestOnClientThread(anyInt())).thenReturn(mock(Rs2NpcModel.class));
        executor.execute(step);
    }

    /** Kills this many; the last one is gone, so its drop lies there. */
    private void kill(int kills) {
        style = 1;
        for (int kill = 0; kill < kills; kill++) {
            fightUntilItDies();
        }
        inCombat = false;
        when(npcQuery.nearestOnClientThread(anyInt())).thenReturn(null);
    }

    /** After a quest talk the player still faces that NPC; that is no fight to wait out. */
    @Test
    public void facingSomeoneAwayFromThePenDoesNotHoldUpTheWalk() {
        style = 1;
        player.when(Rs2Player::isInteracting).thenReturn(true);
        player.when(Rs2Player::getWorldLocation).thenReturn(TrainMeleeExecutor.COW_PEN.dy(40));
        walker.when(() -> Rs2Walker.walkStep(any(), anyInt())).thenReturn(WalkerState.MOVING);

        executor.execute(step);

        assertEquals("Walking to the cow pen", executor.status());
    }

    /** The click is taken and the target set, but no hit ever falls ("I can't reach that"). */
    @Test
    public void attacksThatNeverHitEndTheStepAsFailed() {
        style = 1;

        StepExecutor.Result result = StepExecutor.Result.WORKING;
        for (int tick = 0; tick < 500 && result == StepExecutor.Result.WORKING; tick++) {
            inCombat = false; // the target set by the last click is dropped again
            result = executor.execute(step);
        }

        assertEquals(StepExecutor.Result.FAILED, result);
    }

    @Test
    public void facingAnAnimalForeverWithoutAHitEndsTheStepAsFailed() {
        style = 1;
        inCombat = true;

        assertEquals(StepExecutor.Result.FAILED, runUntilOver());
    }

    @Test
    public void aLongFightWithHitsIsNoFailure() {
        style = 1;
        inCombat = true;
        player.when(Rs2Player::isInCombat).thenReturn(true);

        assertEquals(StepExecutor.Result.WORKING, runUntilOver());
    }

    private StepExecutor.Result runUntilOver() {
        StepExecutor.Result result = StepExecutor.Result.WORKING;
        for (int tick = 0; tick < 2000 && result == StepExecutor.Result.WORKING; tick++) {
            result = executor.execute(step);
        }
        return result;
    }
}
