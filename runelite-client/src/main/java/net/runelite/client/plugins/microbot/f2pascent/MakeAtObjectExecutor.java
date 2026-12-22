package net.runelite.client.plugins.microbot.f2pascent;

import static net.runelite.client.plugins.microbot.util.Global.sleepUntil;

import java.util.Optional;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import net.runelite.client.plugins.microbot.api.tileobject.models.Rs2TileObjectModel;
import net.runelite.client.plugins.microbot.util.player.Rs2Player;
import net.runelite.client.plugins.microbot.util.walker.Rs2Walker;
import net.runelite.client.plugins.microbot.util.widget.Rs2Widget;

/**
 * Turns an input item into a product at an object with a make interface (wool into balls at a
 * spinning wheel), one game action per call: walk there, use the object, pick the product in the
 * make interface, then wait while the character works. Done once the inventory holds
 * {@code target} of the product; FAILED when the input runs out first, or after
 * {@value #MAX_FAILED_ATTEMPTS} actions in a row that made nothing.
 */
public class MakeAtObjectExecutor extends AttemptExecutor {
    static final int MAX_FAILED_ATTEMPTS = 4;
    private static final int NEAR = 3;
    /** How close to the object the full walker takes the player when a wall or shut door is in the way. */
    static final int THROUGH_DOOR_DISTANCE = 1;
    /** Spinning one ball takes about two ticks; this waits for at least one. */
    private static final int PRODUCT_TIMEOUT_MS = 5000;

    private final WorldPoint spot;
    private final String objectName;
    private final String action;
    private final int inputId;
    private final int productId;
    private final int target;
    /** The make interface's option, for example "Ball of wool". */
    private final String productName;

    public MakeAtObjectExecutor(WorldPoint spot, String objectName, String action, int inputId, int productId,
            int target, String productName) {
        super(MAX_FAILED_ATTEMPTS);
        this.spot = spot;
        this.objectName = objectName;
        this.action = action;
        this.inputId = inputId;
        this.productId = productId;
        this.target = target;
        this.productName = productName;
    }

    @Override
    public Result execute(Step step) {
        int made = Rs2Inventory.count(productId);
        if (made >= target) {
            return done("Have " + made + " " + productName);
        }
        if (!Rs2Inventory.hasItem(inputId)) {
            return failed("Nothing left to make " + productName + " from (" + made + "/" + target + ")");
        }
        Optional<Result> walk = walkTo(spot, NEAR, NEAR - 1, "the " + objectName, () -> Reach.object(spot, objectName));
        if (walk.isPresent()) {
            return walk.get();
        }
        if (Rs2Player.isAnimating()) {
            // Still working through a make-all: wait for the next product, do not click again.
            if (sleepUntil(() -> Rs2Inventory.count(productId) > made, PRODUCT_TIMEOUT_MS)) {
                return working(productName + " " + Rs2Inventory.count(productId) + "/" + target);
            }
            return failedAttempt("Busy at the " + objectName + " but made no " + productName);
        }
        if (!Rs2Widget.isProductionWidgetOpen()) {
            // Near in tiles is not in the same room: from behind a wall a click is "can't reach",
            // so the full walker, which opens doors, takes the player beside the object first.
            Rs2TileObjectModel object = Microbot.getRs2TileObjectCache().query().withName(objectName)
                    .within(spot, NEAR + 2).nearestOnClientThread();
            if (object != null && !Reach.reachable(object)
                    && !Rs2Walker.walkTo(spot, THROUGH_DOOR_DISTANCE)) {
                return failedAttempt("Could not get past the door to the " + objectName);
            }
            if (!Microbot.getRs2TileObjectCache().query().withName(objectName).within(spot, NEAR + 2).interact(action)
                    || !sleepUntil(() -> Rs2Widget.isProductionWidgetOpen() || Rs2Inventory.count(productId) > made,
                            Reach.CLICK_TIMEOUT_MS)) {
                return failedAttempt("The " + objectName + " showed no make options");
            }
            if (Rs2Inventory.count(productId) > made) {
                // With one thing to make the game asks nothing: the furnace just makes the bar.
                return working(productName + " " + Rs2Inventory.count(productId) + "/" + target);
            }
            return working("Using the " + objectName);
        }
        if (!Rs2Widget.handleProcessingInterface(productName)
                || !sleepUntil(() -> Rs2Inventory.count(productId) > made, PRODUCT_TIMEOUT_MS)) {
            return failedAttempt("Picked " + productName + " but made none");
        }
        return working(productName + " " + Rs2Inventory.count(productId) + "/" + target);
    }
}
