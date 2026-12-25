package net.runelite.client.plugins.microbot.f2pascent;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import net.runelite.api.coords.WorldPoint;
import org.junit.Test;

public class RespawnTest {
    private static final WorldPoint SWAMP = new WorldPoint(3192, 3180, 0);
    private static final WorldPoint LUMBRIDGE = new WorldPoint(3221, 3220, 0);

    private long now;
    private int hitpoints;
    private WorldPoint here = SWAMP;
    private final Respawn respawn = new Respawn(() -> now, () -> hitpoints, () -> here);

    @Test
    public void nothingIsPendingWithoutADeath() {
        assertFalse(respawn.pending());
    }

    /** The hitpoints may come back a moment before the player is moved, and the other way round. */
    @Test
    public void aDeathIsPendingUntilThePlayerStandsAliveElsewhere() {
        respawn.died(SWAMP);
        assertTrue(respawn.pending());

        hitpoints = 25;
        assertTrue("still lying in the swamp", respawn.pending());

        hitpoints = 0;
        here = LUMBRIDGE;
        assertTrue("moved, not alive yet", respawn.pending());

        hitpoints = 25;
        assertFalse(respawn.pending());

        here = SWAMP;
        assertFalse("walking back later is no new death", respawn.pending());
    }

    @Test
    public void aDeathWhereThePlayerComesBackDoesNotWaitForEver() {
        respawn.died(LUMBRIDGE);
        here = LUMBRIDGE;
        hitpoints = 25;
        assertTrue(respawn.pending());

        now += Respawn.LONGEST_NANOS;

        assertFalse(respawn.pending());
    }
}
