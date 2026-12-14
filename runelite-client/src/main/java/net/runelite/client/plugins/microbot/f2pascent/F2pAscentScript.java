package net.runelite.client.plugins.microbot.f2pascent;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import javax.inject.Singleton;
import lombok.Value;
import lombok.extern.slf4j.Slf4j;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.Script;

/**
 * Re-reads the account every second, plans the route and publishes the result for the overlay.
 * Read-only: it deliberately skips {@code super.run()}, whose readiness check also toggles run,
 * drinks stamina potions and executes queued blocking events. This script must never act.
 * Singleton so the plugin and the overlay share one instance.
 */
@Slf4j
@Singleton
public class F2pAscentScript extends Script {
    private static final long TICK_MS = 1000;

    @Value
    public static class Snapshot {
        AccountState account;
        Plan plan;
        TradeUnlock.Result trade;
    }

    private final List<Step> route = F2pRoute.build();
    private final AtomicReference<Snapshot> snapshot = new AtomicReference<>();
    private String lastStepId;

    /** The latest published state; empty until the first read after login. */
    public Optional<Snapshot> getSnapshot() {
        return Optional.ofNullable(snapshot.get());
    }

    public boolean run(F2pAscentConfig config) {
        if (isRunning()) {
            return true;
        }
        mainScheduledFuture = scheduledExecutorService.scheduleWithFixedDelay(() -> {
            try {
                tick(config);
            } catch (Exception ex) {
                log.error("F2P Ascent: reading account state failed", ex);
            }
        }, 0, TICK_MS, TimeUnit.MILLISECONDS);
        return true;
    }

    private void tick(F2pAscentConfig config) {
        if (Thread.currentThread().isInterrupted()) {
            return;
        }
        if (!Microbot.isLoggedIn()) {
            snapshot.set(null);
            return;
        }
        Optional<AccountState> read = AccountStateReader.read(config.tradingUnlockedManual());
        if (read.isEmpty()) {
            return;
        }
        AccountState account = read.get();
        Plan plan = Planner.plan(route, account);
        snapshot.set(new Snapshot(account, plan, TradeUnlock.evaluate(account)));

        Optional<Step> current = plan.getCurrent().map(Plan.Current::getStep);
        Microbot.status = "F2P Ascent: " + current.map(Step::getTitle).orElse("route complete");
        String stepId = current.map(Step::getId).orElse(null);
        if (!Objects.equals(stepId, lastStepId)) {
            lastStepId = stepId;
            log.info("F2P Ascent: {}/{} done, now {}", plan.getDone().size(), plan.getTotalSteps(),
                    current.map(Step::getTitle).orElse("route complete"));
        }
    }

    /**
     * Cancels only this loop. {@code super.shutdown()} also exits the shared walker, releases held
     * keys and clears the global pause flag, which would disturb whatever other script is running.
     */
    @Override
    public void shutdown() {
        if (mainScheduledFuture != null) {
            mainScheduledFuture.cancel(true);
        }
        snapshot.set(null);
        lastStepId = null;
    }
}
