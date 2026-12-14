package net.runelite.client.plugins.microbot.f2pascent;

import static org.junit.Assert.assertEquals;

import java.util.Map;
import java.util.Optional;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import org.junit.Test;

public class F2pAscentRunnerTest {
    /** Counts its calls and always answers the same. */
    private static final class FixedExecutor implements StepExecutor {
        private final Result result;
        private int calls;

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

        assertEquals(new F2pAscentRunner.Status(F2pAscentRunner.State.WAITING_FOR_EXECUTOR,
                "No executor yet for Cook's Assistant"), runner.getStatus());
    }

    @Test
    public void currentStepRunsOnItsExecutor() {
        FixedExecutor bank = new FixedExecutor(StepExecutor.Result.WORKING);
        F2pAscentRunner runner = new F2pAscentRunner(new F2pAscentScript(), () -> Map.of(F2pRoute.BANK_SNAPSHOT, bank));

        runner.act(snapshot(false));

        assertEquals(1, bank.calls);
        assertEquals(new F2pAscentRunner.Status(F2pAscentRunner.State.WORKING, "Open the bank once: fixed WORKING"),
                runner.getStatus());
    }

    @Test
    public void failedStepStopsTheRunnerActing() {
        FixedExecutor bank = new FixedExecutor(StepExecutor.Result.FAILED);
        F2pAscentRunner runner = new F2pAscentRunner(new F2pAscentScript(), () -> Map.of(F2pRoute.BANK_SNAPSHOT, bank));

        runner.act(snapshot(false));
        runner.act(snapshot(false));

        assertEquals(1, bank.calls);
        assertEquals(new F2pAscentRunner.Status(F2pAscentRunner.State.FAILED, "Open the bank once: fixed FAILED"),
                runner.getStatus());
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
    public void stepIsNotExecutedWhenTheScriptIsNotReady() {
        FixedExecutor bank = new FixedExecutor(StepExecutor.Result.WORKING);
        F2pAscentRunner runner = new F2pAscentRunner(new F2pAscentScript(), () -> Map.of(F2pRoute.BANK_SNAPSHOT, bank));

        runner.act(snapshot(false), () -> false);

        assertEquals(0, bank.calls);
    }
}
