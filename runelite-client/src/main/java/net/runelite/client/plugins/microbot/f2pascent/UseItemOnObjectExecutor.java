package net.runelite.client.plugins.microbot.f2pascent;

import static net.runelite.client.plugins.microbot.util.Global.sleepUntil;

import net.runelite.api.coords.WorldPoint;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.api.tileobject.models.Rs2TileObjectModel;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import net.runelite.client.plugins.microbot.util.player.Rs2Player;
import net.runelite.client.plugins.microbot.util.tile.Rs2Tile;
import net.runelite.client.plugins.microbot.util.walker.Rs2Walker;
import net.runelite.client.plugins.microbot.util.walker.WalkerState;

/**
 * Uses an inventory item on an object until the inventory holds {@code target} of the product (an
 * empty bucket on a sink gives a bucket of water), one game action per call: walk there, use the
 * item on the object, and wait for the product. FAILED when the input runs out first, or after
 * {@value #MAX_FAILED_ATTEMPTS} uses in a row that made nothing.
 */
public class UseItemOnObjectExecutor implements StepExecutor {
    private final Approach approach = new Approach();
    static final int MAX_FAILED_ATTEMPTS = 4;
    private static final int NEAR = 3;
    /** How close to the object the full walker takes the player when a wall or shut door is in the way. */
    static final int THROUGH_DOOR_DISTANCE = 1;
    private static final int PRODUCT_TIMEOUT_MS = 5000;

    private final WorldPoint spot;
    private final int objectId;
    private final String objectName;
    private final int inputId;
    private final int productId;
    private final int target;
    private final String productName;
    private int failedAttempts;
    private String status = "Not started";

    public UseItemOnObjectExecutor(WorldPoint spot, int objectId, String objectName, int inputId, int productId,
            int target, String productName) {
        this.spot = spot;
        this.objectId = objectId;
        this.objectName = objectName;
        this.inputId = inputId;
        this.productId = productId;
        this.target = target;
        this.productName = productName;
    }

    @Override
    public Result execute(Step step) {
        int made = Rs2Inventory.count(productId);
        if (made >= target) {
            failedAttempts = 0;
            status = "Have " + made + " " + productName;
            return Result.DONE;
        }
        if (!Rs2Inventory.hasItem(inputId)) {
            status = "Nothing left to make " + productName + " from (" + made + "/" + target + ")";
            return Result.FAILED;
        }
        WorldPoint here = Rs2Player.getWorldLocation();
        if (here == null || here.getPlane() != spot.getPlane() || here.distanceTo(spot) > NEAR) {
            WalkerState walk = approach.step(spot, NEAR - 1);
            if (walk == WalkerState.MOVING) {
                return working("Walking to the " + objectName);
            }
            if (walk != WalkerState.ARRIVED) {
                return failedAttempt("Could not get to the " + objectName + " (" + walk + ")");
            }
        }
        if (Rs2Player.isAnimating()) {
            // The game repeats the use for every input carried: wait for the next product.
            if (sleepUntil(() -> Rs2Inventory.count(productId) > made, PRODUCT_TIMEOUT_MS)) {
                return working(productName + " " + Rs2Inventory.count(productId) + "/" + target);
            }
            return failedAttempt("Busy at the " + objectName + " but made no " + productName);
        }
        // Near in tiles is not in the same room: see MakeAtObjectExecutor.
        Rs2TileObjectModel object = Microbot.getRs2TileObjectCache().query().withId(objectId)
                .within(spot, NEAR + 2).nearestOnClientThread();
        if (object == null) {
            return failedAttempt("No " + objectName + " here");
        }
        if (!Rs2Tile.isTileObjectReachable(object.getTileObject()) && !Rs2Walker.walkTo(spot, THROUGH_DOOR_DISTANCE)) {
            return failedAttempt("Could not get past the door to the " + objectName);
        }
        if (!Rs2Inventory.useItemOnObject(inputId, objectId)
                || !sleepUntil(() -> Rs2Inventory.count(productId) > made, PRODUCT_TIMEOUT_MS)) {
            return failedAttempt("Used the item on the " + objectName + " but made no " + productName);
        }
        return working(productName + " " + Rs2Inventory.count(productId) + "/" + target);
    }

    @Override
    public void stop() {
        approach.reset();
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
