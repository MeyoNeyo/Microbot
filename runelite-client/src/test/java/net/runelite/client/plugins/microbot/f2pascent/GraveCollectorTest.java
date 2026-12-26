package net.runelite.client.plugins.microbot.f2pascent;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.function.BooleanSupplier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.util.death.Rs2Death;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import net.runelite.client.plugins.microbot.util.player.Rs2Player;
import net.runelite.client.plugins.microbot.util.walker.Rs2Walker;
import net.runelite.client.plugins.microbot.util.inventory.Rs2ItemModel;
import net.runelite.client.plugins.microbot.util.Global;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

public class GraveCollectorTest {
    private final Step step = new Step(F2pRoute.MELEE_20, "Melee", Step.Kind.TRAIN, Requirements.bankKnown(), List.of());
    private final AccountState account = AccountState.builder().build();
    private static final WorldPoint SPOT = new WorldPoint(3230, 3300, 0);
    private final DeathLog deaths = Mockito.mock(DeathLog.class);
    private boolean officeOpens;
    private boolean asksMoney;
    private final StepExecutor training = Mockito.mock(StepExecutor.class);
    private final GraveCollector collector = new GraveCollector(deaths, Clock.fixed(Instant.ofEpochSecond(60), ZoneOffset.UTC), this::talk, training);
    private DeathLog.Death died;
    private boolean keptByDeath;
    private WorldPoint knownToMicrobot = SPOT;
    private boolean grave;
    private boolean collectable = true;
    private MockedStatic<Rs2Death> death;
    private MockedStatic<Rs2Inventory> inventory;
    private MockedStatic<Rs2Walker> walker;
    private MockedStatic<Rs2Player> player;

    private MockedStatic<Global> global;
    private MockedStatic<Microbot> microbot;

    @Before
    public void setUp() {
        microbot = Mockito.mockStatic(Microbot.class);
        global = Mockito.mockStatic(Global.class);
        global.when(() -> Global.sleepUntil(Mockito.any(BooleanSupplier.class), Mockito.anyInt()))
                .thenAnswer(i -> i.<BooleanSupplier>getArgument(0).getAsBoolean());
        Mockito.when(training.execute(Mockito.any())).thenReturn(StepExecutor.Result.WORKING);
        inventory = Mockito.mockStatic(Rs2Inventory.class);
        death = Mockito.mockStatic(Rs2Death.class);
        walker = Mockito.mockStatic(Rs2Walker.class);
        player = Mockito.mockStatic(Rs2Player.class);
        Mockito.when(deaths.last()).thenAnswer(i -> Optional.ofNullable(died));
        Mockito.when(deaths.keptByDeath()).thenAnswer(i -> keptByDeath);
        Mockito.doAnswer(i -> died = null).when(deaths).forget(Mockito.any());
        Mockito.doAnswer(i -> {
            died = null;
            return keptByDeath = true;
        }).when(deaths).ranOut(Mockito.any());
        Mockito.doAnswer(i -> keptByDeath = false).when(deaths).fetchedFromDeath();
        death.when(Rs2Death::getLastDeathLocation).thenAnswer(i -> knownToMicrobot);
        death.when(Rs2Death::hasGrave).thenAnswer(i -> grave);
        // As the real one: with no fee it answers false even though the grave was emptied.
        death.when(() -> Rs2Death.recoverItems(anyInt())).thenAnswer(i -> {
            grave = !collectable;
            return false;
        });
    }

    @After
    public void tearDown() {
        microbot.close();
        global.close();
        death.close();
        inventory.close();
        walker.close();
        player.close();
    }

    private void dieAt(WorldPoint spot, int second) {
        died = new DeathLog.Death(spot, Instant.ofEpochSecond(second));
        grave = true;
    }

    private void die(int second) {
        dieAt(SPOT, second);
    }

    @Test
    public void withoutADeathNothingIsDue() {
        assertFalse(collector.due(step, account));
    }

    @Test
    public void theGraveIsEmptiedOnceAndOnlyFreeItemsAreTaken() {
        die(1);
        deathAsksMoney();

        assertTrue(collector.due(step, account));
        assertEquals("Emptied the grave", collector.make(step, account));

        assertFalse(collector.due(step, account));
        death.verify(() -> Rs2Death.recoverItems(0));
    }

    @Test
    public void aGraveThatCannotBeEmptiedIsLeftAfterThreeTries() {
        collectable = false;
        die(1);
        deathAsksMoney();

        for (int attempt = 0; attempt < GraveCollector.MAX_FAILED_ATTEMPTS; attempt++) {
            assertTrue(collector.due(step, account));
            collector.make(step, account);
            assertTrue(collector.missed());
        }

        goesToDeathInstead();
    }

    @Test
    public void dyingAgainOnTheWayLeavesTheGraveSoItDoesNotLoop() {
        collectable = false;
        die(1);
        deathAsksMoney();
        assertTrue(collector.due(step, account));
        collector.make(step, account);

        die(2);

        goesToDeathInstead();
    }

    @Test
    public void aLaterDeathAfterACollectedGraveIsCollectedToo() {
        die(1);
        deathAsksMoney();
        collector.due(step, account);
        collector.make(step, account);
        die(2);
        deathAsksMoney();

        assertTrue(collector.due(step, account));
        assertEquals("Emptied the grave", collector.make(step, account));
    }

    /** The varbit is briefly zero during the second death; that is no emptied grave. */
    @Test
    public void aSecondDeathDuringTheWalkIsNotForgotten() {
        die(1);
        deathAsksMoney();
        assertTrue(collector.due(step, account));
        death.when(() -> Rs2Death.recoverItems(anyInt())).thenAnswer(i -> {
            die(2);
            grave = false;
            return false;
        });

        assertEquals("Died again on the way to the grave", collector.make(step, account));

        Mockito.verify(deaths, Mockito.never()).forget(Mockito.any());
        grave = true;
        goesToDeathInstead();
    }

    @Test
    public void aFullInventoryIsNamedAsTheReason() {
        inventory.when(Rs2Inventory::isFull).thenReturn(true);
        collectable = false;
        die(1);
        deathAsksMoney();
        collector.due(step, account);

        assertEquals("No grave at the spot, inventory full (1/3)", collector.make(step, account));
    }

    @Test
    public void aWildernessGraveIsLeft() {
        dieAt(new WorldPoint(3100, 3680, 0), 1);

        goesToDeathInstead();
    }

    /** Microbot forgets where the player died when the client restarts; the grave is still there. */
    @Test
    public void afterARestartItWalksToTheRememberedSpotItself() {
        die(1);
        deathAsksMoney();
        knownToMicrobot = null;
        walker.when(() -> Rs2Walker.walkTo(Mockito.eq(SPOT), anyInt())).thenReturn(false, true);

        assertTrue(collector.due(step, account));
        assertEquals("Could not empty the grave (1/3)", collector.make(step, account));
        death.verify(() -> Rs2Death.recoverItems(anyInt()), Mockito.never());

        assertEquals("Emptied the grave", collector.make(step, account));
        assertFalse(collector.due(step, account));
    }

    /** The grave shows only once the player is back alive, so its absence says nothing at first. */
    @Test
    public void aDeathWithoutAGraveIsForgottenAfterAWhile() {
        die(1);
        grave = false;

        for (int tick = 0; tick < GraveCollector.NO_GRAVE_TICKS; tick++) {
            assertFalse(collector.due(step, account));
        }
        Mockito.verify(deaths, Mockito.never()).forget(Mockito.any());

        assertFalse(collector.due(step, account));
        Mockito.verify(deaths).forget(Mockito.any());
    }

    @Test
    public void aGraveThatShowsLateIsStillCollected() {
        die(1);
        grave = false;
        for (int tick = 1; tick < GraveCollector.NO_GRAVE_TICKS; tick++) {
            collector.due(step, account);
        }

        grave = true;

        assertTrue(collector.due(step, account));
    }

    /** Run of 2026-12-24: died behind the fortress' secret doors, where the walker cannot come. */
    @Test
    public void aGraveInTheFortressIsLeftAndFetchedFromDeathOnceItRanOut() {
        dieAt(new WorldPoint(3022, 3510, 1), 1);
        goesToDeathInstead();
        deathHandsThemOver();

        grave = false;
        assertTrue(dueWithoutAGrave(collector));
        assertFalse("Death keeps it: a busy step goes first", collector.interruptsStep());
        assertEquals("Took the dropped items back from Death", collector.make(step, account));

        assertFalse(collector.due(step, account));
        death.verify(() -> Rs2Death.recoverItems(anyInt()), Mockito.never());
    }

    @Test
    public void aGraveThatRanOutWhileTheClientWasClosedIsFetchedFromDeath() {
        die(1);
        grave = false;
        GraveCollector later = new GraveCollector(deaths,
                Clock.fixed(Instant.ofEpochSecond(1).plus(GraveCollector.GRAVE_LASTS), ZoneOffset.UTC), this::talk, training);

        assertTrue(dueWithoutAGrave(later));
    }

    /** Run of 2026-12-24: the coins were in the first grave, so the route could not go on without them. */
    @Test
    public void deathHandsOverTheNewestGraveWithWhatHeKeepsOfTheOneBefore() {
        keptByDeath = true;
        die(2);
        deathHandsThemOver();
        deathEmptiesTheGrave();

        assertTrue(collector.due(step, account));
        assertEquals("Took the dropped items back from Death", collector.make(step, account));
        assertFalse(collector.due(step, account));
    }

    @Test
    public void anotherDeathElsewhereIsCollectedWhenTheFirstGraveWasNotGoneTo() {
        dieAt(new WorldPoint(3022, 3510, 1), 1);
        goesToDeathInstead();

        die(2);
        deathAsksMoney();

        assertTrue(collector.due(step, account));
        assertEquals("Emptied the grave", collector.make(step, account));
    }

    @Test
    public void whenDeathCannotBeReachedTheItemsStayKnownForTheNextStart() {
        keptByDeath = true;

        for (int attempt = 0; attempt < GraveCollector.MAX_FAILED_ATTEMPTS; attempt++) {
            assertTrue(collector.due(step, account));
            collector.make(step, account);
        }

        assertFalse(collector.due(step, account));
        assertTrue(keptByDeath);
    }

    /** Run of 2026-12-24: the entrance at Edgeville was never found. */
    @Test
    public void deathIsVisitedThroughTheEntranceThatIsKnownToWork() {
        assertEquals(new WorldPoint(3238, 3192, 0), GraveCollector.OFFICE);
    }

    @Test
    public void whenDeathKeepsNothingItIsSettled() {
        keptByDeath = true;
        deathHandsThemOver();
        death.when(Rs2Death::getDeathsOfficeItems).thenReturn(List.of());

        assertTrue(collector.due(step, account));
        assertEquals("Death keeps nothing", collector.make(step, account));

        assertFalse(collector.due(step, account));
    }

    /** Run of 2026-12-24: the second death dropped nothing, so the first grave may still have stood. */
    @Test
    public void aGraveElsewhereIsFetchedFromDeathOnceItRanOutEvenAfterAFailedVisit() {
        collectable = false;
        keptByDeath = true;
        die(1);
        for (int attempt = 0; attempt < 3 * GraveCollector.MAX_FAILED_ATTEMPTS; attempt++) {
            assertTrue(collector.due(step, account));
            assertTrue(collector.make(step, account).startsWith(
                    attempt / GraveCollector.MAX_FAILED_ATTEMPTS == 1 ? "No grave at the spot" : "Could not get the items back"));
        }
        assertFalse(collector.due(step, account));
        deathHandsThemOver();

        grave = false;

        assertTrue(dueWithoutAGrave(collector));
        assertEquals("Took the dropped items back from Death", collector.make(step, account));
    }

    /** Run of 2026-12-24: one "take all" left 7 items with 18 slots free. */
    @Test
    public void itGoesOnTakingForAsLongAsThatHelps() {
        keptByDeath = true;
        deathHandsThemOver();
        List<Rs2ItemModel> waiting = new ArrayList<>(Collections.nCopies(3, coins(1)));
        death.when(Rs2Death::getDeathsOfficeItems).thenAnswer(i -> List.copyOf(waiting));
        death.when(Rs2Death::reclaimAll).thenAnswer(i -> {
            waiting.remove(0);
            return false;
        });
        assertTrue(collector.due(step, account));

        assertEquals("Took the dropped items back from Death", collector.make(step, account));
    }

    @Test
    public void whatDeathDoesNotGiveIsNotCountedAsTaken() {
        keptByDeath = true;
        deathHandsThemOver();
        death.when(Rs2Death::reclaimAll).thenReturn(false);
        assertTrue(collector.due(step, account));

        assertEquals("Could not get the items back from Death (1/3)", collector.make(step, account));
        assertTrue(keptByDeath);
    }

    @Test
    public void insideTheFortressTheQuestGoesBeforeDeath() {
        keptByDeath = true;
        player.when(Rs2Player::getWorldLocation).thenReturn(new WorldPoint(3020, 3515, 0));
        assertFalse(collector.due(step, account));

        player.when(Rs2Player::getWorldLocation).thenReturn(SPOT);
        assertTrue(collector.due(step, account));
    }

    /** Run of 2026-12-24: helmet and chainbody lay in the fortress; without them the route only failed. */
    @Test
    public void itTrainsWhileAGraveThatWasLeftRunsOut() {
        Step helmet = new Step(F2pRoute.BUY_MED_HELM, "Helmet", Step.Kind.GATHER, Requirements.bankKnown(), List.of());
        dieAt(new WorldPoint(3022, 3517, 0), 1);
        for (int visit = 0; visit < GraveCollector.MAX_FAILED_ATTEMPTS; visit++) {
            assertTrue(collector.due(helmet, account));
            collector.make(helmet, account);
        }
        Mockito.verify(training, Mockito.never()).execute(Mockito.any());

        assertTrue(collector.due(helmet, account));
        collector.make(helmet, account);
        Mockito.verify(training).execute(helmet);
        assertFalse("a running quest is not stopped for it", collector.interruptsStep());

        grave = false;
        // Run of 2026-12-24: in this gap the player walked off to Falador for what lay in the grave.
        do {
            assertTrue(collector.due(helmet, account));
        } while (collector.make(helmet, account).startsWith("Seeing"));
        assertTrue("then the items are with Death", keptByDeath);
        Mockito.verify(training).execute(helmet);
    }

    @Test
    public void whenThereIsNothingToTrainTheRouteGoesOn() {
        Step helmet = new Step(F2pRoute.BUY_MED_HELM, "Helmet", Step.Kind.GATHER, Requirements.bankKnown(), List.of());
        Mockito.when(training.execute(Mockito.any())).thenReturn(StepExecutor.Result.DONE);
        dieAt(new WorldPoint(3022, 3517, 0), 1);
        for (int visit = 0; visit < GraveCollector.MAX_FAILED_ATTEMPTS; visit++) {
            assertTrue(collector.due(helmet, account));
            collector.make(helmet, account);
        }
        assertTrue(collector.due(helmet, account));
        collector.make(helmet, account);

        assertFalse(collector.due(helmet, account));
    }

    /** Run of 2026-12-24: Death offers to empty a grave that still stands. */
    @Test
    public void deathEmptiesAGraveThatWasLeftAtOnce() {
        dieAt(new WorldPoint(3022, 3517, 0), 1);
        deathHandsThemOver();
        deathEmptiesTheGrave();

        assertTrue(collector.due(step, account));
        assertEquals("Took the dropped items back from Death", collector.make(step, account));

        assertFalse(collector.due(step, account));
        Mockito.verify(deaths).forget(Mockito.any());
    }

    /** The menus of the run of 2026-12-24 and the one Microbot's own guide lists. */
    @Test
    public void inDeathsMenusItAsksForTheItemsAndNeverAgreesToAPrice() {
        String grave = "Can I collect the items from that gravestone now?";
        String kept = "Yes, have you got anything for me?";
        assertEquals(Optional.of(grave), GraveCollector.answer(List.of(grave, "No, I want to talk about something else."), ""));
        assertEquals(Optional.of(kept), GraveCollector.answer(List.of("How does that work?", kept, "More options..."), ""));
        assertEquals(Optional.of("Yes."), GraveCollector.answer(List.of("Yes.", "No."), "That will be free, 0 coins."));
        assertEquals(Optional.empty(), GraveCollector.answer(List.of("Yes.", "No."), "It costs <col=ff0000>1,500</col> coins."));
    }

    /** Run of 2026-12-24T22-11-10: Death's words after the choice for the gravestone. */
    @Test
    public void deathBringsTheItemsOnlyWhenHeSaidItIsFree() {
        String bring = "Bring my items here now; I'll pay your fee.";
        List<String> menu = List.of(bring, "Actually I'll go and collect them at the gravestone.");
        String talk = "If you wish. However, I do charge for returning items here - you would likely pay less if you"
                + " collect them from the gravestone directly. I however expect it to be ";
        assertEquals(Optional.of(bring), GraveCollector.answer(menu, talk + "free for<br>this reclaim."));
        assertEquals(Optional.empty(), GraveCollector.answer(menu, talk + "1,500 coins for this reclaim."));
        assertEquals(Optional.empty(), GraveCollector.answer(menu, talk));
    }

    /** Same run: three tries were lost walking to a spot that exists only inside the fight. */
    @Test
    public void afterADeathInAnInstanceItGoesStraightToDeath() {
        dieAt(new WorldPoint(11550, 8381, 0), 1);

        goesToDeathInstead();
        death.verify(() -> Rs2Death.recoverItems(anyInt()), Mockito.never());
    }

    /** Run 2026-12-26T18-12-07: 35 seconds went to a bank and the quest before the grave was looked at. */
    @Test
    public void aGraveFoundAtTheStartHoldsEverythingElseBackFromTheFirstLook() {
        grave = true;

        assertTrue(collector.due(step, account));
        assertEquals("Seeing what became of the grave", collector.make(step, account));
    }

    /** Run of 2026-12-24T22-26-29: the grave stood at the cows, the record of it was lost, and it went training. */
    @Test
    public void aGraveWithNoDeathOnRecordIsStillDealtWith() {
        grave = true;
        Mockito.doAnswer(i -> died = new DeathLog.Death(i.getArgument(0), i.getArgument(1))).when(deaths)
                .record(Mockito.any(), Mockito.any());

        assertTrue(dueWithoutAGrave(collector));
        Mockito.verify(deaths).record(Mockito.eq(DeathLog.UNKNOWN), Mockito.any());
        goesToDeathInstead();
    }

    /** Microbot remembers the spot inside the fight; the record has the last one outside it. */
    @Test
    public void theGraveOfAnInstanceIsLookedForAtItsEntrance() {
        knownToMicrobot = new WorldPoint(11550, 8381, 0);
        die(1);
        deathAsksMoney();
        walker.when(() -> Rs2Walker.walkTo(Mockito.eq(SPOT), anyInt())).thenReturn(true);

        assertTrue(collector.due(step, account));
        assertEquals("Emptied the grave", collector.make(step, account));
        walker.verify(() -> Rs2Walker.walkTo(Mockito.eq(SPOT), anyInt()));
    }

    /** The user's choice of 2026-12-24: what the route carries is nearly always free with Death. */
    @Test
    public void deathIsAskedBeforeWalkingToTheGrave() {
        die(1);
        deathHandsThemOver();
        deathEmptiesTheGrave();

        assertTrue(collector.interruptsStep());
        assertTrue(collector.due(step, account));
        assertEquals("Took the dropped items back from Death", collector.make(step, account));

        assertFalse(collector.due(step, account));
        death.verify(() -> Rs2Death.recoverItems(anyInt()), Mockito.never());
    }

    @Test
    public void whenDeathCannotBeSpokenToItWalksAfterThreeVisits() {
        die(1);
        for (int visit = 0; visit < GraveCollector.MAX_FAILED_ATTEMPTS; visit++) {
            goesToDeathInstead();
        }

        assertTrue(collector.due(step, account));
        assertEquals("Emptied the grave", collector.make(step, account));
    }

    /** Run of 2026-12-24T22-34-15: the window still listed the coins that were already in the inventory. */
    @Test
    public void whatIsInTheInventoryWasTakenWhateverDeathsWindowSays() {
        keptByDeath = true;
        deathHandsThemOver();
        inventory.when(() -> Rs2Inventory.itemQuantity(995)).thenReturn(100, 4428);
        death.when(Rs2Death::reclaimAll).thenReturn(false);

        assertTrue(collector.due(step, account));
        assertEquals("Took the dropped items back from Death", collector.make(step, account));
    }

    private GraveCollector.Talk talk() {
        return asksMoney ? GraveCollector.Talk.PRICED : officeOpens ? GraveCollector.Talk.OPEN : GraveCollector.Talk.SHUT;
    }

    /** One visit, after which the player walks to the grave. */
    private void deathAsksMoney() {
        asksMoney = true;
        walker.when(() -> Rs2Walker.walkTo(Mockito.eq(GraveCollector.OFFICE), anyInt())).thenReturn(true);
        assertTrue(collector.due(step, account));
        assertTrue(collector.make(step, account).endsWith("walking to the grave"));
    }

    private void deathEmptiesTheGrave() {
        death.when(Rs2Death::reclaimAll).thenAnswer(i -> {
            grave = false;
            return true;
        });
    }

    private static Rs2ItemModel coins(int quantity) {
        Rs2ItemModel item = Mockito.mock(Rs2ItemModel.class);
        Mockito.when(item.getId()).thenReturn(995);
        Mockito.when(item.getQuantity()).thenReturn(quantity);
        return item;
    }

    /** The grave itself is not gone to. */
    private void goesToDeathInstead() {
        assertTrue(collector.due(step, account));
        assertTrue(collector.make(step, account).startsWith("Could not get the items back from Death"));
    }

    private void deathHandsThemOver() {
        walker.when(() -> Rs2Walker.walkTo(Mockito.eq(GraveCollector.OFFICE), anyInt())).thenReturn(true);
        List<Rs2ItemModel> items = List.of(coins(4328));
        death.when(Rs2Death::getDeathsOfficeItems).thenReturn(items);
        officeOpens = true;
        death.when(Rs2Death::openDeathsOffice).thenReturn(true);
        death.when(Rs2Death::reclaimAll).thenReturn(true);
    }

    private boolean dueWithoutAGrave(GraveCollector of) {
        for (int tick = 0; tick < GraveCollector.NO_GRAVE_TICKS; tick++) {
            of.due(step, account);
        }
        return of.due(step, account);
    }
}
