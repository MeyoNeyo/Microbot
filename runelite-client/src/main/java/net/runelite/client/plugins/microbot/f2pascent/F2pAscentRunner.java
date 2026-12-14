package net.runelite.client.plugins.microbot.f2pascent;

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
 * acting until it is restarted.
 */
@Slf4j
@Singleton
public class F2pAscentRunner extends Script {
    private static final long TICK_MS = 600;

    public enum State {
        IDLE,
        WORKING,
        WAITING_FOR_EXECUTOR,
        FAILED
    }

    @Value
    public static class Status {
        State state;
        String message;
    }

    private static final Status NOT_STARTED = new Status(State.IDLE, "Not started");

    private final F2pAscentScript reader;
    private final Supplier<Map<String, StepExecutor>> newExecutors;
    private volatile Map<String, StepExecutor> executors;
    private volatile Status status = NOT_STARTED;

    @Inject
    F2pAscentRunner(F2pAscentScript reader) {
        this(reader, StepExecutors::create);
    }

    F2pAscentRunner(F2pAscentScript reader, Supplier<Map<String, StepExecutor>> newExecutors) {
        this.reader = reader;
        this.newExecutors = newExecutors;
        this.executors = newExecutors.get();
    }

    public Status getStatus() {
        return status;
    }

    public boolean start() {
        if (isRunning()) {
            return true;
        }
        executors = newExecutors.get();
        status = new Status(State.IDLE, "Waiting for the plan");
        mainScheduledFuture = scheduledExecutorService.scheduleWithFixedDelay(() -> {
            try {
                act(reader.getSnapshot(), super::run);
            } catch (Exception ex) {
                log.error("F2P Ascent: runner tick failed", ex);
            }
        }, 0, TICK_MS, TimeUnit.MILLISECONDS);
        return true;
    }

    @Override
    public void shutdown() {
        super.shutdown();
        status = NOT_STARTED;
    }

    void act(Optional<F2pAscentScript.Snapshot> snapshot) {
        act(snapshot, () -> true);
    }

    /**
     * {@code ready} is {@code Script.run()}: its readiness check also toggles run, drinks stamina
     * and runs blocking events, so it is called only when a step will really be executed.
     */
    void act(Optional<F2pAscentScript.Snapshot> snapshot, BooleanSupplier ready) {
        if (status.getState() == State.FAILED) {
            return;
        }
        if (snapshot.isEmpty()) {
            status = new Status(State.IDLE, "Waiting for the plan");
            return;
        }
        Optional<Plan.Current> current = snapshot.get().getPlan().getCurrent();
        if (current.isEmpty()) {
            status = new Status(State.IDLE, "Route complete");
            return;
        }
        Step step = current.get().getStep();
        StepExecutor executor = executors.get(step.getId());
        if (executor == null) {
            status = new Status(State.WAITING_FOR_EXECUTOR, "No executor yet for " + step.getTitle());
            return;
        }
        if (!ready.getAsBoolean()) {
            return;
        }
        StepExecutor.Result result = executor.execute(step);
        String message = step.getTitle() + ": " + executor.status();
        if (result == StepExecutor.Result.FAILED) {
            log.warn("F2P Ascent: stopped acting, {}", message);
            status = new Status(State.FAILED, message);
        } else {
            status = new Status(State.WORKING, message);
        }
        Microbot.status = message;
    }
}
