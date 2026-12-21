package net.runelite.client.plugins.microbot.f2pascent;

import java.util.List;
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
    /** The last logged plan line; a plan is logged only when this line changes. */
    private String lastPlanLine;
    private volatile Boolean lastLoggedIn;
    private final LoginSettle loginSettle = new LoginSettle();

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
                log.error(F2paLog.format("error", "where", "reader", "reason", ex), ex);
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
        lastPlanLine = null;
        lastLoggedIn = null;
    }

    private void tick(F2pAscentConfig config, ScheduledExecutorService owner) {
        boolean loggedIn = Microbot.isLoggedIn();
        if (!Boolean.valueOf(loggedIn).equals(lastLoggedIn)) {
            lastLoggedIn = loggedIn;
            log.info(F2paLog.format("login", "loggedIn", loggedIn));
        }
        if (!loginSettle.settled(loggedIn)) {
            // Logged out, or just logged in with the caches still filling: publish nothing, so
            // the runner waits rather than acting on a half-read account.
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
            String planLine = F2paLog.plan(plan);
            if (!planLine.equals(lastPlanLine)) {
                lastPlanLine = planLine;
                log.info(planLine);
                log.info(F2paLog.doneSteps(plan));
            }
        }
    }
}
