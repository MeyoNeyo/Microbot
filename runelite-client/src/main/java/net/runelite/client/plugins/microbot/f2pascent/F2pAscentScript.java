package net.runelite.client.plugins.microbot.f2pascent;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import javax.inject.Singleton;
import lombok.Value;
import lombok.extern.slf4j.Slf4j;
import net.runelite.client.plugins.microbot.Microbot;

/**
 * Re-reads the account every second, plans the route and publishes the result for the overlay.
 * Read-only, so it deliberately does not extend {@code Script}: scheduling on a Script's executor
 * posts {@code ScriptStarted}, which lifts the auto-login suppression, and {@code Script.run()}
 * toggles run and drinks stamina potions. It owns a single daemon thread instead.
 * Singleton so the plugin and the overlay share one instance.
 */
@Slf4j
@Singleton
public class F2pAscentScript {
    private static final long TICK_MS = 1000;

    @Value
    public static class Snapshot {
        AccountState account;
        Plan plan;
        TradeUnlock.Result trade;
    }

    private final List<Step> route = F2pRoute.build();
    private final AtomicReference<Snapshot> snapshot = new AtomicReference<>();
    private ScheduledExecutorService executor;
    private String lastStepId;

    /** The latest published state; empty until the first read after login. */
    public Optional<Snapshot> getSnapshot() {
        return Optional.ofNullable(snapshot.get());
    }

    public synchronized void start(F2pAscentConfig config) {
        if (executor != null) {
            return;
        }
        ScheduledExecutorService started = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "f2p-ascent-reader");
            thread.setDaemon(true);
            return thread;
        });
        started.scheduleWithFixedDelay(() -> {
            try {
                tick(config, started);
            } catch (Exception ex) {
                log.error("F2P Ascent: reading account state failed", ex);
            }
        }, 0, TICK_MS, TimeUnit.MILLISECONDS);
        executor = started;
    }

    public synchronized void stop() {
        if (executor != null) {
            executor.shutdownNow();
            executor = null;
        }
        snapshot.set(null);
        lastStepId = null;
    }

    private void tick(F2pAscentConfig config, ScheduledExecutorService owner) {
        if (!Microbot.isLoggedIn()) {
            snapshot.set(null);
            return;
        }
        Optional<AccountState> read = AccountStateReader.read(config.tradingUnlockedManual());
        if (read.isEmpty() || owner.isShutdown()) {
            return;
        }
        AccountState account = read.get();
        Plan plan = Planner.plan(route, account);
        Snapshot next = new Snapshot(account, plan, TradeUnlock.evaluate(account));
        synchronized (this) {
            // A tick that was already running when stop() ran must not republish.
            if (owner != executor) {
                return;
            }
            snapshot.set(next);
            String stepId = plan.getCurrent().map(current -> current.getStep().getId()).orElse(null);
            if (!Objects.equals(stepId, lastStepId)) {
                lastStepId = stepId;
                log.info("F2P Ascent: {}/{} done, now {}", plan.getDone().size(), plan.getTotalSteps(),
                        plan.getCurrent().map(current -> current.getStep().getTitle()).orElse("route complete"));
            }
        }
    }
}
