package net.runelite.client.plugins.microbot.f2pascent;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Arrays;
import net.runelite.api.coords.WorldPoint;
import org.junit.Test;

public class NearBanksTest {
    private final Prep fetcher = mock(Prep.class);
    private WorldPoint here;
    private final NearBanks near = new NearBanks(fetcher, () -> here);

    /** A client restarted beside the lesser demon, a few lobsters short of the kit. */
    @Test
    public void inMelzarsMazeAndOnCrandorNobodyIsSentToABank() {
        when(fetcher.due(any(), any())).thenReturn(true);
        for (WorldPoint shutIn : new WorldPoint[] {new WorldPoint(2935, 9650, 0), new WorldPoint(2928, 3252, 1),
                new WorldPoint(2834, 3256, 0), new WorldPoint(2855, 9637, 0)}) {
            here = shutIn;
            assertFalse(shutIn.toString(), near.due(null, null));
        }
        verify(fetcher, never()).due(any(), any());

        here = new WorldPoint(3047, 3205, 0);
        assertTrue("on the docks of Port Sarim", near.due(null, null));
    }

    @Test
    public void bothPrepsThatGoToABankAreHeldBack() {
        assertEquals(2, Arrays.stream(F2pAscentPlugin.preps(null, null)).filter(NearBanks.class::isInstance).count());
    }
}
