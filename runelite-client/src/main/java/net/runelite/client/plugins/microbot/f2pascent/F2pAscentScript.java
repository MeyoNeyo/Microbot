package net.runelite.client.plugins.microbot.f2pascent;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import javax.inject.Inject;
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
    /** One extra read on the reader thread; null while stopped. */
    private volatile Runnable readNow;
    /** The last logged plan line; a plan is logged only when this line changes. */
    private String lastPlanLine;
    private volatile Boolean lastLoggedIn;
    @Inject
    private Playtime playtime;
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
        Runnable read = () -> {
            try {
                tick(config, started);
            } catch (Exception ex) {
                log.error(F2paLog.format("error", "where", "reader", "reason", ex), ex);
            }
        };
        started.scheduleWithFixedDelay(read, 0, TICK_MS, TimeUnit.MILLISECONDS);
        // On the reader's own thread, so reads never overlap; refused once stop() shut it down.
        readNow = () -> {
            try {
                started.execute(read);
            } catch (RejectedExecutionException ex) {
                log.debug("reader stopped before the extra read", ex);
            }
        };
        executor = started;
    }

    /** Reads the account now instead of at the next tick; does nothing while stopped. */
    void refresh() {
        Runnable read = readNow;
        if (read != null) {
            read.run();
        }
    }

    public synchronized void stop() {
        if (executor != null) {
            executor.shutdownNow();
            executor = null;
            readNow = null;
        }
        snapshot.set(null);
        lastPlanLine = null;
        lastLoggedIn = null;
    }

    private void tick(F2pAscentConfig config, ScheduledExecutorService owner) {
        boolean loggedIn = Microbot.isLoggedIn();
        playtime.tick(loggedIn);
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
        Optional<AccountState> read = AccountStateReader.read(config.tradingUnlockedManual(), playtime);
        if (read.isEmpty() || owner.isShutdown()) {
            return;
        }
        AccountState account = read.get();
        Plan plan = Planner.plan(route, account);
        TradeUnlock.Result trade = TradeUnlock.evaluate(account);
        if (trade.getCheck() == Check.MET && !trade.isManual()) {
            playtime.onUnlocked();
        }
        Snapshot next = new Snapshot(account, plan, trade);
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
