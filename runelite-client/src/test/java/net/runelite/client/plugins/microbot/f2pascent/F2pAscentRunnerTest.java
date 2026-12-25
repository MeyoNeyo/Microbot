package net.runelite.client.plugins.microbot.f2pascent;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import net.runelite.api.coords.WorldPoint;
import org.junit.Test;
import org.slf4j.LoggerFactory;

public class F2pAscentRunnerTest {
    /** Counts its calls and always answers the same. */
    private static final class FixedExecutor implements StepExecutor {
        private final Result result;
        private int calls;
        private int stops;
        private boolean busy;

        FixedExecutor(Result result) {
            this.result = result;
        }

        @Override
        public Result execute(Step step) {
            calls++;
            return result;
        }

        @Override
        public String status() {
            return "fixed " + result;
        }

        @Override
        public void stop() {
            stops++;
        }

        @Override
        public boolean busy() {
            return busy;
        }
    }

    /** A lamp in the inventory until used. */
    private static final class FakeLamps implements Lamps {
        private boolean due;
        private int uses;

        @Override
        public boolean due() {
            return due;
        }

        @Override
        public String use() {
            uses++;
            due = false;
            return "Used a lamp on Prayer";
        }
    }

    private static Optional<F2pAscentScript.Snapshot> snapshot(boolean bankKnown) {
        AccountState account = AccountState.builder()
                .quests(Map.of(Quest.COOKS_ASSISTANT, QuestState.NOT_STARTED))
                .bankKnown(bankKnown)
                .build();
        Plan plan = Planner.plan(F2pRoute.build(), account);
        return Optional.of(new F2pAscentScript.Snapshot(account, plan, TradeUnlock.evaluate(account)));
    }

    @Test
    public void stepWithoutAnExecutorIsShownNotRun() {
        F2pAscentRunner runner = new F2pAscentRunner(new F2pAscentScript(), Map::of);

        runner.act(snapshot(true));

        assertEquals(new F2pAscentRunner.Status(F2pAscentRunner.State.WAITING_FOR_EXECUTOR, ""), runner.getStatus());
    }

    @Test
    public void aLampIsUsedBetweenActionsBeforeTheStepGoesOn() {
        FixedExecutor bank = new FixedExecutor(StepExecutor.Result.WORKING);
        F2pAscentRunner runner = new F2pAscentRunner(new F2pAscentScript(), () -> Map.of(F2pRoute.BANK_SNAPSHOT, bank));
        FakeLamps lamps = new FakeLamps();
        lamps.due = true;
        runner.useLamps(lamps);

        runner.act(snapshot(false));

        assertEquals(1, lamps.uses);
        assertEquals("the lamp takes this tick", 0, bank.calls);
        assertEquals(new F2pAscentRunner.Status(F2pAscentRunner.State.WORKING, "Used a lamp on Prayer"), runner.getStatus());
        runner.act(snapshot(false));
        assertEquals(1, bank.calls);
    }

    @Test
    public void aLampWaitsWhileTheStepIsBusy() {
        FixedExecutor bank = new FixedExecutor(StepExecutor.Result.WORKING);
        bank.busy = true;
        F2pAscentRunner runner = new F2pAscentRunner(new F2pAscentScript(), () -> Map.of(F2pRoute.BANK_SNAPSHOT, bank));
        FakeLamps lamps = new FakeLamps();
        lamps.due = true;
        runner.useLamps(lamps);

        runner.act(snapshot(false));

        assertEquals(0, lamps.uses);
        assertEquals(1, bank.calls);
    }

    /** Health low until one piece is eaten. */
    private static final class FakeFood implements Food {
        private boolean due;
        private int eats;

        @Override
        public boolean due() {
            return due;
        }

        @Override
        public String eat() {
            eats++;
            due = false;
            return "Ate at 5 hitpoints";
        }
    }

    @Test
    public void lowHealthIsHealedEvenWhileTheStepIsBusy() {
        FixedExecutor bank = new FixedExecutor(StepExecutor.Result.WORKING);
        bank.busy = true;
        F2pAscentRunner runner = new F2pAscentRunner(new F2pAscentScript(), () -> Map.of(F2pRoute.BANK_SNAPSHOT, bank));
        FakeFood food = new FakeFood();
        food.due = true;
        FakeLamps lamps = new FakeLamps();
        lamps.due = true;
        runner.eatWith(food);
        runner.useLamps(lamps);

        runner.act(snapshot(false));

        assertEquals(1, food.eats);
        assertEquals("eating takes this tick", 0, bank.calls);
        assertEquals(0, lamps.uses);
        assertEquals(new F2pAscentRunner.Status(F2pAscentRunner.State.WORKING, "Ate at 5 hitpoints"), runner.getStatus());
        runner.act(snapshot(false));
        assertEquals(1, bank.calls);
    }

    /** Room to make for a step until made once. */
    private static final class FakeRoom implements Prep {
        private boolean due;
        private boolean interrupts;
        private boolean beforeRequirements;
        private boolean afterFailure;
        private int makes;

        @Override
        public boolean due(Step step, AccountState account) {
            return due;
        }

        @Override
        public String make(Step step, AccountState account) {
            makes++;
            due = false;
            return "Banked item 1917 to make room";
        }

        @Override
        public boolean interruptsStep() {
            return interrupts;
        }

        @Override
        public boolean beforeRequirements() {
            return beforeRequirements;
        }

        @Override
        public boolean afterFailure() {
            return afterFailure;
        }
    }

    @Test
    public void roomIsMadeBeforeTheStepActsWhenItLacksSlots() {
        FixedExecutor bank = new FixedExecutor(StepExecutor.Result.WORKING);
        F2pAscentRunner runner = new F2pAscentRunner(new F2pAscentScript(), () -> Map.of(F2pRoute.BANK_SNAPSHOT, bank));
        FakeRoom room = new FakeRoom();
        room.due = true;
        runner.prepare(room);

        runner.act(snapshot(false));

        assertEquals(1, room.makes);
        assertEquals("making room takes this tick", 0, bank.calls);
        runner.act(snapshot(false));
        assertEquals(1, bank.calls);
    }

    /** A grave does not wait for a running Quest Helper: that is stopped, and started again after it. */
    @Test
    public void anInterruptingPrepStopsABusyStepAndTheStepGoesOnAfterIt() {
        FixedExecutor bank = new FixedExecutor(StepExecutor.Result.WORKING);
        F2pAscentRunner runner = new F2pAscentRunner(new F2pAscentScript(), () -> Map.of(F2pRoute.BANK_SNAPSHOT, bank));
        FakeRoom grave = new FakeRoom();
        grave.interrupts = true;
        runner.prepare(grave);
        runner.act(snapshot(false));
        bank.busy = true;
        grave.due = true;

        runner.act(snapshot(false));

        assertEquals(1, grave.makes);
        assertEquals(1, bank.stops);
        assertEquals(1, bank.calls);
        runner.act(snapshot(false));
        assertEquals(2, bank.calls);
        assertEquals("stopped only for the grave", 1, bank.stops);
    }

    @Test
    public void noRoomIsMadeWhileTheStepIsBusy() {
        FixedExecutor bank = new FixedExecutor(StepExecutor.Result.WORKING);
        bank.busy = true;
        F2pAscentRunner runner = new F2pAscentRunner(new F2pAscentScript(), () -> Map.of(F2pRoute.BANK_SNAPSHOT, bank));
        FakeRoom room = new FakeRoom();
        room.due = true;
        runner.prepare(room);

        runner.act(snapshot(false));

        assertEquals(0, room.makes);
        assertEquals(1, bank.calls);
    }

    /** Run 2026-12-25T22-15-10: the walk to Death began before the respawn, from the spot of the death. */
    @Test
    public void nothingIsDoneBetweenADeathAndTheRespawn() {
        FixedExecutor bank = new FixedExecutor(StepExecutor.Result.WORKING);
        F2pAscentRunner runner = new F2pAscentRunner(new F2pAscentScript(), () -> Map.of(F2pRoute.BANK_SNAPSHOT, bank));
        FakeRoom grave = new FakeRoom();
        grave.due = true;
        runner.prepare(grave);
        WorldPoint swamp = new WorldPoint(3192, 3180, 0);
        AtomicReference<WorldPoint> here = new AtomicReference<>(swamp);
        Respawn respawn = new Respawn(() -> 0, () -> 25, here::get);
        runner.waitForRespawn(respawn);
        respawn.died(swamp);

        runner.act(snapshot(false));

        assertEquals("the grave waits too", 0, grave.makes);
        assertEquals(0, bank.calls);
        here.set(new WorldPoint(3221, 3220, 0));
        runner.act(snapshot(false));
        assertEquals(1, grave.makes);
    }

    @Test
    public void currentStepRunsOnItsExecutor() {
        FixedExecutor bank = new FixedExecutor(StepExecutor.Result.WORKING);
        F2pAscentRunner runner = new F2pAscentRunner(new F2pAscentScript(), () -> Map.of(F2pRoute.BANK_SNAPSHOT, bank));

        runner.act(snapshot(false));

        assertEquals(1, bank.calls);
        assertEquals(new F2pAscentRunner.Status(F2pAscentRunner.State.WORKING, "fixed WORKING"), runner.getStatus());
    }

    @Test
    public void failedStepStopsTheRunnerActing() {
        FixedExecutor bank = new FixedExecutor(StepExecutor.Result.FAILED);
        F2pAscentRunner runner = new F2pAscentRunner(new F2pAscentScript(), () -> Map.of(F2pRoute.BANK_SNAPSHOT, bank));

        runner.act(snapshot(false));
        runner.act(snapshot(false));

        assertEquals(1, bank.calls);
        assertEquals(new F2pAscentRunner.Status(F2pAscentRunner.State.FAILED, "fixed FAILED"), runner.getStatus());
    }

    /** Stands in for Script.run(), whose readiness check toggles run and drinks stamina. */
    private static final class CountingReady implements java.util.function.BooleanSupplier {
        private int calls;

        @Override
        public boolean getAsBoolean() {
            calls++;
            return true;
        }
    }

    @Test
    public void scriptReadinessHookIsNotCalledWhenThereIsNothingToExecute() {
        CountingReady ready = new CountingReady();
        F2pAscentRunner runner = new F2pAscentRunner(new F2pAscentScript(), Map::of);

        runner.act(snapshot(true), ready);
        runner.act(Optional.empty(), ready);

        assertEquals(0, ready.calls);
    }

    /** Run of 2026-12-24: a shield put on as Death began to talk broke that off, and the player stayed there. */
    @Test
    public void inDeathsDomainNothingIsDoneButLeaving() {
        FixedExecutor bank = new FixedExecutor(StepExecutor.Result.WORKING);
        F2pAscentRunner runner = new F2pAscentRunner(new F2pAscentScript(), () -> Map.of(F2pRoute.BANK_SNAPSHOT, bank));
        FakeRoom gear = new FakeRoom();
        gear.due = true;
        runner.prepare(gear);
        boolean[] inside = {true};
        runner.leaveDomainWith(new DomainExit() {
            @Override
            public boolean inside() {
                return inside[0];
            }

            @Override
            public String leave() {
                return "Talking to Death";
            }
        });
        CountingReady ready = new CountingReady();

        runner.act(snapshot(false), ready);

        assertEquals(0, gear.makes);
        assertEquals(0, bank.calls);
        assertEquals("Microbot's own DeathEvent runs inside the readiness check", 1, ready.calls);
        assertEquals(new F2pAscentRunner.Status(F2pAscentRunner.State.WORKING, "Talking to Death"), runner.getStatus());
        inside[0] = false;
        runner.act(snapshot(false), ready);
        assertEquals(1, gear.makes);
    }

    /** What the player dropped would otherwise lie there until it is gone, with the runner standing by. */
    @Test
    public void afterAFailedStepAGraveIsStillCollectedAndTheStepStaysFailed() {
        FixedExecutor bank = new FixedExecutor(StepExecutor.Result.FAILED);
        F2pAscentRunner runner = new F2pAscentRunner(new F2pAscentScript(), () -> Map.of(F2pRoute.BANK_SNAPSHOT, bank));
        FakeRoom room = new FakeRoom();
        FakeRoom grave = new FakeRoom();
        grave.afterFailure = true;
        runner.prepare(room, grave);
        runner.act(snapshot(false));
        room.due = true;
        grave.due = true;

        runner.act(snapshot(false));
        runner.act(snapshot(false));

        assertEquals(1, grave.makes);
        assertEquals("only what must still happen", 0, room.makes);
        assertEquals(1, bank.calls);
        assertEquals(new F2pAscentRunner.Status(F2pAscentRunner.State.FAILED, "fixed FAILED"), runner.getStatus());
    }

    @Test
    public void scriptReadinessHookIsNotCalledAfterAFailedStep() {
        CountingReady ready = new CountingReady();
        FixedExecutor bank = new FixedExecutor(StepExecutor.Result.FAILED);
        F2pAscentRunner runner = new F2pAscentRunner(new F2pAscentScript(), () -> Map.of(F2pRoute.BANK_SNAPSHOT, bank));

        runner.act(snapshot(false), ready);
        runner.act(snapshot(false), ready);
        runner.act(snapshot(false), ready);

        assertEquals(1, ready.calls);
        assertEquals(1, bank.calls);
    }

    @Test
    public void stepIsNotExecutedAndTheStatusSaysWaitingWhenTheScriptIsNotReady() {
        FixedExecutor bank = new FixedExecutor(StepExecutor.Result.WORKING);
        F2pAscentRunner runner = new F2pAscentRunner(new F2pAscentScript(), () -> Map.of(F2pRoute.BANK_SNAPSHOT, bank));

        runner.act(snapshot(false));
        runner.act(snapshot(false), () -> false);

        assertEquals(1, bank.calls);
        assertEquals(new F2pAscentRunner.Status(F2pAscentRunner.State.WAITING, "not ready"), runner.getStatus());
    }

    private static List<String> f2paLines(Runnable action) {
        Logger logger = (Logger) LoggerFactory.getLogger(F2pAscentRunner.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        try {
            action.run();
        } finally {
            logger.detachAppender(appender);
        }
        return appender.list.stream()
                .map(ILoggingEvent::getFormattedMessage)
                    .map(line -> line.replaceAll("tookMs=\\d+", "tookMs=N"))
                .filter(line -> line.startsWith(F2paLog.PREFIX))
                .collect(Collectors.toList());
    }

    @Test
    public void aStepThatKeepsWorkingLogsItsStateAndResultOnceNotEveryTick() {
        FixedExecutor bank = new FixedExecutor(StepExecutor.Result.WORKING);
        F2pAscentRunner runner = new F2pAscentRunner(new F2pAscentScript(), () -> Map.of(F2pRoute.BANK_SNAPSHOT, bank));

        List<String> lines = f2paLines(() -> {
            for (int tick = 0; tick < 5; tick++) {
                runner.act(snapshot(false));
            }
        });

        assertEquals(List.of(
                "[F2PA] event=executor step=bank-snapshot result=WORKING status=\"fixed WORKING\" tookMs=N",
                "[F2PA] event=runner state=WORKING from=IDLE step=bank-snapshot detail=\"fixed WORKING\""), lines);
    }

    @Test
    public void aFailedStepLogsTheFailedStateWithItsReason() {
        FixedExecutor bank = new FixedExecutor(StepExecutor.Result.FAILED);
        F2pAscentRunner runner = new F2pAscentRunner(new F2pAscentScript(), () -> Map.of(F2pRoute.BANK_SNAPSHOT, bank));

        List<String> lines = f2paLines(() -> runner.act(snapshot(false)));

        assertEquals("[F2PA] event=runner state=FAILED from=IDLE step=bank-snapshot detail=\"fixed FAILED\"", lines.get(1));
    }

    @Test
    public void stepChangeStopsThePreviousStepsExecutorOnce() {
        FixedExecutor bank = new FixedExecutor(StepExecutor.Result.WORKING);
        F2pAscentRunner runner = new F2pAscentRunner(new F2pAscentScript(), () -> Map.of(F2pRoute.BANK_SNAPSHOT, bank));

        runner.act(snapshot(false));
        assertEquals(0, bank.stops);
        // The bank is known now, so the plan moved on to the starter kit.
        runner.act(snapshot(true));
        runner.act(snapshot(true));

        assertEquals(1, bank.stops);
    }

    @Test
    public void failedStepStopsItsExecutor() {
        FixedExecutor bank = new FixedExecutor(StepExecutor.Result.FAILED);
        F2pAscentRunner runner = new F2pAscentRunner(new F2pAscentScript(), () -> Map.of(F2pRoute.BANK_SNAPSHOT, bank));

        runner.act(snapshot(false));

        assertEquals(1, bank.stops);
    }

    @Test
    public void shutdownStopsTheRunningExecutor() {
        FixedExecutor bank = new FixedExecutor(StepExecutor.Result.WORKING);
        F2pAscentRunner runner = new F2pAscentRunner(new F2pAscentScript(), () -> Map.of(F2pRoute.BANK_SNAPSHOT, bank));

        runner.act(snapshot(false));
        runner.shutdown();

        assertEquals(1, bank.stops);
    }

    private static Optional<F2pAscentScript.Snapshot> miningSnapshot(int mining) {
        Step gated = new Step(F2pRoute.BANK_SNAPSHOT, "Needs Mining", Step.Kind.GATHER, Requirements.bankKnown(),
                List.of(Requirements.skillAtLeast(net.runelite.api.Skill.MINING, 10)));
        AccountState account = AccountState.builder().levels(Map.of(net.runelite.api.Skill.MINING, mining)).build();
        return Optional.of(new F2pAscentScript.Snapshot(account, Planner.plan(List.of(gated), account),
                TradeUnlock.evaluate(account)));
    }

    /** The Grand Exchange steps ran (and failed for good) while trading was still locked. */
    @Test
    public void aStepWaitsUntilItsRequirementsAreMetThenRuns() {
        FixedExecutor bank = new FixedExecutor(StepExecutor.Result.WORKING);
        F2pAscentRunner runner = new F2pAscentRunner(new F2pAscentScript(), () -> Map.of(F2pRoute.BANK_SNAPSHOT, bank));

        runner.act(miningSnapshot(5));

        assertEquals(0, bank.calls);
        assertEquals(new F2pAscentRunner.Status(F2pAscentRunner.State.WAITING, "needs Mining 5/10"), runner.getStatus());

        runner.act(miningSnapshot(10));
        assertEquals(1, bank.calls);
    }

    /** The Grand Exchange waits for the hours played, which only a prep can read. */
    @Test
    public void onlyAPrepForTheRequirementsActsWhileTheStepWaits() {
        FixedExecutor bank = new FixedExecutor(StepExecutor.Result.WORKING);
        F2pAscentRunner runner = new F2pAscentRunner(new F2pAscentScript(), () -> Map.of(F2pRoute.BANK_SNAPSHOT, bank));
        FakeRoom prep = new FakeRoom();
        prep.due = true;
        runner.prepare(prep);

        runner.act(miningSnapshot(5));
        assertEquals(0, prep.makes);
        prep.beforeRequirements = true;
        runner.act(miningSnapshot(5));
        assertEquals(1, prep.makes);
        assertEquals(0, bank.calls);
        runner.act(miningSnapshot(5));
        assertEquals(new F2pAscentRunner.Status(F2pAscentRunner.State.WAITING, "needs Mining 5/10"), runner.getStatus());
    }

    @Test
    public void aStartedStepGoesOnWhenItUsesItsRequiredItemsUp() {
        FixedExecutor bank = new FixedExecutor(StepExecutor.Result.WORKING);
        F2pAscentRunner runner = new F2pAscentRunner(new F2pAscentScript(), () -> Map.of(F2pRoute.BANK_SNAPSHOT, bank));

        runner.act(miningSnapshot(10));
        runner.act(miningSnapshot(5));

        assertEquals(2, bank.calls);
    }

    /** An action that did not land, then one that did. */
    private static final class MissingExecutor implements StepExecutor {
        private int calls;
        private boolean missed = true;
        private boolean quick;

        @Override
        public Result execute(Step step) {
            calls++;
            return Result.WORKING;
        }

        @Override
        public boolean missed() {
            return missed;
        }

        @Override
        public boolean quick() {
            return quick;
        }

        @Override
        public String status() {
            return "call " + calls;
        }
    }

    /** At a fast pace a few quick misses would else fail a step within a second. */
    @Test
    public void afterAMissTheNextTryWaitsButAfterAHitItDoesNot() {
        MissingExecutor executor = new MissingExecutor();
        F2pAscentRunner runner = new F2pAscentRunner(new F2pAscentScript(), () -> Map.of(F2pRoute.BANK_SNAPSHOT, executor));

        runner.act(snapshot(false));
        for (int tick = 0; tick < Ticks.in(600); tick++) {
            runner.act(snapshot(false));
            assertEquals("held", 1, executor.calls);
        }
        executor.missed = false;
        runner.act(snapshot(false));
        assertEquals(2, executor.calls);
        runner.act(snapshot(false));
        assertEquals("no wait after an action that landed", 3, executor.calls);
    }

    /** Watching an action goes on almost at once; every other tick keeps the pace its limits count in. */
    @Test
    public void onlyAQuickStepSkipsTheNormalPause() {
        MissingExecutor executor = new MissingExecutor();
        F2pAscentRunner runner = new F2pAscentRunner(new F2pAscentScript(), () -> Map.of(F2pRoute.BANK_SNAPSHOT, executor));
        long pause = java.util.concurrent.TimeUnit.MILLISECONDS.toNanos(Ticks.TICK_MS);

        executor.missed = false;
        runner.act(snapshot(false));
        assertFalse(runner.due(pause - 1));
        assertTrue(runner.due(pause));

        executor.quick = true;
        runner.act(snapshot(false));
        assertTrue(runner.due(0));

        FakeRoom grave = new FakeRoom();
        grave.due = true;
        runner.prepare(grave);
        runner.act(snapshot(false));
        assertFalse("a prep counts its limits in normal ticks", runner.due(0));

        executor.missed = true;
        runner.act(snapshot(false));
        assertFalse("the pause after a miss is counted in normal ticks", runner.due(0));
    }

    @Test
    public void aStepReportingDoneHasTheAccountReadAtOnceAndOnlyOnce() {
        F2pAscentScript reader = org.mockito.Mockito.mock(F2pAscentScript.class);
        FixedExecutor bank = new FixedExecutor(StepExecutor.Result.DONE);
        F2pAscentRunner runner = new F2pAscentRunner(reader, () -> Map.of(F2pRoute.BANK_SNAPSHOT, bank));

        runner.act(snapshot(false));
        runner.act(snapshot(false));

        org.mockito.Mockito.verify(reader).refresh();
    }
}
