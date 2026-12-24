package net.runelite.client.plugins.microbot.f2pascent;

import static org.junit.Assert.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.function.BooleanSupplier;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.api.tileobject.Rs2TileObjectCache;
import net.runelite.client.plugins.microbot.api.tileobject.Rs2TileObjectQueryable;
import net.runelite.client.plugins.microbot.api.tileobject.models.Rs2TileObjectModel;
import net.runelite.client.plugins.microbot.util.Global;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import net.runelite.client.plugins.microbot.util.player.Rs2Player;
import net.runelite.client.plugins.microbot.util.tile.Rs2Tile;
import net.runelite.client.plugins.microbot.util.walker.Rs2Walker;
import net.runelite.client.plugins.microbot.util.walker.WalkerState;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

public class GatherExecutorTest {
    private static final WorldPoint FIELD = new WorldPoint(3189, 3266, 0);

    private final Step step = new Step("gather-onions", "Pick 5 onions", Step.Kind.GATHER,
            Requirements.itemCarried(ItemID.ONION, 5, "Onion"), java.util.List.of());
    private final GatherExecutor executor = new GatherExecutor(FIELD,
            GatherExecutor.Source.object("Onion", "Pick"), ItemID.ONION, 5, "onion");

    private int onions;
    private boolean picks = true;
    private WorldPoint player = new WorldPoint(3190, 3265, 0);
    private final Rs2TileObjectQueryable query = mock(Rs2TileObjectQueryable.class, RETURNS_SELF);
    private MockedStatic<Microbot> microbot;
    private MockedStatic<Rs2Inventory> inventory;
    private MockedStatic<Rs2Player> rs2Player;
    private MockedStatic<Rs2Walker> walker;
    private MockedStatic<Global> global;
    private MockedStatic<Rs2Tile> tile;
    private boolean fieldReachable = true;

    @Before
    public void setUp() {
        Rs2TileObjectCache cache = mock(Rs2TileObjectCache.class);
        when(cache.query()).thenReturn(query);
        when(query.interact(anyString())).thenAnswer(i -> {
            if (picks) {
                onions++;
            }
            return true;
        });
        microbot = Mockito.mockStatic(Microbot.class);
        microbot.when(Microbot::getRs2TileObjectCache).thenReturn(cache);
        inventory = Mockito.mockStatic(Rs2Inventory.class);
        inventory.when(() -> Rs2Inventory.count(ItemID.ONION)).thenAnswer(i -> onions);
        rs2Player = Mockito.mockStatic(Rs2Player.class);
        rs2Player.when(Rs2Player::getWorldLocation).thenAnswer(i -> player);
        walker = Mockito.mockStatic(Rs2Walker.class);
        tile = Mockito.mockStatic(Rs2Tile.class);
        tile.when(() -> Rs2Tile.isTileReachable(any(WorldPoint.class))).thenAnswer(i -> fieldReachable);
        global = Mockito.mockStatic(Global.class);
        // One look at the condition stands in for waiting it out.
        global.when(() -> Global.sleepUntil(any(BooleanSupplier.class), anyInt()))
                .thenAnswer(i -> i.<BooleanSupplier>getArgument(0).getAsBoolean());
    }

    @After
    public void tearDown() {
        tile.close();
        global.close();
        walker.close();
        rs2Player.close();
        inventory.close();
        microbot.close();
    }

    @Test
    public void picksUntilTheInventoryHoldsTheQuantity() {
        for (int pick = 1; pick <= 5; pick++) {
            assertEquals(StepExecutor.Result.WORKING, executor.execute(step));
        }
        assertEquals("onion 5/5", executor.status());
        assertEquals(StepExecutor.Result.DONE, executor.execute(step));
        verify(query, Mockito.atLeastOnce()).withName("Onion");
        verify(query, Mockito.atLeastOnce()).withAction("Pick");
    }

    /**
     * Run of 2026-12-21: next to Fred's sheep pen and the wheat field, within the search radius but
     * outside a shut gate, the picks went nowhere ("Got no grain") until the user opened the gate.
     */
    @Test
    public void aShutGateIsWalkedThroughBeforeTheFirstPick() {
        fieldReachable = false;
        walker.when(() -> Rs2Walker.walkTo(FIELD, GatherExecutor.THROUGH_GATE_DISTANCE)).thenAnswer(i -> {
            fieldReachable = true;
            return true;
        });

        executor.execute(step);

        walker.verify(() -> Rs2Walker.walkTo(FIELD, GatherExecutor.THROUGH_GATE_DISTANCE));
        assertEquals(1, onions);
    }

    @Test
    public void aGateShutBySomeoneElseMidwayIsWalkedThroughAgain() {
        walker.when(() -> Rs2Walker.walkTo(FIELD, GatherExecutor.THROUGH_GATE_DISTANCE)).thenAnswer(i -> {
            fieldReachable = true;
            return true;
        });
        executor.execute(step);
        executor.execute(step);
        walker.verify(() -> Rs2Walker.walkTo(any(WorldPoint.class), anyInt()), never());

        fieldReachable = false;
        executor.execute(step);

        walker.verify(() -> Rs2Walker.walkTo(FIELD, GatherExecutor.THROUGH_GATE_DISTANCE));
        assertEquals(3, onions);
    }

    @Test
    public void aGateThatCannotBePassedIsAFailedAttemptWithoutAPick() {
        fieldReachable = false;
        walker.when(() -> Rs2Walker.walkTo(FIELD, GatherExecutor.THROUGH_GATE_DISTANCE)).thenReturn(false);

        assertEquals(StepExecutor.Result.WORKING, executor.execute(step));

        assertEquals("Could not get past the gate to the onion (1/" + GatherExecutor.MAX_FAILED_ATTEMPTS + ")", executor.status());
        verify(query, never()).interact(anyString());
    }

    @Test
    public void walksToTheSpotFirstWhenFarAway() {
        player = new WorldPoint(3222, 3218, 0);
        walker.when(() -> Rs2Walker.walkStep(FIELD, GatherExecutor.ARRIVE_DISTANCE)).thenReturn(WalkerState.MOVING);

        assertEquals(StepExecutor.Result.WORKING, executor.execute(step));

        assertEquals("Walking to the onion", executor.status());
        verify(query, never()).interact(anyString());
    }

    /** Run of 2026-12-24: a refused walk answered MOVING, UNREACHABLE, MOVING, ... and never failed. */
    @Test
    public void aWalkRefusedEveryOtherTickEndsTheStep() {
        player = new WorldPoint(3103, 3256, 0);
        int[] calls = {0};
        walker.when(() -> Rs2Walker.walkStep(any(WorldPoint.class), anyInt()))
                .thenAnswer(i -> calls[0]++ % 2 == 0 ? WalkerState.MOVING : WalkerState.UNREACHABLE);

        StepExecutor.Result result = StepExecutor.Result.WORKING;
        for (int tick = 0; tick < 100 && result == StepExecutor.Result.WORKING; tick++) {
            result = executor.execute(step);
        }

        assertEquals(StepExecutor.Result.FAILED, result);
    }

    @Test
    public void spotOnAnotherFloorIsWalkedTo() {
        player = new WorldPoint(3189, 3266, 1);
        walker.when(() -> Rs2Walker.walkStep(FIELD, GatherExecutor.ARRIVE_DISTANCE)).thenReturn(WalkerState.MOVING);

        executor.execute(step);

        walker.verify(() -> Rs2Walker.walkStep(FIELD, GatherExecutor.ARRIVE_DISTANCE));
    }

    @Test
    public void arrivingButStillAwayFromTheSpotIsAFailedAttempt() {
        player = new WorldPoint(3222, 3218, 0);
        walker.when(() -> Rs2Walker.walkStep(any(WorldPoint.class), anyInt())).thenReturn(WalkerState.ARRIVED);

        assertEquals(StepExecutor.Result.WORKING, executor.execute(step));

        assertEquals("Could not get to the onion (ARRIVED) (1/5)", executor.status());
    }

    @Test
    public void clicksThatGiveNothingFailAfterFiveAttempts() {
        picks = false;

        for (int attempt = 1; attempt < GatherExecutor.MAX_FAILED_ATTEMPTS; attempt++) {
            assertEquals(StepExecutor.Result.WORKING, executor.execute(step));
        }
        assertEquals(StepExecutor.Result.FAILED, executor.execute(step));
        assertEquals("Got no onion from the Onion (5/5)", executor.status());
    }

    @Test
    public void aPickedCleanSpotIsWaitedOnUntilTheRespawnPatienceRunsOut() {
        long[] now = {1_000};
        GatherExecutor patient = new GatherExecutor(FIELD, GatherExecutor.Source.object("Onion", "Pick"),
                ItemID.ONION, 5, "onion", () -> now[0], () -> false);
        Mockito.doReturn(false).when(query).interact(anyString());

        assertEquals(StepExecutor.Result.WORKING, patient.execute(step));
        now[0] += GatherExecutor.RESPAWN_PATIENCE_MS - 1;
        assertEquals(StepExecutor.Result.WORKING, patient.execute(step));
        assertEquals("Waiting for a Onion to grow back (89 s)", patient.status());
        now[0] += 1;
        assertEquals(StepExecutor.Result.FAILED, patient.execute(step));
        assertEquals("No Onion near the spot for 90 s", patient.status());
    }

    @Test
    public void aSourceThatGrowsBackResetsTheWait() {
        long[] now = {1_000};
        GatherExecutor patient = new GatherExecutor(FIELD, GatherExecutor.Source.object("Onion", "Pick"),
                ItemID.ONION, 5, "onion", () -> now[0], () -> false);
        picks = true;
        Mockito.doReturn(false).when(query).interact(anyString());
        patient.execute(step);
        now[0] += GatherExecutor.RESPAWN_PATIENCE_MS - 1;
        Mockito.doAnswer(i -> {
            onions++;
            return true;
        }).when(query).interact(anyString());
        assertEquals(StepExecutor.Result.WORKING, patient.execute(step));
        Mockito.doReturn(false).when(query).interact(anyString());
        now[0] += 10_000;

        assertEquals(StepExecutor.Result.WORKING, patient.execute(step));
    }

    @Test
    public void aPickedCleanSpotIsLeftForAnotherWorldAfterTenSeconds() {
        long[] now = {1_000};
        int[] hops = {0};
        GatherExecutor hopping = new GatherExecutor(FIELD, GatherExecutor.Source.object("Onion", "Pick"),
                ItemID.ONION, 5, "onion", () -> now[0], () -> ++hops[0] > 0);
        Mockito.doReturn(false).when(query).interact(anyString());

        assertEquals(StepExecutor.Result.WORKING, hopping.execute(step));
        assertEquals(0, hops[0]);
        now[0] += GatherExecutor.HOP_AFTER_MS;
        assertEquals(StepExecutor.Result.WORKING, hopping.execute(step));

        assertEquals(1, hops[0]);
        assertEquals("No Onion left here, hopping world (1/3)", hopping.status());
    }

    @Test
    public void afterThreeHopsItWaitsOutThePatienceThenFails() {
        long[] now = {1_000};
        int[] hops = {0};
        GatherExecutor hopping = new GatherExecutor(FIELD, GatherExecutor.Source.object("Onion", "Pick"),
                ItemID.ONION, 5, "onion", () -> now[0], () -> ++hops[0] > 0);
        Mockito.doReturn(false).when(query).interact(anyString());

        StepExecutor.Result result = StepExecutor.Result.WORKING;
        for (int call = 0; call < 40 && result == StepExecutor.Result.WORKING; call++) {
            result = hopping.execute(step);
            now[0] += 5_000;
        }

        assertEquals(StepExecutor.Result.FAILED, result);
        assertEquals(GatherExecutor.MAX_HOPS, hops[0]);
    }

    @Test
    public void aHopThatDoesNotStartKeepsWaiting() {
        long[] now = {1_000};
        GatherExecutor hopping = new GatherExecutor(FIELD, GatherExecutor.Source.object("Onion", "Pick"),
                ItemID.ONION, 5, "onion", () -> now[0], () -> false);
        Mockito.doReturn(false).when(query).interact(anyString());
        hopping.execute(step);
        now[0] += GatherExecutor.HOP_AFTER_MS;

        assertEquals(StepExecutor.Result.WORKING, hopping.execute(step));
        assertEquals("Waiting for a Onion to grow back (10 s)", hopping.status());
    }

    @Test
    public void fullInventoryFailsAtOnce() {
        inventory.when(Rs2Inventory::isFull).thenReturn(true);

        assertEquals(StepExecutor.Result.FAILED, executor.execute(step));
        assertEquals("Inventory full before 5 onion", executor.status());
    }

    @Test
    public void triesTheActionsInOrderUntilOneIsOffered() {
        GatherExecutor cupboard = new GatherExecutor(FIELD,
                GatherExecutor.Source.object("Cupboard", "Search", "Open"), ItemID.ONION, 5, "onion");
        when(query.interact("Search")).thenReturn(false);
        when(query.interact("Open")).thenReturn(true);

        cupboard.execute(step);

        verify(query).interact("Search");
        verify(query).interact("Open");
    }

    /** Run of 2026-12-22: a picked redberry bush keeps its name and action, so only bushes with berries count. */
    @Test
    @SuppressWarnings("unchecked")
    public void anObjectSourceWithIdsSkipsSpentObjects() {
        GatherExecutor berries = new GatherExecutor(FIELD, GatherExecutor.Source.object("Redberry bush",
                F2pRoute.REDBERRY_BUSHES_WITH_BERRIES, "Pick-from"), ItemID.ONION, 5, "redberries");
        org.mockito.ArgumentCaptor<java.util.function.Predicate<net.runelite.client.plugins.microbot.api.tileobject.models.Rs2TileObjectModel>> filter =
                org.mockito.ArgumentCaptor.forClass(java.util.function.Predicate.class);

        berries.execute(step);

        verify(query, Mockito.atLeastOnce()).where(filter.capture());
        net.runelite.client.plugins.microbot.api.tileobject.models.Rs2TileObjectModel full =
                mock(net.runelite.client.plugins.microbot.api.tileobject.models.Rs2TileObjectModel.class);
        net.runelite.client.plugins.microbot.api.tileobject.models.Rs2TileObjectModel spent =
                mock(net.runelite.client.plugins.microbot.api.tileobject.models.Rs2TileObjectModel.class);
        when(full.getId()).thenReturn(net.runelite.api.gameval.ObjectID.FAI_VARROCK_REDBERRYBUSH_2);
        when(spent.getId()).thenReturn(net.runelite.api.gameval.ObjectID.FAI_VARROCK_REDBERRYBUSH_0);
        org.junit.Assert.assertTrue(filter.getValue().test(full));
        org.junit.Assert.assertFalse(filter.getValue().test(spent));
    }

    /** Run of 2026-12-21: "Could not get to the garlic (ARRIVED) (1/5)" with the player beside the cupboard. */
    @Test
    public void aBlockingWalkThatArrivesIsNotAFailedAttempt() {
        player = new WorldPoint(3222, 3218, 0);
        walker.when(() -> Rs2Walker.walkStep(any(WorldPoint.class), anyInt())).thenAnswer(i -> {
            player = FIELD;
            return WalkerState.ARRIVED;
        });

        assertEquals(StepExecutor.Result.WORKING, executor.execute(step));

        assertEquals("onion 1/5", executor.status());
    }

    /** Another player mined the rock first: six seconds of waiting, and a failed attempt, for nothing. */
    @Test
    public void aSourceThatIsGoneIsLeftForTheNextWithoutAFailedAttempt() {
        Rs2TileObjectModel onion = mock(Rs2TileObjectModel.class);
        when(onion.getWorldLocation()).thenReturn(FIELD);
        when(onion.click("Pick")).thenReturn(true);
        when(query.nearestReachableOnClientThread()).thenReturn(onion);
        when(query.firstOnClientThread()).thenReturn(null);

        assertEquals(StepExecutor.Result.WORKING, executor.execute(step));

        assertEquals("The Onion was used up or changed, on to the next", executor.status());
        org.junit.Assert.assertFalse(executor.missed());
    }

    @Test
    public void aSourceStillThereThatGaveNothingIsAFailedAttempt() {
        Rs2TileObjectModel onion = mock(Rs2TileObjectModel.class);
        when(onion.getWorldLocation()).thenReturn(FIELD);
        when(onion.click("Pick")).thenReturn(true);
        when(query.nearestReachableOnClientThread()).thenReturn(onion);
        when(query.firstOnClientThread()).thenReturn(onion);

        executor.execute(step);

        assertEquals("Got no onion from the Onion (1/" + GatherExecutor.MAX_FAILED_ATTEMPTS + ")", executor.status());
        org.junit.Assert.assertTrue(executor.missed());
    }

    @Test
    public void sourcesThatKeepVanishingEndTheStepAtLast() {
        Rs2TileObjectModel onion = mock(Rs2TileObjectModel.class);
        when(onion.getWorldLocation()).thenReturn(FIELD);
        when(onion.click("Pick")).thenReturn(true);
        when(query.nearestReachableOnClientThread()).thenReturn(onion);

        StepExecutor.Result result = StepExecutor.Result.WORKING;
        for (int tick = 0; tick < 100 && result == StepExecutor.Result.WORKING; tick++) {
            result = executor.execute(step);
        }

        assertEquals(StepExecutor.Result.FAILED, result);
    }

    /** Run of 2026-12-24: at Mining 3 a rock took longer than the wait, and every new click started the swing over. */
    @Test
    public void aSourceStillBeingWorkedOnIsNotClickedAgainAndIsNoFailedAttempt() {
        Rs2TileObjectModel rock = rockThatStays();
        rs2Player.when(() -> Rs2Player.isAnimating(GatherExecutor.AT_WORK_MS)).thenReturn(true);

        for (int tick = 0; tick < 3 * GatherExecutor.MAX_FAILED_ATTEMPTS; tick++) {
            assertEquals(StepExecutor.Result.WORKING, executor.execute(step));
        }
        verify(rock, Mockito.times(1)).click("Pick");

        onions++;
        executor.execute(step);
        assertEquals("the item that came between two calls counts", "onion 1/5", executor.status());
        executor.execute(step);
        verify(rock, Mockito.times(2)).click("Pick");
    }

    @Test
    public void anAnimationThatNeverGivesAnythingStillEndsTheStep() {
        long[] now = {0};
        GatherExecutor timed = new GatherExecutor(FIELD, GatherExecutor.Source.object("Onion", "Pick"), ItemID.ONION, 5,
                "onion", () -> now[0] += 6000, () -> false);
        rockThatStays();
        rs2Player.when(() -> Rs2Player.isAnimating(GatherExecutor.AT_WORK_MS)).thenReturn(true);

        StepExecutor.Result result = StepExecutor.Result.WORKING;
        for (int tick = 0; tick < 200 && result == StepExecutor.Result.WORKING; tick++) {
            result = timed.execute(step);
        }

        assertEquals(StepExecutor.Result.FAILED, result);
    }

    private Rs2TileObjectModel rockThatStays() {
        Rs2TileObjectModel rock = mock(Rs2TileObjectModel.class);
        when(rock.getWorldLocation()).thenReturn(FIELD);
        when(rock.click("Pick")).thenReturn(true);
        when(query.nearestReachableOnClientThread()).thenReturn(rock);
        when(query.firstOnClientThread()).thenReturn(rock);
        return rock;
    }
}
