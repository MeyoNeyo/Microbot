package net.runelite.client.plugins.microbot.f2pascent;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import java.util.stream.IntStream;
import net.runelite.api.Skill;
import net.runelite.api.TileItem;
import net.runelite.api.coords.WorldPoint;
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
import net.runelite.client.plugins.microbot.util.bank.Rs2Bank;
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
    private static final String ATTACKING = "Attacking a chicken for Strength with 15 hitpoints";
    private final Step step = new Step(F2pRoute.MELEE_20, "Melee", Step.Kind.TRAIN, Requirements.bankKnown(), List.of());
    private final TrainMeleeExecutor executor = new TrainMeleeExecutor(
            Map.of(Skill.STRENGTH, 20, Skill.ATTACK, 20, Skill.DEFENCE, 20), 0, () -> this.nanos, this::look);
    private final Rs2NpcCache npcs = mock(Rs2NpcCache.class);
    private final Rs2NpcQueryable npcQuery = mock(Rs2NpcQueryable.class, RETURNS_SELF);
    private final Rs2NpcModel animal = mock(Rs2NpcModel.class);
    private final Rs2TileItemCache items = mock(Rs2TileItemCache.class);
    private final Rs2TileItemQueryable itemQuery = mock(Rs2TileItemQueryable.class, RETURNS_SELF);

    private final Map<Skill, Integer> levels = new EnumMap<>(Map.of(Skill.ATTACK, 20, Skill.STRENGTH, 12,
            Skill.DEFENCE, 15, Skill.HITPOINTS, 15, Skill.PRAYER, 1));
    private int style;
    /** Facing a living chicken. */
    private boolean fighting;
    private boolean attacksLand = true;
    private boolean targetLost;
    private boolean targetKilled;
    private boolean clientAnswers = true;
    /** Where a chicken is falling; null when none is. */
    private WorldPoint corpse;
    private WorldPoint here = TrainMeleeExecutor.CHICKEN_PEN;
    private long nanos;
    private boolean full;
    private boolean picksLand = true;
    private int prayerXp;
    private int xpPerBone = 4;
    /** On the ground, nearest first, and what is carried (id to quantity). */
    private final List<Rs2TileItemModel> ground = new ArrayList<>();
    private int[] queriedIds = {};
    private Predicate<Rs2TileItemModel> queried = item -> true;
    private final Map<Integer, Integer> carried = new HashMap<>();
    private MockedStatic<Microbot> microbot;
    private MockedStatic<Rs2Player> player;
    private MockedStatic<Rs2Inventory> inventory;
    private MockedStatic<Rs2Widget> widget;
    private MockedStatic<Rs2Tab> tab;
    private MockedStatic<Rs2Tile> tile;
    private MockedStatic<Rs2Walker> walker;
    private MockedStatic<Global> global;
    private MockedStatic<Rs2Bank> bank;

    @Before
    public void setUp() {
        when(npcs.query()).thenReturn(npcQuery);
        when(npcQuery.nearestReachableOnClientThread()).thenReturn(animal);
        when(animal.click("Attack")).thenAnswer(i -> {
            fighting = attacksLand;
            return true;
        });
        when(items.query()).thenReturn(itemQuery);
        when(items.getStream()).thenAnswer(i -> ground.stream());
        when(itemQuery.withIds(any(int[].class))).thenAnswer(i -> {
            queriedIds = IntStream.range(0, i.getArguments().length).map(n -> i.<Integer>getArgument(n)).toArray();
            return itemQuery;
        });
        when(itemQuery.where(any())).thenAnswer(i -> {
            queried = i.getArgument(0);
            return itemQuery;
        });
        when(itemQuery.nearestReachableOnClientThread()).thenAnswer(i -> ground.stream()
                .filter(item -> IntStream.of(queriedIds).anyMatch(id -> id == item.getId()))
                .filter(queried).findFirst().orElse(null));
        microbot = Mockito.mockStatic(Microbot.class);
        microbot.when(Microbot::getRs2NpcCache).thenReturn(npcs);
        microbot.when(Microbot::getRs2TileItemCache).thenReturn(items);
        microbot.when(() -> Microbot.getVarbitPlayerValue(VarPlayerID.COM_MODE)).thenAnswer(i -> style);
        player = Mockito.mockStatic(Rs2Player.class);
        player.when(() -> Rs2Player.getRealSkillLevel(any(Skill.class))).thenAnswer(i -> levels.get(i.<Skill>getArgument(0)));
        player.when(() -> Rs2Player.getBoostedSkillLevel(Skill.HITPOINTS)).thenAnswer(i -> levels.get(Skill.HITPOINTS));
        player.when(Rs2Player::getWorldLocation).thenAnswer(i -> here);
        inventory = Mockito.mockStatic(Rs2Inventory.class);
        inventory.when(() -> Rs2Inventory.itemQuantity(anyInt()))
                .thenAnswer(i -> carried.getOrDefault(i.<Integer>getArgument(0), 0));
        // Slots, as in the game: a stack is one.
        inventory.when(() -> Rs2Inventory.count(ItemID.FEATHER)).thenAnswer(i -> carried.containsKey(ItemID.FEATHER) ? 1 : 0);
        inventory.when(() -> Rs2Inventory.hasItem(ItemID.FEATHER)).thenAnswer(i -> carried.containsKey(ItemID.FEATHER));
        inventory.when(() -> Rs2Inventory.count(ItemID.BONES)).thenAnswer(i -> carried.getOrDefault(ItemID.BONES, 0));
        inventory.when(() -> Rs2Inventory.interact(ItemID.BONES, "Bury"))
                .thenAnswer(i -> {
                    prayerXp += xpPerBone;
                    return carried.merge(ItemID.BONES, -1, Integer::sum) >= 0;
                });
        inventory.when(Rs2Inventory::isFull).thenAnswer(i -> full);
        widget = Mockito.mockStatic(Rs2Widget.class);
        widget.when(() -> Rs2Widget.clickWidget(InterfaceID.CombatInterface._1)).thenAnswer(i -> {
            style = 1;
            return true;
        });
        tab = Mockito.mockStatic(Rs2Tab.class);
        tile = Mockito.mockStatic(Rs2Tile.class);
        tile.when(() -> Rs2Tile.isTileReachable(TrainMeleeExecutor.CHICKEN_PEN)).thenReturn(true);
        walker = Mockito.mockStatic(Rs2Walker.class);
        bank = Mockito.mockStatic(Rs2Bank.class);
        global = Mockito.mockStatic(Global.class);
        global.when(() -> Global.sleepUntil(any(BooleanSupplier.class), anyInt()))
                .thenAnswer(i -> i.<BooleanSupplier>getArgument(0).getAsBoolean());
    }

    @After
    public void tearDown() {
        global.close();
        bank.close();
        walker.close();
        tile.close();
        tab.close();
        widget.close();
        inventory.close();
        player.close();
        microbot.close();
    }

    private Optional<PenSight> look(WorldPoint lastKill, Rs2NpcModel target) {
        WorldPoint beside = corpse != null && corpse.distanceTo(here) <= PenSight.DEATH_DISTANCE ? corpse : null;
        return clientAnswers ? Optional.of(new PenSight(new EnumMap<>(levels), levels.get(Skill.HITPOINTS), prayerXp, fighting,
                targetLost, targetKilled && target != null, beside, corpse != null && corpse.equals(lastKill))) : Optional.empty();
    }

    /** An item on the ground that is carried once taken. */
    private Rs2TileItemModel drop(int id, WorldPoint at) {
        Rs2TileItemModel item = mock(Rs2TileItemModel.class);
        TileItem tileItem = mock(TileItem.class);
        when(item.getId()).thenReturn(id);
        when(item.getTileItem()).thenReturn(tileItem);
        when(item.getWorldLocation()).thenReturn(at);
        when(item.click("Take")).thenAnswer(i -> {
            if (picksLand) {
                ground.remove(item);
                carried.merge(id, 1, Integer::sum);
            }
            return true;
        });
        ground.add(item);
        return item;
    }

    private void drops(int count, int id) {
        for (int i = 0; i < count; i++) {
            drop(id, TrainMeleeExecutor.CHICKEN_PEN);
        }
    }

    private void pass(long millis) {
        nanos += TimeUnit.MILLISECONDS.toNanos(millis);
    }

    private String tick() {
        executor.execute(step);
        return executor.status();
    }

    /** The user's plan for the giant frogs: the first bones are for sale, only then Prayer. */
    @Test
    public void bonesToSellAreBankedBeforeAnyIsBuried() {
        TrainMeleeExecutor saver = new TrainMeleeExecutor(new TrainMeleeExecutor.Place(TrainMeleeExecutor.CHICKEN_PEN, "Chicken",
                ItemID.BONES, TrainMeleeExecutor.LOOT, 2, 5, 31, 0, 0, true), Map.of(Skill.STRENGTH, 20), 5, () -> this.nanos, this::look);
        style = 1;
        boolean[] open = new boolean[1];
        int[] banked = {0};
        bank.when(Rs2Bank::isOpen).thenAnswer(i -> open[0]);
        bank.when(Rs2Bank::closeBank).thenAnswer(i -> !(open[0] = false));
        bank.when(Rs2Bank::walkToBankAndUseBank).thenAnswer(i -> open[0] = true);
        bank.when(() -> Rs2Bank.count(ItemID.BONES)).thenAnswer(i -> banked[0]);
        bank.when(() -> Rs2Bank.depositAll(ItemID.BONES)).thenAnswer(i -> {
            banked[0] += carried.remove(ItemID.BONES);
            return true;
        });

        carried.put(ItemID.BONES, 4);
        saver.execute(step);
        assertEquals("not a load yet, and not buried", 4, (int) carried.get(ItemID.BONES));

        fighting = false;
        carried.put(ItemID.BONES, 5);
        for (int tick = 0; tick < 4 && banked[0] == 0; tick++) {
            pass(4000);
            saver.execute(step);
        }
        assertEquals(5, banked[0]);
        assertEquals(0, prayerXp);

        carried.put(ItemID.BONES, 1);
        for (int tick = 0; tick < 4 && prayerXp == 0; tick++) {
            pass(4000);
            fighting = false;
            saver.execute(step);
        }
        assertEquals("the next ones are for Prayer", 4, prayerXp);
    }

    @Test
    public void trainsInRoundsOfFiveStrengthFirst() {
        levels.putAll(Map.of(Skill.STRENGTH, 1, Skill.ATTACK, 1, Skill.DEFENCE, 1));
        assertEquals(Skill.STRENGTH, executor.skillToTrain(levels).orElseThrow());
        levels.put(Skill.STRENGTH, 5);
        assertEquals(Skill.ATTACK, executor.skillToTrain(levels).orElseThrow());
        levels.put(Skill.ATTACK, 5);
        assertEquals(Skill.DEFENCE, executor.skillToTrain(levels).orElseThrow());
        levels.put(Skill.DEFENCE, 5);
        assertEquals("the next round starts with Strength again", Skill.STRENGTH, executor.skillToTrain(levels).orElseThrow());
    }

    @Test
    public void aSkillAtItsOwnTargetSitsOutTheLaterRounds() {
        TrainMeleeExecutor beforeVampyre = new TrainMeleeExecutor(F2pRoute.MELEE_20_TARGETS, 0);
        levels.putAll(Map.of(Skill.STRENGTH, 15, Skill.ATTACK, 15, Skill.DEFENCE, 15));
        assertEquals(Skill.STRENGTH, beforeVampyre.skillToTrain(levels).orElseThrow());
        levels.put(Skill.STRENGTH, 20);
        assertEquals("Attack stops at 15 before Vampyre Slayer", Skill.DEFENCE, beforeVampyre.skillToTrain(levels).orElseThrow());
        levels.put(Skill.DEFENCE, 20);
        assertTrue(beforeVampyre.skillToTrain(levels).isEmpty());
    }

    @Test
    public void setsTheStyleFirstThenAttacksAChicken() {
        assertEquals(StepExecutor.Result.WORKING, executor.execute(step));
        assertEquals(1, style);
        Mockito.verify(animal, never()).click(anyString());

        assertEquals(StepExecutor.Result.WORKING, executor.execute(step));
        Mockito.verify(animal).click("Attack");
    }

    /** Demon Slayer leaves bones behind: from nine on, burying them one by one failed the step. */
    @Test
    public void manyBonesAreBuriedOneByOneBeforeTheNextChickenWithoutAFailure() {
        style = 1;
        carried.put(ItemID.BONES, 12);

        for (int bone = 0; bone < 12; bone++) {
            assertEquals("Burying the bones", tick());
            assertEquals(11 - bone, (int) carried.get(ItemID.BONES));
            Mockito.verify(animal, never()).click(anyString());
        }

        assertEquals(0, (int) carried.get(ItemID.BONES));
        assertEquals(ATTACKING, tick());
    }

    /** Run 2026-12-22: 65 of 238 bones were clicked before the game was ready for them, three seconds each. */
    @Test
    public void theNextActionWaitsUntilThePrayerXpShowsTheBoneIsBuried() {
        style = 1;
        carried.put(ItemID.BONES, 3);
        xpPerBone = 0;
        tick();
        pass(1000);
        tick();
        assertEquals("gone from the inventory, but no experience yet", 2, (int) carried.get(ItemID.BONES));

        prayerXp += 4;
        xpPerBone = 4;
        tick();
        assertEquals("the experience came: the next one at once", 1, (int) carried.get(ItemID.BONES));
        tick();
        assertEquals(0, (int) carried.get(ItemID.BONES));
        assertEquals("the last one is buried: the next action at once", ATTACKING, tick());
    }

    /** Runs of 2026-12-26: a click that reached the game within a tick of the last burial was ignored, three seconds each. */
    @Test
    public void theNextBoneIsNotClickedWhileTheGameStillIgnoresIt() {
        style = 1;
        List<Long> clickedAt = new ArrayList<>();
        inventory.when(() -> Rs2Inventory.interact(ItemID.BONES, "Bury")).thenAnswer(i -> {
            clickedAt.add(TimeUnit.NANOSECONDS.toMillis(nanos));
            prayerXp += xpPerBone;
            return carried.merge(ItemID.BONES, -1, Integer::sum) >= 0;
        });
        global.when(() -> Global.sleepUntil(any(BooleanSupplier.class), anyInt())).thenAnswer(i -> {
            BooleanSupplier until = i.getArgument(0);
            for (int waited = 0; waited < i.<Integer>getArgument(1) && !until.getAsBoolean(); waited += 10) {
                pass(10);
            }
            return until.getAsBoolean();
        });

        carried.put(ItemID.BONES, 2); // after the stubs: making them runs the old answer once
        tick();
        assertEquals("nothing was buried yet: no wait", 0L, (long) clickedAt.get(0));
        tick();

        assertEquals(List.of(0L, 250L), clickedAt);
    }

    /** Rs2Player.isInCombat stays true for ten seconds after the last hit; the next chicken need not wait for that. */
    @Test
    public void theNextAnimalIsAttackedAsSoonAsTheLastOneIsGone() {
        style = 1;
        player.when(Rs2Player::isInCombat).thenReturn(true);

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
        assertFalse("resting has no hurry", executor.quick());
        levels.put(Skill.HITPOINTS, 6);
        executor.execute(step);
        assertEquals("Attacking a chicken for Strength with 6 hitpoints", executor.status());
    }

    /** Cows cost so many hitpoints that a quarter of the time went to resting (run 2026-12-22). */
    @Test
    public void everyLevelIsTrainedOnChickens() {
        style = 1;
        for (int level : new int[] {5, 10, 19}) {
            levels.putAll(Map.of(Skill.STRENGTH, level, Skill.ATTACK, 20, Skill.DEFENCE, 20));
            executor.stop();
            fighting = false;
            assertEquals(ATTACKING, tick());
        }

        Mockito.verify(npcQuery, Mockito.atLeastOnce()).withName("Chicken");
        Mockito.verify(npcQuery, never()).withName("Cow");
    }

    @Test
    public void feathersArePickedUpEvenWithAFullInventoryWhenSomeAreCarried() {
        carried.put(ItemID.FEATHER, 3);
        full = true;
        drops(1, ItemID.BONES);
        drops(1, ItemID.FEATHER);

        kill(TrainMeleeExecutor.KILLS_PER_ROUND);

        assertEquals("Picking up the feathers", executor.status());
        assertEquals(4, (int) carried.get(ItemID.FEATHER));
    }

    @Test
    public void aPickUpThatShowsNothingIsAFailedAttemptAfterItsTimeLimit() {
        drops(1, ItemID.FEATHER);
        picksLand = false;
        kill(TrainMeleeExecutor.KILLS_PER_ROUND);

        pass(TrainMeleeExecutor.TIMEOUT_MS - 1);
        assertEquals("Picking up the feathers", tick());
        assertTrue(executor.quick());
        pass(1);

        assertEquals("Could not pick up the feathers (1/" + TrainMeleeExecutor.MAX_FAILED_ATTEMPTS + ")", tick());
        assertFalse("a miss gets its pause", executor.quick());
    }

    /** Run 2026-12-22: five such clicks in a row; eight would have ended the whole step. */
    @Test
    public void lootBehindAPanelIsLeftWithoutCountingAsAFailure() {
        List<Rs2TileItemModel> covered = List.of(drop(ItemID.FEATHER, TrainMeleeExecutor.CHICKEN_PEN),
                drop(ItemID.BONES, TrainMeleeExecutor.CHICKEN_PEN));
        covered.forEach(item -> Mockito.doReturn(false).when(item).click("Take"));
        drops(1, ItemID.BONES);

        kill(TrainMeleeExecutor.KILLS_PER_ROUND);
        assertEquals("Leaving the feathers, they cannot be clicked", executor.status());
        assertFalse(executor.missed());
        assertEquals("Leaving the bones, they cannot be clicked", tick());
        assertEquals("Picking up the bones", tick());
        tick();

        covered.forEach(item -> Mockito.verify(item, times(1)).click("Take"));
    }

    /** Run 2026-12-25T23-14-07: twice in two minutes; on its own tile a drop is in the middle of the view. */
    @Test
    public void lootBehindAPanelIsWalkedUpToAndTakenFromItsOwnTile() {
        WorldPoint at = TrainMeleeExecutor.CHICKEN_PEN.dx(2);
        Rs2TileItemModel covered = drop(ItemID.FEATHER, at);
        Mockito.doAnswer(i -> {
            if (here.equals(at)) {
                ground.remove(covered);
                carried.merge(ItemID.FEATHER, 1, Integer::sum);
            }
            return here.equals(at);
        }).when(covered).click("Take");
        walker.when(() -> Rs2Walker.walkTo(at, 0)).thenAnswer(i -> {
            here = at;
            return true;
        });

        kill(TrainMeleeExecutor.KILLS_PER_ROUND);
        assertEquals("Walked up to the feathers that could not be clicked", executor.status());
        assertFalse(executor.missed());
        tick();

        assertEquals(1, (int) carried.get(ItemID.FEATHER));
    }

    /** Run 2026-12-26T00-47-19: the walk took 14 seconds, the round was over and the bones were left behind. */
    @Test
    public void theWalkUpToLootDoesNotUseUpTheRound() {
        WorldPoint at = TrainMeleeExecutor.CHICKEN_PEN.dx(4);
        Rs2TileItemModel covered = drop(ItemID.FEATHER, at);
        Mockito.doAnswer(i -> {
            if (here.equals(at)) {
                ground.remove(covered);
                carried.merge(ItemID.FEATHER, 1, Integer::sum);
            }
            return here.equals(at);
        }).when(covered).click("Take");
        walker.when(() -> Rs2Walker.walkTo(at, TrainMeleeExecutor.IN_VIEW)).thenAnswer(i -> {
            here = at;
            nanos += TimeUnit.SECONDS.toNanos(TrainMeleeExecutor.ROUND_SECONDS + 4);
            return true;
        });

        kill(TrainMeleeExecutor.KILLS_PER_ROUND);
        assertEquals("Walked up to the feathers that could not be clicked", executor.status());
        tick();

        assertEquals(1, (int) carried.getOrDefault(ItemID.FEATHER, 0));
    }

    @Test
    public void lootBehindAPanelThatCannotBeWalkedToIsLeft() {
        Rs2TileItemModel covered = drop(ItemID.FEATHER, TrainMeleeExecutor.CHICKEN_PEN.dx(2));
        Mockito.doReturn(false).when(covered).click("Take");

        kill(TrainMeleeExecutor.KILLS_PER_ROUND);
        assertEquals("Leaving the feathers, they cannot be clicked", executor.status());
        tick();

        Mockito.verify(covered, times(1)).click("Take");
    }

    /** The camera has turned or the player moved by then: it may well be in view. */
    @Test
    public void lootThatWasCoveredIsTriedAgainInTheNextRound() {
        Rs2TileItemModel covered = drop(ItemID.FEATHER, TrainMeleeExecutor.CHICKEN_PEN);
        Mockito.doReturn(false).when(covered).click("Take");
        kill(TrainMeleeExecutor.KILLS_PER_ROUND);
        corpse = null;
        pass(TimeUnit.SECONDS.toMillis(TrainMeleeExecutor.ROUND_SECONDS));
        tick();
        assertTrue("the round is over", fighting);

        kill(TrainMeleeExecutor.KILLS_PER_ROUND);

        Mockito.verify(covered, times(2)).click("Take");
    }

    /** Someone else was first: no failure and no three seconds of waiting. */
    @Test
    public void anItemTakenBySomeoneElseIsLeftAtOnce() {
        Rs2TileItemModel stolen = drop(ItemID.FEATHER, TrainMeleeExecutor.CHICKEN_PEN);
        Mockito.doReturn(true).when(stolen).click("Take");
        drops(1, ItemID.BONES);
        kill(TrainMeleeExecutor.KILLS_PER_ROUND);
        assertEquals("Picking up the feathers", executor.status());

        ground.remove(stolen);
        tick();
        pass(PendingAction.GONE_HOLDS_MS);

        assertEquals("Picking up the bones", tick());
        assertFalse(executor.missed());
    }

    /** The item cache is a game tick old at most: what was just taken may still be in it. */
    @Test
    public void anItemJustTakenIsNotClickedAgain() {
        Rs2TileItemModel taken = drop(ItemID.FEATHER, TrainMeleeExecutor.CHICKEN_PEN);
        Mockito.doAnswer(i -> carried.merge(ItemID.FEATHER, 1, Integer::sum) > 0).when(taken).click("Take");
        kill(TrainMeleeExecutor.KILLS_PER_ROUND);

        tick();
        tick();

        Mockito.verify(taken, times(1)).click("Take");
    }

    /** Run 2026-12-22: a stack stays one slot, so every pick after the first waited three seconds and "failed". */
    @Test
    public void aGrowingStackOfFeathersIsAPickUpThatLanded() {
        drops(2, ItemID.FEATHER);

        kill(TrainMeleeExecutor.KILLS_PER_ROUND);
        assertEquals("Picking up the feathers", tick());
        tick();

        assertEquals(2, (int) carried.get(ItemID.FEATHER));
        assertFalse(executor.missed());
    }

    /** Asked by the user: the bones are for Prayer 20, after that only the fighting counts. */
    @Test
    public void fromPrayerTwentyOnNothingIsLootedOrBuried() {
        drops(2, ItemID.BONES);
        drops(1, ItemID.FEATHER);
        carried.put(ItemID.BONES, 1);
        levels.put(Skill.PRAYER, TrainMeleeExecutor.PRAYER_TARGET);

        kill(TrainMeleeExecutor.KILLS_PER_ROUND * 2);

        assertEquals(ATTACKING, executor.status());
        assertEquals(3, ground.size());
        assertEquals(1, (int) carried.get(ItemID.BONES));

        levels.put(Skill.PRAYER, TrainMeleeExecutor.PRAYER_TARGET - 1);
        executor.stop();
        fighting = false;
        assertEquals("one level lower it still loots", "Picking up the bones", tick());
    }

    /** Asked by the user: Traiborn wants 25 bones later, so from Prayer 20 they are kept instead of buried. */
    @Test
    public void fromPrayerTwentyOnBonesAreSavedForDemonSlayerUntilThereAreEnough() {
        TrainMeleeExecutor saver = new TrainMeleeExecutor(Map.of(Skill.STRENGTH, 20), F2pRoute.BONES,
                () -> this.nanos, this::look);
        style = 1;
        levels.put(Skill.PRAYER, TrainMeleeExecutor.PRAYER_TARGET);
        carried.put(ItemID.BONES, 4);
        bank.when(() -> Rs2Bank.count(ItemID.BONES)).thenReturn(20);
        drops(1, ItemID.FEATHER);
        drops(3, ItemID.BONES);

        kill(saver, TrainMeleeExecutor.KILLS_PER_ROUND);
        for (int tick = 0; tick < 6; tick++) {
            pass(1000);
            saver.execute(step);
        }

        assertEquals("one more made 25", 5, (int) carried.get(ItemID.BONES));
        assertEquals("the other bones and the feather are left", 3, ground.size());
        assertEquals("none is buried", 0, prayerXp);
    }

    @Test
    public void lootIsLeftUntilTheThirdKill() {
        drops(2, ItemID.BONES);

        kill(TrainMeleeExecutor.KILLS_PER_ROUND - 1);

        assertEquals(ATTACKING, executor.status());
        assertEquals(2, ground.size());
    }

    /** The earlier drops need not wait for the last chicken: it is still falling while they are taken. */
    @Test
    public void earlierDropsAreTakenWhileTheLastChickenFalls() {
        WorldPoint spot = TrainMeleeExecutor.CHICKEN_PEN;
        drops(2, ItemID.BONES);

        kill(TrainMeleeExecutor.KILLS_PER_ROUND);
        assertEquals("in the tick that sees it die", "Picking up the bones", executor.status());
        assertEquals("Picking up the bones", tick());
        assertEquals("nothing left to take yet: bury meanwhile", "Burying the bones", tick());
        assertEquals("Burying the bones", tick());
        assertEquals("Waiting for the chicken's drop", tick());

        // The picking led the player away; the drop of the last kill still counts.
        here = spot.dx(TrainMeleeExecutor.PEN_RADIUS);
        pass(1200);
        assertEquals("Waiting for the chicken's drop", tick());
        corpse = null;
        assertEquals("the drop comes just after the chicken is gone", "Waiting for the chicken's drop", tick());
        drops(1, ItemID.FEATHER);
        assertEquals("Picking up the feathers", tick());
        pass(TimeUnit.NANOSECONDS.toMillis(TrainMeleeExecutor.DROP_GRACE_NANOS));
        assertEquals(ATTACKING, tick());
    }

    @Test
    public void dropsFarFromThePlayerAndTheLastKillAreLeft() {
        drop(ItemID.BONES, TrainMeleeExecutor.CHICKEN_PEN.dx(6));

        kill(TrainMeleeExecutor.KILLS_PER_ROUND);

        assertEquals("Waiting for the chicken's drop", executor.status());
    }

    /** Others' chickens may keep dying on the same spot. */
    @Test
    public void aSpotWhereChickensKeepFallingDoesNotHoldTheRound() {
        kill(TrainMeleeExecutor.KILLS_PER_ROUND);
        for (int second = 0; second < 5; second++) {
            pass(1000);
            tick();
        }

        assertTrue("on to the next chicken", fighting);
    }

    /** Other players leave their drops: the round ends anyway, the bones are buried and the fight goes on. */
    @Test
    public void aFieldFullOfDropsDoesNotKeepTheTrainingFromFighting() {
        drops(50, ItemID.BONES);

        kill(TrainMeleeExecutor.KILLS_PER_ROUND);
        int actions = 1;
        while (!fighting && actions < 100) {
            tick();
            actions++;
        }

        assertEquals(50 - TrainMeleeExecutor.MAX_PICKS, ground.size());
        assertEquals("all bones buried", 0, (int) carried.get(ItemID.BONES));
        assertEquals("no tick between two actions", TrainMeleeExecutor.MAX_PICKS * 2 + 1, actions);
    }

    @Test
    public void aSlowLootRoundEndsOnTime() {
        drops(50, ItemID.FEATHER);

        kill(TrainMeleeExecutor.KILLS_PER_ROUND);
        corpse = null;
        pass(TimeUnit.SECONDS.toMillis(TrainMeleeExecutor.ROUND_SECONDS));

        assertEquals(ATTACKING, tick());
        assertEquals(49, ground.size());
    }

    /** One dying animal seen for several ticks is one kill. */
    @Test
    public void aDyingAnimalCountsOnce() {
        drops(1, ItemID.BONES);
        attacksLand = false;
        targetLost = true; // each attack ends at once, so every few ticks the trainer looks for a kill
        kill(1);
        for (int tick = 0; tick < 20; tick++) {
            pass(PendingAction.GONE_HOLDS_MS);
            assertEquals(StepExecutor.Result.WORKING, executor.execute(step));
        }
        Mockito.verify(animal, Mockito.atLeast(5)).click("Attack");

        // Counted per tick this would be a full round by now.
        assertEquals(1, ground.size());
    }

    /** Fights and kills this many; the last one is still falling, seen in the last tick. */
    private void kill(int kills) {
        kill(executor, kills);
    }

    private void kill(TrainMeleeExecutor trainer, int kills) {
        style = 1;
        for (int kill = 0; kill < kills; kill++) {
            corpse = null;
            fighting = true;
            trainer.execute(step);
            fighting = false;
            corpse = here;
            trainer.execute(step);
        }
    }

    /** Another player was first: on to the next chicken, no three seconds of waiting. */
    @Test
    public void aChickenSomeoneElseFightsIsLeftAtOnce() {
        style = 1;
        attacksLand = false;
        tick();
        targetLost = true;
        tick();
        pass(PendingAction.GONE_HOLDS_MS);

        assertEquals(ATTACKING, tick());

        Mockito.verify(animal, times(2)).click("Attack");
        assertFalse(executor.missed());
    }

    /** In a crowded pen others may be first many times in a row: that is no reason to give up. */
    @Test
    public void losingEveryRaceForAChickenDoesNotFailTheStep() {
        style = 1;
        attacksLand = false;
        targetLost = true;
        for (int tick = 0; tick < 60; tick++) {
            pass(PendingAction.GONE_HOLDS_MS);
            assertEquals(StepExecutor.Result.WORKING, executor.execute(step));
        }
        Mockito.verify(animal, Mockito.atLeast(20)).click("Attack");
    }

    /** One hit can kill it before the first look; it stays in sight dead for a while and is one kill. */
    @Test
    public void aChickenDeadAtTheFirstLookIsOneKill() {
        style = 1;
        attacksLand = false;
        drops(1, ItemID.BONES);
        for (int kill = 1; kill < TrainMeleeExecutor.KILLS_PER_ROUND; kill++) {
            targetKilled = false;
            corpse = null;
            targetLost = true;
            for (int tick = 0; tick < 4 && !ATTACKING.equals(executor.status()); tick++) {
                tick();
            }
            targetKilled = true;
            corpse = here;
            tick();
            assertEquals("not yet a round after kill " + kill, 1, ground.size());
        }
        tick();

        assertEquals("the third kill starts the round", "Picking up the bones", executor.status());
    }

    /** The corpse stays in sight while the loot round goes on: counted again, a new round would follow at once. */
    @Test
    public void aCorpseThatLingersThroughTheLootRoundIsNotCountedAgain() {
        kill(TrainMeleeExecutor.KILLS_PER_ROUND - 1);
        attacksLand = false;
        corpse = null;
        fighting = true;
        tick();
        fighting = false;
        corpse = here;
        targetKilled = true;
        tick();
        Mockito.clearInvocations(animal);
        for (int tick = 0; tick < 20; tick++) {
            pass(1000);
            targetKilled = targetKilled && Mockito.mockingDetails(animal).getInvocations().isEmpty();
            tick();
        }

        Mockito.verify(animal, Mockito.atLeastOnce()).click("Attack");
        drops(1, ItemID.BONES);
        tick();
        assertEquals("no round is due after it", 1, ground.size());
    }

    @Test
    public void isBusyAndQuickWhileAnAttackIsUnderWay() {
        style = 1;
        attacksLand = false;
        tick();
        assertTrue(executor.busy());
        assertTrue(executor.quick());

        executor.stop();
        assertFalse(executor.busy());
    }

    @Test
    public void aClientThatDoesNotAnswerIsWaitedFor() {
        clientAnswers = false;
        assertEquals("Waiting for the client", tick());
        assertFalse(executor.quick());
    }

    @Test
    public void theGateIsPassedOnlyWhenNoChickenCanBeReached() {
        style = 1;
        when(npcQuery.nearestReachableOnClientThread()).thenReturn(null);
        tile.when(() -> Rs2Tile.isTileReachable(TrainMeleeExecutor.CHICKEN_PEN)).thenReturn(false);
        walker.when(() -> Rs2Walker.walkTo(TrainMeleeExecutor.CHICKEN_PEN, 2)).thenReturn(true);

        assertEquals("Went through the gate of the chicken pen", tick());

        tile.when(() -> Rs2Tile.isTileReachable(TrainMeleeExecutor.CHICKEN_PEN)).thenReturn(true);
        assertEquals("Could not attack a chicken (1/" + TrainMeleeExecutor.MAX_FAILED_ATTEMPTS + ")", tick());
    }

    /** After a quest talk the player still faces that NPC; that is no fight to wait out. */
    @Test
    public void facingSomeoneAwayFromThePenDoesNotHoldUpTheWalk() {
        style = 1;
        fighting = true;
        here = TrainMeleeExecutor.CHICKEN_PEN.dy(40);
        walker.when(() -> Rs2Walker.walkStep(any(), anyInt())).thenReturn(WalkerState.MOVING);

        executor.execute(step);

        assertEquals("Walking to the chicken pen", executor.status());
        assertFalse("the walk is counted in ticks of the normal pace", executor.quick());
    }

    /** The click is taken and the target set, but no hit ever falls ("I can't reach that"). */
    @Test
    public void attacksThatNeverHitEndTheStepAsFailed() {
        style = 1;

        StepExecutor.Result result = StepExecutor.Result.WORKING;
        for (int tick = 0; tick < 500 && result == StepExecutor.Result.WORKING; tick++) {
            fighting = tick % 2 == 0; // the target set by a click is dropped again
            result = executor.execute(step);
        }

        assertEquals(StepExecutor.Result.FAILED, result);
    }

    @Test
    public void facingAnAnimalForeverWithoutAHitEndsTheStepAsFailed() {
        style = 1;
        fighting = true;

        assertEquals(StepExecutor.Result.FAILED, runUntilOver());
    }

    @Test
    public void aLongFightWithHitsIsNoFailure() {
        style = 1;
        fighting = true;
        player.when(Rs2Player::isInCombat).thenReturn(true);

        assertEquals(StepExecutor.Result.WORKING, runUntilOver());
    }

    private StepExecutor.Result runUntilOver() {
        StepExecutor.Result result = StepExecutor.Result.WORKING;
        for (int tick = 0; tick < 2000 && result == StepExecutor.Result.WORKING; tick++) {
            pass(100);
            result = executor.execute(step);
        }
        return result;
    }
}
