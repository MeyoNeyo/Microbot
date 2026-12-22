package net.runelite.client.plugins.microbot.f2pascent;

import static net.runelite.client.plugins.microbot.util.Global.sleepUntil;

import java.util.Optional;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.ObjectID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;

/**
 * Mills flour at the mill north of Lumbridge until the inventory holds {@code target} pots of
 * flour, one game action per call: pick wheat, put one grain in the hopper on the top floor,
 * operate the controls, and once every grain is milled, fill the empty pots at the flour bin on
 * the ground floor. The bin's count is the game's own ({@link VarbitID#MILL_FLOUR}), so grain
 * already milled is never picked again. Each action counts only once its effect is observed;
 * {@value #MAX_FAILED_ATTEMPTS} failures in a row end the step as FAILED.
 */
public class MillFlourExecutor extends AttemptExecutor {
    static final int MAX_FAILED_ATTEMPTS = 5;
    static final WorldPoint HOPPER = new WorldPoint(3166, 3307, 2);
    static final WorldPoint FLOUR_BIN = new WorldPoint(3166, 3306, 0);
    private static final int NEAR = 3;

    private final int target;
    private final GatherExecutor.Source wheat = GatherExecutor.Source.object("Wheat", "Pick");
    private GatherExecutor pickWheat;
    private int pickWheatFor = -1;
    /** Grain went into the hopper and the controls were not operated yet. */
    private boolean hopperLoaded;

    public MillFlourExecutor(int target) {
        super(MAX_FAILED_ATTEMPTS);
        this.target = target;
    }

    @Override
    public Result execute(Step step) {
        int flour = Rs2Inventory.count(ItemID.POT_FLOUR);
        if (flour >= target) {
            return done("Have " + flour + " pots of flour");
        }
        if (!Rs2Inventory.hasItem(ItemID.POT_EMPTY)) {
            return failed("No empty pot for flour (" + flour + "/" + target + ")");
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
        super.stop();
        if (pickWheat != null) {
            pickWheat.stop();
        }
    }

    private Result pickWheat(int grainWanted) {
        if (pickWheat == null || pickWheatFor != grainWanted) {
            pickWheat = new GatherExecutor(F2pRoute.LUMBRIDGE_WHEAT_FIELD, wheat, ItemID.GRAIN, grainWanted, "grain");
            pickWheatFor = grainWanted;
        }
        // The gather step is done with the grain; the milling goes on.
        return part("Wheat: ", pickWheat, pickWheat.execute(null));
    }

    private Result loadHopper(int grain) {
        Optional<Result> walk = walkTo(HOPPER, NEAR, NEAR - 1, "the hopper",
                () -> Reach.object(HOPPER, ObjectID.HOPPER1));
        if (walk.isPresent()) {
            return walk.get();
        }
        if (!Rs2Inventory.useItemOnObject(ItemID.GRAIN, ObjectID.HOPPER1)
                || !sleepUntil(() -> Rs2Inventory.count(ItemID.GRAIN) < grain, Reach.CLICK_TIMEOUT_MS)) {
            return failedAttempt("Could not put grain in the hopper");
        }
        hopperLoaded = true;
        return working("Grain in the hopper");
    }

    private Result operateControls(int inBin) {
        Optional<Result> walk = walkTo(HOPPER, NEAR, NEAR - 1, "the hopper controls",
                () -> Reach.object(HOPPER, ObjectID.HOPPERLEVERS1));
        if (walk.isPresent()) {
            return walk.get();
        }
        if (!Microbot.getRs2TileObjectCache().query().withId(ObjectID.HOPPERLEVERS1).interact("Operate")
                || !sleepUntil(() -> Microbot.getVarbitValue(VarbitID.MILL_FLOUR) > inBin, Reach.CLICK_TIMEOUT_MS)) {
            return failedAttempt("Operating the hopper controls milled nothing");
        }
        hopperLoaded = false;
        return working("Milled, " + (inBin + 1) + " in the flour bin");
    }

    private Result emptyBin(int flour) {
        // The scene holds the bin by its base id; the flour form is only its impostor.
        Optional<Result> walk = walkTo(FLOUR_BIN, NEAR, NEAR - 1, "the flour bin",
                () -> Reach.object(FLOUR_BIN, ObjectID.MILLBASE, ObjectID.MILLBASE_FLOUR));
        if (walk.isPresent()) {
            return walk.get();
        }
        if (!Microbot.getRs2TileObjectCache().query().withIds(ObjectID.MILLBASE, ObjectID.MILLBASE_FLOUR).interact("Empty")
                || !sleepUntil(() -> Rs2Inventory.count(ItemID.POT_FLOUR) > flour, Reach.CLICK_TIMEOUT_MS)) {
            return failedAttempt("Could not fill a pot at the flour bin");
        }
        return working("Pots of flour " + Rs2Inventory.count(ItemID.POT_FLOUR) + "/" + target);
    }
}
