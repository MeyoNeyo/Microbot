package net.runelite.client.plugins.microbot.f2pascent;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.HashMap;
import java.util.Map;
import java.util.OptionalInt;
import java.util.concurrent.TimeUnit;
import net.runelite.client.config.ConfigManager;
import org.junit.Before;
import org.junit.Test;

public class PlaytimeTest {
    private final ConfigManager config = mock(ConfigManager.class);
    private final Map<String, Object> saved = new HashMap<>();
    private String profile = "rsprofile.one";
    private long nanos;
    private Playtime playtime = new Playtime(config, () -> nanos);

    @Before
    public void setUp() {
        when(config.getRSProfileKey()).thenAnswer(i -> profile);
        when(config.getConfiguration(eq(F2pAscentConfig.GROUP), anyString(), anyString(), any(java.lang.reflect.Type.class)))
                .thenAnswer(i -> saved.get(i.getArgument(1) + "." + i.getArgument(2)));
        doAnswer(i -> saved.put(i.getArgument(1) + "." + i.getArgument(2), i.getArgument(3)))
                .when(config).setConfiguration(eq(F2pAscentConfig.GROUP), anyString(), anyString(), any(Object.class));
    }

    private void minutes(int minutes, boolean loggedIn) {
        nanos += TimeUnit.MINUTES.toNanos(minutes);
        playtime.tick(loggedIn);
    }

    @Test
    public void isReadOnceAndCountedOnFromThere() {
        assertFalse("not logged in", playtime.needsReading());
        minutes(0, true);
        assertTrue(playtime.needsReading());
        assertEquals(OptionalInt.empty(), playtime.minutes());

        playtime.onRead(300);
        for (int second = 0; second < 7 * 60; second++) {
            nanos += TimeUnit.SECONDS.toNanos(1);
            playtime.tick(true);
        }

        assertFalse(playtime.needsReading());
        assertEquals(OptionalInt.of(307), playtime.minutes());
    }

    /** The account may have been played on another device meanwhile. */
    @Test
    public void everyLoginReadsAgainButAWorldHopDoesNot() {
        minutes(0, true);
        playtime.onRead(300);
        playtime.tick(false);
        nanos += Playtime.HOP_NANOS - 1;
        playtime.tick(true);
        assertFalse(playtime.needsReading());

        minutes(0, false);
        minutes(60, false);
        minutes(0, true);

        assertTrue(playtime.needsReading());
        assertEquals("time offline is not played", OptionalInt.of(300), playtime.minutes());
    }

    /** The plugin was off or the computer asleep: nothing says the account was played meanwhile. */
    @Test
    public void timeNobodyCountedIsNotPlayedAndReadsAgain() {
        minutes(0, true);
        playtime.onRead(13 * 60);

        minutes(8 * 60, true);

        assertEquals(OptionalInt.of(13 * 60), playtime.minutes());
        assertTrue(playtime.needsReading());
    }

    @Test
    public void aRestartKnowsTheLastReadingAndReadsAgain() {
        minutes(0, true);
        playtime.onRead(300);

        playtime = new Playtime(config, () -> nanos);
        minutes(5, true);

        assertEquals(OptionalInt.of(300), playtime.minutes());
        assertTrue(playtime.needsReading());
    }

    @Test
    public void anotherAccountHasItsOwnTime() {
        minutes(0, true);
        playtime.onRead(300);
        playtime.onUnlocked();

        profile = "rsprofile.two";
        minutes(0, true);

        assertEquals(OptionalInt.empty(), playtime.minutes());
        assertFalse(playtime.isUnlocked());
        assertTrue(playtime.needsReading());
    }

    @Test
    public void nothingIsReadOnceTheHoursAreThereOrTradingIsUnlocked() {
        minutes(0, true);
        playtime.onRead(TradeUnlock.HOURS_PLAYED * 60);
        playtime = new Playtime(config, () -> nanos);
        minutes(0, true);
        assertFalse("the hours cannot be lost", playtime.needsReading());

        saved.clear();
        saved.put(profile + "." + Playtime.UNLOCKED, true);
        playtime = new Playtime(config, () -> nanos);
        minutes(0, true);
        assertTrue(playtime.isUnlocked());
        assertFalse(playtime.needsReading());
    }

    @Test
    public void givingUpLastsUntilTheNextLogin() {
        minutes(0, true);
        playtime.giveUpReading();
        assertFalse(playtime.needsReading());
        minutes(0, false);
        minutes(1, true);
        assertTrue(playtime.needsReading());
    }
}
