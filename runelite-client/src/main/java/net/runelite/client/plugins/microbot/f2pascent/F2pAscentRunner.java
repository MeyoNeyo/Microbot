package net.runelite.client.plugins.microbot.f2pascent;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import javax.inject.Inject;
import javax.inject.Singleton;
import lombok.Value;
import lombok.extern.slf4j.Slf4j;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.Script;

/**
 * Carries out the current route step. Unlike the reader ({@link F2pAscentScript}) it acts in game,
 * so it is a {@link Script}: it runs behind {@code Script.run()}'s readiness checks and announces
 * its start. Every tick it takes the reader's latest plan and hands the current step to the
 * executor registered for it; a step without one is shown, not run. After a FAILED step it stops
 * with the route until it is restarted, and only does what a prep must still do ({@link Prep#afterFailure()}).
 */
@Slf4j
@Singleton
public class F2pAscentRunner extends Script {
    /** How long an action that did not land gets before the next try. */
    private static final int MISS_TICKS = Ticks.in(600);

    public enum State {
        IDLE,
        /** Has a step to run but waits: for the plan, the step's requirements, or {@code Script.run()}'s readiness. */
        WAITING,
        WORKING,
        WAITING_FOR_EXECUTOR,
        FAILED
    }

    /** {@code detail} is short overlay text; the step it belongs to is the plan's current step. */
    @Value
    public static class Status {
        State state;
        String detail;
    }

    private static final Status NOT_STARTED = new Status(State.IDLE, "not started");
    private static final Status WAITING_FOR_PLAN = new Status(State.WAITING, "plan");

    /** What one executor call reported; logged only when it differs from the previous call. */
    @Value
    private static class ExecutorReport {
        String stepId;
        StepExecutor.Result result;
        String status;
    }

    private final F2pAscentScript reader;
    private final Supplier<Map<String, StepExecutor>> newExecutors;
    private volatile Map<String, StepExecutor> executors;
    private volatile Status status = NOT_STARTED;
    private ExecutorReport lastReport;
    /** Ticks left to wait after an action that did not land. */
    private int missTicks;
    /** Whether the last call asked for the next one almost at once. */
    private boolean quick;
    private long actedAt;
    /** The step whose executor ran last; its executor is stopped once another step is current. */
    private volatile String activeStepId;
    /** XP lamps to use between actions; none until the plugin hands them over. */
    private volatile Lamps lamps;
    /** Food eaten at low health, also while a busy executor runs; none until the plugin hands it over. */
    private volatile Food food;
    /** What gets a step ready before it acts (room, kit), in order; none until the plugin hands them over. */
    private volatile List<Prep> preps = List.of();

    /** Out of Death's Domain; none until the plugin hands it over. */
    private volatile DomainExit domainExit;

    /** Known from the game's death event; none until the plugin hands it over. */
    private volatile Respawn respawn;

    /** Logs out when the client is about to be closed; none until the plugin hands it over. */
    private volatile SafeStop safeStop;

    @Inject
    F2pAscentRunner(F2pAscentScript reader) {
        this(reader, StepExecutors::create);
    }

    F2pAscentRunner(F2pAscentScript reader, Supplier<Map<String, StepExecutor>> newExecutors) {
        this.reader = reader;
        this.newExecutors = newExecutors;
        this.executors = newExecutors.get();
    }

    /** Gets each step ready before it acts, the first prep that is due taking the tick. */
    void prepare(Prep... preps) {
        this.preps = List.of(preps);
    }

    /** Leaves Death's Domain before anything else is done, also after a failed step. */
    void leaveDomainWith(DomainExit domainExit) {
        this.domainExit = domainExit;
    }

    /** Does nothing between a death and the respawn. */
    void waitForRespawn(Respawn respawn) {
        this.respawn = respawn;
    }

    /** Ends what is going on and logs out once the client is asked to close, also after a failed step. */
    void stopSafelyWith(SafeStop safeStop) {
        this.safeStop = safeStop;
    }

    /** Eats when health runs low, before anything else, even in the middle of a quest's fight. */
    void eatWith(Food food) {
        this.food = food;
    }

    /** Uses XP lamps from the inventory between the route's actions. */
    void useLamps(Lamps lamps) {
        this.lamps = lamps;
    }

    public Status getStatus() {
        return status;
    }

    public boolean start() {
        if (isRunning()) {
            return true;
        }
        executors = newExecutors.get();
        lastReport = null;
        activeStepId = null;
        missTicks = 0;
        quick = false;
        setStatus(WAITING_FOR_PLAN, null);
        mainScheduledFuture = scheduledExecutorService.scheduleWithFixedDelay(() -> {
            if (!due(System.nanoTime())) {
                return;
            }
            try {
                act(reader.getSnapshot(), super::run);
            } catch (Exception ex) {
                log.error(F2paLog.format("error", "where", "runner", "reason", ex), ex);
            }
            actedAt = System.nanoTime();
        }, 0, Ticks.QUICK_MS, TimeUnit.MILLISECONDS);
        return true;
    }

    @Override
    public void shutdown() {
        super.shutdown();
        stopActive();
        setStatus(NOT_STARTED, null);
    }

    /** Whether the pause since the last tick is over; none while an executor watches its action. */
    boolean due(long now) {
        return quick || now - actedAt >= TimeUnit.MILLISECONDS.toNanos(Ticks.TICK_MS);
    }

    void act(Optional<F2pAscentScript.Snapshot> snapshot) {
        act(snapshot, () -> true);
    }

    /**
     * {@code ready} is {@code Script.run()}: its readiness check also toggles run, drinks stamina
     * and runs blocking events, so it is called only when a step will really be executed.
     */
    void act(Optional<F2pAscentScript.Snapshot> snapshot, BooleanSupplier ready) {
        quick = false;
        Respawn back = respawn;
        if (back != null && back.pending()) {
            return;
        }
        SafeStop closing = safeStop;
        if (closing != null && closing.pending()) {
            stopActive();
            Food meal = food;
            setStatus(new Status(State.WORKING, meal != null && meal.due() ? meal.eat() : closing.act()), null);
            return;
        }
        DomainExit exit = domainExit;
        if (exit != null && snapshot.isPresent() && exit.inside()) {
            stopActive();
            // Lets Microbot's own DeathEvent have its turn: it answers Death's questions.
            ready.getAsBoolean();
            String leaving = exit.leave();
            if (status.getState() != State.FAILED) {
                setStatus(new Status(State.WORKING, leaving), null);
            }
            return;
        }
        if (status.getState() == State.FAILED) {
            actWhileStopped(snapshot, ready);
            return;
        }
        if (snapshot.isEmpty()) {
            setStatus(WAITING_FOR_PLAN, null);
            return;
        }
        Optional<Plan.Current> current = snapshot.get().getPlan().getCurrent();
        if (current.isEmpty()) {
            stopActive();
            setStatus(new Status(State.IDLE, "route complete"), null);
            return;
        }
        Step step = current.get().getStep();
        if (!step.getId().equals(activeStepId)) {
            stopActive();
        }
        StepExecutor executor = executors.get(step.getId());
        if (executor == null) {
            setStatus(new Status(State.WAITING_FOR_EXECUTOR, ""), step);
            actWhileStopped(snapshot, ready);
            return;
        }
        // Only before the step starts: a step under way may use its required items up.
        Optional<Outcome> unmet = step.getId().equals(activeStepId) ? Optional.empty()
                : current.get().getRequirements().stream().filter(r -> r.getCheck() != Check.MET).findFirst();
        if (unmet.isPresent()) {
            AccountState account = snapshot.get().getAccount();
            Optional<Prep> first = preps.stream()
                    .filter(prep -> prep.beforeRequirements() && prep.due(step, account)).findFirst();
            if (first.isPresent() && ready.getAsBoolean()) {
                setStatus(new Status(State.WORKING, first.get().make(step, account)), step);
                return;
            }
            setStatus(new Status(State.WAITING, "needs " + unmet.get().getDetail()), step);
            return;
        }
        if (!ready.getAsBoolean()) {
            setStatus(new Status(State.WAITING, "not ready"), step);
            return;
        }
        Food eats = food;
        if (eats != null && eats.due()) {
            setStatus(new Status(State.WORKING, eats.eat()), step);
            return;
        }
        if (missTicks > 0) {
            missTicks--;
            return;
        }
        Lamps carried = lamps;
        if (carried != null && !executor.busy() && carried.due()) {
            // A quiet moment between actions (a quest reward lamp shows up as its step ends).
            setStatus(new Status(State.WORKING, carried.use()), step);
            missTicks = carried.missed() ? MISS_TICKS : 0;
            return;
        }
        boolean busy = executor.busy();
        for (Prep prep : preps) {
            if (busy && !prep.interruptsStep() || !prep.due(step, snapshot.get().getAccount())) {
                continue;
            }
            if (busy) {
                // Still the active step: it goes on where it was, whatever items it has used up.
                executor.stop();
            }
            setStatus(new Status(State.WORKING, prep.make(step, snapshot.get().getAccount())), step);
            missTicks = prep.missed() ? MISS_TICKS : 0;
            return;
        }
        activeStepId = step.getId();
        long before = System.nanoTime();
        StepExecutor.Result result = executor.execute(step);
        report(new ExecutorReport(step.getId(), result, executor.status()), (System.nanoTime() - before) / 1_000_000);
        missTicks = executor.missed() ? MISS_TICKS : 0;
        quick = missTicks == 0 && executor.quick();
        State state = result == StepExecutor.Result.FAILED ? State.FAILED : State.WORKING;
        if (result == StepExecutor.Result.FAILED) {
            stopActive();
        }
        setStatus(new Status(state, executor.status()), step);
        if (executor.ownsScriptStatus()) {
            Microbot.status = step.getTitle() + ": " + executor.status();
        }
    }

    /** The status keeps saying why the route stopped. */
    private void actWhileStopped(Optional<F2pAscentScript.Snapshot> snapshot, BooleanSupplier ready) {
        if (missTicks > 0) {
            missTicks--;
            return;
        }
        Optional<Step> step = snapshot.flatMap(read -> read.getPlan().getCurrent()).map(Plan.Current::getStep);
        if (step.isEmpty()) {
            return;
        }
        AccountState account = snapshot.get().getAccount();
        Optional<Prep> first = preps.stream()
                .filter(prep -> prep.afterFailure() && prep.due(step.get(), account)).findFirst();
        if (first.isEmpty() || !ready.getAsBoolean()) {
            return;
        }
        Food eats = food;
        if (eats != null && eats.due()) {
            Microbot.status = eats.eat();
            return;
        }
        Microbot.status = first.get().make(step.get(), account);
        missTicks = first.get().missed() ? MISS_TICKS : 0;
    }

    /** Stops the executor of the step that ran last, once; a no-op when none ran. */
    private void stopActive() {
        String stepId = activeStepId;
        activeStepId = null;
        StepExecutor executor = stepId == null ? null : executors.get(stepId);
        if (executor == null) {
            return;
        }
        try {
            executor.stop();
        } catch (Exception ex) {
            log.error(F2paLog.format("error", "where", "stop", "step", stepId, "reason", ex), ex);
        }
    }

    private void report(ExecutorReport report, long tookMs) {
        if (!report.equals(lastReport)) {
            lastReport = report;
            if (report.getResult() == StepExecutor.Result.DONE) {
                // The plan moves on at once instead of at the reader's next read.
                reader.refresh();
            }
            log.info(F2paLog.format("executor", "step", report.getStepId(), "result", report.getResult(),
                    "status", report.getStatus(), "tookMs", tookMs));
        }
    }

    /** Logs a change of state (not of detail alone), so a working step does not log every tick. */
    private void setStatus(Status next, Step step) {
        Status previous = status;
        status = next;
        if (previous.getState() == next.getState()) {
            return;
        }
        String line = F2paLog.format("runner", "state", next.getState(), "from", previous.getState(),
                "step", step == null ? null : step.getId(), "detail", next.getDetail());
        if (next.getState() == State.FAILED) {
            log.warn(line);
        } else {
            log.info(line);
        }
    }
}
