package net.runelite.client.plugins.microbot.f2pascent;

import java.util.OptionalInt;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;
import javax.inject.Inject;
import javax.inject.Singleton;
import net.runelite.client.config.ConfigManager;

/**
 * How long the account has been played, for the trade restriction. The game shows it only in the
 * Character Summary ({@link PlaytimeReader}), so it is read there once per login, since the account
 * may have been played elsewhere, and counted on from there. The last reading and the moment all trade
 * rules were met are kept per account; after that nothing is read or counted any more.
 */
@Singleton
class Playtime {
    static final String READING = "playtimeMinutes";
    static final String UNLOCKED = "tradeUnlocked";
    /**
     * A world hop is shorter than this: no time to play elsewhere, so no new reading. Any longer gap between
     * two ticks, also one with the plugin off or the computer asleep, is not counted and is read again.
     */
    static final long HOP_NANOS = TimeUnit.SECONDS.toNanos(30);

    private final ConfigManager config;
    private final LongSupplier nanos;
    /** RuneLite's key for the account logged in last; null before the first login. */
    private String account;
    private boolean online;
    private boolean unlocked;
    private boolean read;
    /** Negative while unknown. */
    private long played = -1;
    private long countedAt;

    @Inject
    Playtime(ConfigManager config) {
        this(config, System::nanoTime);
    }

    Playtime(ConfigManager config, LongSupplier nanos) {
        this.config = config;
        this.nanos = nanos;
    }

    /** Called about every second: counts the time online, and notices a login. */
    synchronized void tick(boolean loggedIn) {
        String key = loggedIn ? config.getRSProfileKey() : null;
        if (key == null) {
            online = false;
            return;
        }
        long now = nanos.getAsLong();
        if (!key.equals(account) || now - countedAt >= HOP_NANOS) {
            account = key;
            read = false;
            Integer reading = config.getConfiguration(F2pAscentConfig.GROUP, key, READING, Integer.class);
            // Time only goes up, so an older reading is still a safe lower bound.
            played = reading == null ? -1 : TimeUnit.MINUTES.toNanos(reading);
            unlocked = Boolean.TRUE.equals(config.getConfiguration(F2pAscentConfig.GROUP, key, UNLOCKED, Boolean.class));
        } else if (played >= 0) {
            played += now - countedAt;
        }
        online = true;
        countedAt = now;
    }

    synchronized OptionalInt minutes() {
        return played < 0 ? OptionalInt.empty() : OptionalInt.of((int) TimeUnit.NANOSECONDS.toMinutes(played));
    }

    /** Not once the hours are there: those cannot be lost again. */
    synchronized boolean needsReading() {
        return online && !read && !unlocked && played < TimeUnit.HOURS.toNanos(TradeUnlock.HOURS_PLAYED);
    }

    /** What the game showed just now. */
    synchronized void onRead(int minutes) {
        read = true;
        played = TimeUnit.MINUTES.toNanos(minutes);
        countedAt = nanos.getAsLong();
        config.setConfiguration(F2pAscentConfig.GROUP, account, READING, minutes);
    }

    /** The game would not show it; the next login tries again. */
    synchronized void giveUpReading() {
        read = true;
    }

    synchronized boolean isUnlocked() {
        return unlocked;
    }

    /** All trade rules were met: remembered, so they are never checked again for this account. */
    synchronized void onUnlocked() {
        if (!unlocked && account != null) {
            unlocked = true;
            config.setConfiguration(F2pAscentConfig.GROUP, account, UNLOCKED, true);
        }
    }
}
