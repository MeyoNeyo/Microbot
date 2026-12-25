package net.runelite.client.plugins.microbot.f2pascent;

import java.time.Duration;
import java.util.function.IntSupplier;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import net.runelite.api.Skill;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.plugins.microbot.util.player.Rs2Player;

/**
 * Whether the player lies dead and is not back yet. A walk begun in those seconds is planned from the spot
 * of the death: after the respawn the walker held on to that route and ran to and fro behind the wall of
 * Lumbridge Castle (run 2026-12-25T22-15-10).
 */
final class Respawn {
    /** A respawn sets the player down farther off than a step or two. */
    private static final int MOVED = 5;
    /** For a death right where the player comes back. */
    static final long LONGEST_NANOS = Duration.ofSeconds(10).toNanos();

    private final LongSupplier nanos;
    private final IntSupplier hitpoints;
    private final Supplier<WorldPoint> here;
    private WorldPoint diedAt;
    private long diedAtNanos;

    Respawn() {
        this(System::nanoTime, () -> Rs2Player.getBoostedSkillLevel(Skill.HITPOINTS), Rs2Player::getWorldLocation);
    }

    Respawn(LongSupplier nanos, IntSupplier hitpoints, Supplier<WorldPoint> here) {
        this.nanos = nanos;
        this.hitpoints = hitpoints;
        this.here = here;
    }

    /** Called on the client thread as the player dies. */
    synchronized void died(WorldPoint spot) {
        diedAt = spot;
        diedAtNanos = nanos.getAsLong();
    }

    /** True from the death until the player stands alive somewhere else. */
    boolean pending() {
        WorldPoint spot;
        long since;
        synchronized (this) {
            spot = diedAt;
            since = diedAtNanos;
        }
        if (spot == null) {
            return false;
        }
        // Read outside the lock: these wait for the client thread, which may be waiting in died().
        WorldPoint now = here.get();
        boolean back = now != null && now.distanceTo(spot) > MOVED && hitpoints.getAsInt() > 0;
        if (!back && nanos.getAsLong() - since < LONGEST_NANOS) {
            return true;
        }
        synchronized (this) {
            if (diedAtNanos == since) {
                diedAt = null;
            }
        }
        return false;
    }
}
