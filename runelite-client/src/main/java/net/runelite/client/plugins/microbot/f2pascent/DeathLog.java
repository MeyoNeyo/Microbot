package net.runelite.client.plugins.microbot.f2pascent;

import java.time.Instant;
import java.util.Optional;
import javax.inject.Inject;
import javax.inject.Singleton;
import lombok.Value;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.config.ConfigManager;

/**
 * Where the account died last, until its grave is dealt with, and whether Death keeps items of an earlier
 * one: a grave that runs out, or is still there at the next death, goes to him. Kept per account in the settings: a grave
 * outlives the client (its timer stands still while logged out), and Microbot itself remembers the
 * spot only while the client runs.
 */
@Slf4j
@Singleton
class DeathLog {
    static final String SPOT = "deathSpot";
    static final String TIME = "deathTime";
    static final String KEPT = "keptByDeath";

    @Value
    static class Death {
        WorldPoint spot;
        Instant time;
    }

    private final ConfigManager config;

    @Inject
    DeathLog(ConfigManager config) {
        this.config = config;
    }

    /** Logged at once, so a test run knows not to close the client before the grave is dealt with. */
    synchronized void record(WorldPoint spot, Instant time) {
        setKept(last().isPresent() || keptByDeath());
        config.setRSProfileConfiguration(F2pAscentConfig.GROUP, SPOT, spot);
        config.setRSProfileConfiguration(F2pAscentConfig.GROUP, TIME, time);
        log.info(F2paLog.format("death", "at", spot));
    }

    synchronized Optional<Death> last() {
        WorldPoint spot = config.getRSProfileConfiguration(F2pAscentConfig.GROUP, SPOT, WorldPoint.class);
        Instant time = config.getRSProfileConfiguration(F2pAscentConfig.GROUP, TIME, Instant.class);
        return spot == null || time == null ? Optional.empty() : Optional.of(new Death(spot, time));
    }

    /** Whether Death's Office has items to fetch. */
    synchronized boolean keptByDeath() {
        Boolean kept = config.getRSProfileConfiguration(F2pAscentConfig.GROUP, KEPT, Boolean.class);
        // Never written with a death on record: that death may have come after another. One look settles it.
        return kept == null ? last().isPresent() : kept;
    }

    /** The grave ran out: what was in it is with Death now. */
    synchronized void ranOut(Death death) {
        setKept(true);
        forget(death);
    }

    synchronized void fetchedFromDeath() {
        setKept(false);
    }

    private void setKept(boolean kept) {
        config.setRSProfileConfiguration(F2pAscentConfig.GROUP, KEPT, kept);
    }

    /** Its grave is dealt with; a later death stays. */
    synchronized void forget(Death death) {
        if (last().filter(death::equals).isPresent()) {
            config.unsetRSProfileConfiguration(F2pAscentConfig.GROUP, SPOT);
            config.unsetRSProfileConfiguration(F2pAscentConfig.GROUP, TIME);
        }
    }
}
