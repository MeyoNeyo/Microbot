package net.runelite.client.plugins.microbot.f2pascent;

import static org.junit.Assert.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.lang.reflect.Type;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.config.ConfigManager;
import org.junit.Before;
import org.junit.Test;

public class DeathLogTest {
    private static final WorldPoint SPOT = new WorldPoint(3230, 3300, 0);
    private static final WorldPoint OTHER = new WorldPoint(3100, 3250, 0);

    private final ConfigManager config = mock(ConfigManager.class);
    private final Map<String, Object> saved = new HashMap<>();
    private final DeathLog deaths = new DeathLog(config);

    @Before
    public void setUp() {
        when(config.getRSProfileConfiguration(eq(F2pAscentConfig.GROUP), anyString(), any(Type.class)))
                .thenAnswer(i -> saved.get(i.<String>getArgument(1)));
        doAnswer(i -> saved.put(i.getArgument(1), i.getArgument(2)))
                .when(config).setRSProfileConfiguration(eq(F2pAscentConfig.GROUP), anyString(), any(Object.class));
        doAnswer(i -> saved.remove(i.<String>getArgument(1)))
                .when(config).unsetRSProfileConfiguration(eq(F2pAscentConfig.GROUP), anyString());
    }

    @Test
    public void aDeathOutlivesTheClient() {
        assertEquals(Optional.empty(), deaths.last());

        deaths.record(SPOT, Instant.ofEpochSecond(1));

        DeathLog afterRestart = new DeathLog(config);
        assertEquals(Optional.of(new DeathLog.Death(SPOT, Instant.ofEpochSecond(1))), afterRestart.last());
    }

    @Test
    public void whatIsRememberedOrForgottenIsWrittenToDisk() {
        deaths.save();
        verify(config).sendConfig();

        deaths.record(SPOT, Instant.ofEpochSecond(1));
        deaths.forget(deaths.last().orElseThrow());
        verify(config, times(2)).sendConfig();
    }

    @Test
    public void onlyTheDeathThatWasDealtWithIsForgotten() {
        deaths.record(SPOT, Instant.ofEpochSecond(1));
        DeathLog.Death first = deaths.last().orElseThrow();
        deaths.record(OTHER, Instant.ofEpochSecond(2));

        deaths.forget(first);
        assertEquals(OTHER, deaths.last().orElseThrow().getSpot());

        deaths.forget(deaths.last().orElseThrow());
        assertEquals(Optional.empty(), deaths.last());
    }

    @Test
    public void aDeathWhileAGraveStillStandsSendsThatOneToDeath() {
        deaths.record(SPOT, Instant.ofEpochSecond(1));
        assertEquals(false, deaths.keptByDeath());

        deaths.record(OTHER, Instant.ofEpochSecond(2));
        assertEquals(true, deaths.keptByDeath());

        deaths.fetchedFromDeath();
        assertEquals(false, deaths.keptByDeath());
    }

    @Test
    public void aGraveThatRanOutIsWithDeath() {
        deaths.record(SPOT, Instant.ofEpochSecond(1));

        deaths.ranOut(deaths.last().orElseThrow());

        assertEquals(true, deaths.keptByDeath());
        assertEquals(Optional.empty(), deaths.last());
    }

    /** Settings from before this was kept: the death on record may have come after another. */
    @Test
    public void aDeathOnRecordFromBeforeIsLookedIntoOnce() {
        saved.put(DeathLog.SPOT, SPOT);
        saved.put(DeathLog.TIME, Instant.ofEpochSecond(1));
        assertEquals(true, deaths.keptByDeath());

        deaths.fetchedFromDeath();
        assertEquals(false, deaths.keptByDeath());
    }
}
