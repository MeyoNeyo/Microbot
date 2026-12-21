package net.runelite.client.plugins.microbot.f2pascent;

import static net.runelite.client.plugins.microbot.util.Global.sleepUntil;

import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import net.runelite.client.plugins.microbot.util.widget.Rs2Widget;

/**
 * Uses one inventory item on another until the inventory holds {@code target} of the product (a
 * bucket of water on clay gives soft clay), one game action per call, wherever the player stands.
 * A make interface that opens is answered with {@code productName}. FAILED when an input runs out
 * first, or after {@value #MAX_FAILED_ATTEMPTS} combines in a row that made nothing.
 */
public class CombineExecutor implements StepExecutor {
    static final int MAX_FAILED_ATTEMPTS = 3;
    private static final int PRODUCT_TIMEOUT_MS = 3000;

    private final int usedId;
    private final int onId;
    private final int productId;
    private final int target;
    private final String productName;
    private int failedAttempts;
    private String status = "Not started";

    public CombineExecutor(int usedId, int onId, int productId, int target, String productName) {
        this.usedId = usedId;
        this.onId = onId;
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
        if (!Rs2Inventory.hasItem(usedId) || !Rs2Inventory.hasItem(onId)) {
            status = "Nothing left to make " + productName + " from (" + made + "/" + target + ")";
            return Result.FAILED;
        }
        if (Rs2Widget.isProductionWidgetOpen()) {
            if (target - made == 1) {
                // The menu remembers "All": soft clay made from every bucket left Doric's clay short
                // (run 2026-12-22). Where there is no quantity row, this finds nothing and does nothing.
                Rs2Widget.enableQuantityOption("1");
            }
            if (Rs2Widget.handleProcessingInterface(productName)
                    && sleepUntil(() -> Rs2Inventory.count(productId) > made, PRODUCT_TIMEOUT_MS)) {
                return made();
            }
        } else if (Rs2Inventory.combine(usedId, onId)
                && sleepUntil(() -> Rs2Inventory.count(productId) > made || Rs2Widget.isProductionWidgetOpen(),
                        PRODUCT_TIMEOUT_MS)) {
            if (Rs2Inventory.count(productId) > made) {
                return made();
            }
            // A make interface opened: answered on the next call, which counts as this attempt.
            status = "Choosing " + productName;
            return Result.WORKING;
        }
        failedAttempts++;
        status = "Combined but made no " + productName + " (" + failedAttempts + "/" + MAX_FAILED_ATTEMPTS + ")";
        return failedAttempts < MAX_FAILED_ATTEMPTS ? Result.WORKING : Result.FAILED;
    }

    private Result made() {
        failedAttempts = 0;
        status = productName + " " + Rs2Inventory.count(productId) + "/" + target;
        return Result.WORKING;
    }

    @Override
    public String status() {
        return status;
    }
}
