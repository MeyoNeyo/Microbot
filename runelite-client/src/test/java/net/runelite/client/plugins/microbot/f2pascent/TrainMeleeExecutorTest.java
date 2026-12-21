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

import java.util.EnumMap;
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
import net.runelite.client.plugins.microbot.api.tileitem.Rs2TileItemCache;
import net.runelite.client.plugins.microbot.api.tileitem.Rs2TileItemQueryable;
import net.runelite.client.plugins.microbot.util.Global;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import net.runelite.client.plugins.microbot.util.player.Rs2Player;
import net.runelite.client.plugins.microbot.util.tabs.Rs2Tab;
import net.runelite.client.plugins.microbot.util.tile.Rs2Tile;
import net.runelite.client.plugins.microbot.util.walker.Rs2Walker;
import net.runelite.client.plugins.microbot.util.widget.Rs2Widget;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

public class TrainMeleeExecutorTest {
    private final Step step = new Step(F2pRoute.MELEE_20, "Melee", Step.Kind.TRAIN, Requirements.bankKnown(), List.of());
    private final TrainMeleeExecutor executor = new TrainMeleeExecutor(20);
    private final Rs2NpcCache npcs = mock(Rs2NpcCache.class);
    private final Rs2NpcQueryable npcQuery = mock(Rs2NpcQueryable.class, RETURNS_SELF);
    private final Rs2TileItemCache items = mock(Rs2TileItemCache.class);
    private final Rs2TileItemQueryable itemQuery = mock(Rs2TileItemQueryable.class, RETURNS_SELF);

    private final Map<Skill, Integer> levels = new EnumMap<>(Map.of(Skill.ATTACK, 20, Skill.STRENGTH, 12,
            Skill.DEFENCE, 15, Skill.HITPOINTS, 15));
    private int style;
    private boolean inCombat;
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
        when(npcQuery.interact(anyString())).thenAnswer(i -> inCombat = true);
        when(items.query()).thenReturn(itemQuery);
        when(itemQuery.interact(anyString())).thenReturn(false);
        microbot = Mockito.mockStatic(Microbot.class);
        microbot.when(Microbot::getRs2NpcCache).thenReturn(npcs);
        microbot.when(Microbot::getRs2TileItemCache).thenReturn(items);
        microbot.when(() -> Microbot.getVarbitPlayerValue(VarPlayerID.COM_MODE)).thenAnswer(i -> style);
        player = Mockito.mockStatic(Rs2Player.class);
        player.when(() -> Rs2Player.getRealSkillLevel(any(Skill.class))).thenAnswer(i -> levels.get(i.<Skill>getArgument(0)));
        player.when(() -> Rs2Player.getBoostedSkillLevel(Skill.HITPOINTS)).thenAnswer(i -> levels.get(Skill.HITPOINTS));
        player.when(Rs2Player::isInCombat).thenAnswer(i -> inCombat);
        player.when(Rs2Player::getWorldLocation).thenReturn(TrainMeleeExecutor.COW_PEN);
        inventory = Mockito.mockStatic(Rs2Inventory.class);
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
        Mockito.verify(npcQuery, never()).interact(anyString());

        assertEquals(StepExecutor.Result.WORKING, executor.execute(step));
        Mockito.verify(npcQuery).interact("Attack");
    }

    @Test
    public void buriesBonesBeforeTheNextCow() {
        inventory.when(() -> Rs2Inventory.hasItem(ItemID.BONES)).thenReturn(true, true, false);
        inventory.when(() -> Rs2Inventory.interact(ItemID.BONES, "Bury")).thenReturn(true);

        assertEquals(StepExecutor.Result.WORKING, executor.execute(step));

        inventory.verify(() -> Rs2Inventory.interact(ItemID.BONES, "Bury"));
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
        levels.put(Skill.HITPOINTS, 2);

        assertEquals(StepExecutor.Result.WORKING, executor.execute(step));

        Mockito.verify(npcQuery, never()).interact(anyString());
    }

    @Test
    public void lowLevelsFightChickensAndHigherOnesCows() {
        style = 1;
        player.when(Rs2Player::getWorldLocation).thenReturn(TrainMeleeExecutor.CHICKEN_PEN);
        tile.when(() -> Rs2Tile.isTileReachable(TrainMeleeExecutor.CHICKEN_PEN)).thenReturn(true);
        levels.put(Skill.STRENGTH, 5);

        executor.execute(step);

        Mockito.verify(npcQuery).withName("Chicken");
    }

    @Test
    public void fromLevelTenTheTrainedSkillFightsCows() {
        style = 1;

        executor.execute(step);

        Mockito.verify(npcQuery).withName("Cow");
    }

    @Test
    public void feathersArePickedUpEvenWithAFullInventoryWhenSomeAreCarried() {
        style = 1;
        inventory.when(Rs2Inventory::isFull).thenReturn(true);
        inventory.when(() -> Rs2Inventory.hasItem(ItemID.FEATHER)).thenReturn(true);
        int[] feathers = {3};
        inventory.when(() -> Rs2Inventory.count(ItemID.FEATHER)).thenAnswer(i -> feathers[0]);
        when(itemQuery.interact(anyString())).thenAnswer(i -> {
            feathers[0] += 2;
            return true;
        });

        assertEquals(StepExecutor.Result.WORKING, executor.execute(step));

        assertEquals("Picked up feathers", executor.status());
        Mockito.verify(npcQuery, never()).interact(anyString());
    }

    @Test
    public void aPickUpThatGainsNothingIsAFailedAttemptNotSuccess() {
        style = 1;
        inventory.when(Rs2Inventory::isFull).thenReturn(true);
        inventory.when(() -> Rs2Inventory.hasItem(ItemID.FEATHER)).thenReturn(true);
        when(itemQuery.interact(anyString())).thenReturn(true);

        executor.execute(step);

        assertEquals("Could not pick up the feathers (1/" + TrainMeleeExecutor.MAX_FAILED_ATTEMPTS + ")",
                executor.status());
    }
}
