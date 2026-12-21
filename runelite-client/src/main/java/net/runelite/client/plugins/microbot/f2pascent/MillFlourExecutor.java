package net.runelite.client.plugins.microbot.f2pascent;

import static net.runelite.client.plugins.microbot.util.Global.sleepUntil;

import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.ObjectID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import net.runelite.client.plugins.microbot.util.player.Rs2Player;
import net.runelite.client.plugins.microbot.util.walker.WalkerState;

/**
 * Mills flour at the mill north of Lumbridge until the inventory holds {@code target} pots of
 * flour, one game action per call: pick wheat, put one grain in the hopper on the top floor,
 * operate the controls, and once every grain is milled, fill the empty pots at the flour bin on
 * the ground floor. The bin's count is the game's own ({@link VarbitID#MILL_FLOUR}), so grain
 * already milled is never picked again. Each action counts only once its effect is observed;
 * {@value #MAX_FAILED_ATTEMPTS} failures in a row end the step as FAILED.
 */
public class MillFlourExecutor implements StepExecutor {
    private final Approach approach = new Approach();
    static final int MAX_FAILED_ATTEMPTS = 5;
    static final WorldPoint HOPPER = new WorldPoint(3166, 3307, 2);
    static final WorldPoint FLOUR_BIN = new WorldPoint(3166, 3306, 0);
    private static final int NEAR = 3;
    private static final int ACTION_TIMEOUT_MS = 6000;

    private final int target;
    private final GatherExecutor.Source wheat = GatherExecutor.Source.object("Wheat", "Pick");
    private GatherExecutor pickWheat;
    private int pickWheatFor = -1;
    /** Grain went into the hopper and the controls were not operated yet. */
    private boolean hopperLoaded;
    private int failedAttempts;
    private String status = "Not started";

    public MillFlourExecutor(int target) {
        this.target = target;
    }

    @Override
    public Result execute(Step step) {
        int flour = Rs2Inventory.count(ItemID.POT_FLOUR);
        if (flour >= target) {
            return done("Have " + flour + " pots of flour");
        }
        if (!Rs2Inventory.hasItem(ItemID.POT_EMPTY)) {
            status = "No empty pot for flour (" + flour + "/" + target + ")";
            return Result.FAILED;
        }
        int inBin = Microbot.getVarbitValue(VarbitID.MILL_FLOUR);
        int grain = Rs2Inventory.count(ItemID.GRAIN);
        int toMill = target - flour - inBin;
        if (hopperLoaded) {
            return operateControls(inBin);
        }
        if (toMill > grain) {
            return pickWheat(toMill);
        }
        if (toMill > 0) {
            return loadHopper(grain);
        }
        return emptyBin(flour);
    }

    @Override
    public void stop() {
        approach.reset();
        if (pickWheat != null) {
            pickWheat.stop();
        }
    }

    @Override
    public String status() {
        return status;
    }

    private Result pickWheat(int grainWanted) {
        if (pickWheat == null || pickWheatFor != grainWanted) {
            pickWheat = new GatherExecutor(F2pRoute.LUMBRIDGE_WHEAT_FIELD, wheat, ItemID.GRAIN, grainWanted, "grain");
            pickWheatFor = grainWanted;
        }
        Result result = pickWheat.execute(null);
        status = "Wheat: " + pickWheat.status();
        // The gather step is done with the grain; the milling goes on.
        return result == Result.DONE ? Result.WORKING : result;
    }

    private Result loadHopper(int grain) {
        if (!near(HOPPER)) {
            return walkTo(HOPPER, "the hopper");
        }
        if (!Rs2Inventory.useItemOnObject(ItemID.GRAIN, ObjectID.HOPPER1)
                || !sleepUntil(() -> Rs2Inventory.count(ItemID.GRAIN) < grain, ACTION_TIMEOUT_MS)) {
            return failedAttempt("Could not put grain in the hopper");
        }
        hopperLoaded = true;
        return working("Grain in the hopper");
    }

    private Result operateControls(int inBin) {
        if (!near(HOPPER)) {
            return walkTo(HOPPER, "the hopper controls");
        }
        if (!Microbot.getRs2TileObjectCache().query().withId(ObjectID.HOPPERLEVERS1).interact("Operate")
                || !sleepUntil(() -> Microbot.getVarbitValue(VarbitID.MILL_FLOUR) > inBin, ACTION_TIMEOUT_MS)) {
            return failedAttempt("Operating the hopper controls milled nothing");
        }
        hopperLoaded = false;
        return working("Milled, " + (inBin + 1) + " in the flour bin");
    }

    private Result emptyBin(int flour) {
        // The scene holds the bin by its base id; the flour form is only its impostor.
        if (!near(FLOUR_BIN)) {
            return walkTo(FLOUR_BIN, "the flour bin");
        }
        if (!Microbot.getRs2TileObjectCache().query().withIds(ObjectID.MILLBASE, ObjectID.MILLBASE_FLOUR).interact("Empty")
                || !sleepUntil(() -> Rs2Inventory.count(ItemID.POT_FLOUR) > flour, ACTION_TIMEOUT_MS)) {
            return failedAttempt("Could not fill a pot at the flour bin");
        }
        return working("Pots of flour " + Rs2Inventory.count(ItemID.POT_FLOUR) + "/" + target);
    }

    private static boolean near(WorldPoint spot) {
        WorldPoint here = Rs2Player.getWorldLocation();
        return here != null && here.getPlane() == spot.getPlane() && here.distanceTo(spot) <= NEAR;
    }

    private Result walkTo(WorldPoint spot, String what) {
        WalkerState walk = approach.step(spot, NEAR - 1);
        if (walk == WalkerState.MOVING) {
            return working("Walking to " + what);
        }
        if (walk == WalkerState.ARRIVED) {
            return working("At " + what);
        }
        return failedAttempt("Could not get to " + what + " (" + walk + ")");
    }

    private Result done(String what) {
        failedAttempts = 0;
        status = what;
        return Result.DONE;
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
