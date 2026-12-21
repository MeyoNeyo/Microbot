package net.runelite.client.plugins.microbot.f2pascent;

import static net.runelite.client.plugins.microbot.util.Global.sleepUntil;

import java.util.function.LongSupplier;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import net.runelite.client.plugins.microbot.util.player.Rs2Player;
import net.runelite.client.plugins.microbot.util.walker.WalkerState;

/**
 * Makes ashes the free-to-play way, one game action per call: chop a tree for logs, light them,
 * wait for the fire to burn out and take the ashes it leaves. Needs an axe and a tinderbox carried
 * (the kit takes them out of the bank first). FAILED after {@value #MAX_FAILED_ATTEMPTS} actions in a
 * row that did not land, or when no ashes show up {@link #BURN_PATIENCE_MS} after lighting.
 */
public class AshesExecutor implements StepExecutor {
    static final int MAX_FAILED_ATTEMPTS = 4;
    private static final int ARRIVE_DISTANCE = 6;
    static final int SEARCH_RADIUS = 15;
    private static final int ASHES_RADIUS = 4;
    private static final int CHOP_TIMEOUT_MS = 15_000;
    private static final int LIGHT_TIMEOUT_MS = 6000;
    private static final int TAKE_TIMEOUT_MS = 3000;
    /** A fire of normal logs burns for one to two minutes. */
    static final long BURN_PATIENCE_MS = 150_000;
    /** Fires that left no ashes before the step gives up; chopping and lighting in between succeed. */
    static final int MAX_BARE_FIRES = 2;

    private final Approach approach = new Approach();
    private final WorldPoint spot;
    private final LongSupplier clock;
    private int failedAttempts;
    /** When the fire was lit; 0 while none is burning. */
    private long litAt;
    private boolean burning;
    private int bareFires;
    private String status = "Not started";

    public AshesExecutor(WorldPoint spot) {
        this(spot, System::currentTimeMillis);
    }

    AshesExecutor(WorldPoint spot, LongSupplier clock) {
        this.spot = spot;
        this.clock = clock;
    }

    @Override
    public Result execute(Step step) {
        if (Rs2Inventory.hasItem(ItemID.ASHES)) {
            failedAttempts = 0;
            burning = false;
            status = "Have ashes";
            return Result.DONE;
        }
        if (Microbot.getRs2TileItemCache().query().withId(ItemID.ASHES).within(ASHES_RADIUS).interact("Take")) {
            if (!sleepUntil(() -> Rs2Inventory.hasItem(ItemID.ASHES), TAKE_TIMEOUT_MS)) {
                return failedAttempt("Could not take the ashes");
            }
            return working("Took the ashes");
        }
        if (burning) {
            long waited = clock.getAsLong() - litAt;
            if (waited >= BURN_PATIENCE_MS) {
                burning = false;
                bareFires++;
                status = "No ashes " + waited / 1000 + " s after lighting the fire (" + bareFires + "/"
                        + MAX_BARE_FIRES + ")";
                return bareFires < MAX_BARE_FIRES ? Result.WORKING : Result.FAILED;
            }
            status = "Waiting for the fire to burn out (" + waited / 1000 + " s)";
            return Result.WORKING;
        }
        if (!Rs2Inventory.hasItem(ItemID.TINDERBOX) || !Rs2Inventory.hasItem(ItemID.BRONZE_AXE)) {
            status = "Need a bronze axe and a tinderbox for the ashes";
            return Result.FAILED;
        }
        if (Rs2Inventory.hasItem(ItemID.LOGS)) {
            int logs = Rs2Inventory.count(ItemID.LOGS);
            if (!Rs2Inventory.combine(ItemID.TINDERBOX, ItemID.LOGS)
                    || !sleepUntil(() -> Rs2Inventory.count(ItemID.LOGS) < logs, LIGHT_TIMEOUT_MS)) {
                return failedAttempt("Could not light the logs here");
            }
            burning = true;
            litAt = clock.getAsLong();
            return working("Lit a fire");
        }
        WorldPoint here = Rs2Player.getWorldLocation();
        if (here == null || here.getPlane() != spot.getPlane() || here.distanceTo(spot) > SEARCH_RADIUS) {
            WalkerState walk = approach.step(spot, ARRIVE_DISTANCE);
            if (walk == WalkerState.MOVING) {
                status = "Walking to the trees";
                return Result.WORKING;
            }
            if (walk != WalkerState.ARRIVED) {
                return failedAttempt("Could not get to the trees (" + walk + ")");
            }
        }
        if (Rs2Player.isAnimating()) {
            if (sleepUntil(() -> Rs2Inventory.hasItem(ItemID.LOGS), CHOP_TIMEOUT_MS)) {
                return working("Chopped logs");
            }
            return failedAttempt("Chopping but got no logs");
        }
        if (!Microbot.getRs2TileObjectCache().query().withName("Tree").within(spot, SEARCH_RADIUS)
                .interact("Chop down")) {
            return failedAttempt("No tree to chop near the spot");
        }
        return working("Chopping a tree");
    }

    @Override
    public void stop() {
        approach.reset();
        burning = false;
        bareFires = 0;
    }

    @Override
    public String status() {
        return status;
    }

    private Result working(String what) {
        failedAttempts = 0;
        status = what;
        return Result.WORKING;
    }

    private Result failedAttempt(String reason) {
        failedAttempts++;
        status = reason + " (" + failedAttempts + "/" + MAX_FAILED_ATTEMPTS + ")";
        return failedAttempts < MAX_FAILED_ATTEMPTS ? Result.WORKING : Result.FAILED;
    }
}
