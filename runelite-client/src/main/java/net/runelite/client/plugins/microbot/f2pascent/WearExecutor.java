package net.runelite.client.plugins.microbot.f2pascent;

import static net.runelite.client.plugins.microbot.util.Global.sleepUntil;

import java.util.List;
import java.util.Optional;
import net.runelite.client.plugins.microbot.util.equipment.Rs2Equipment;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;

/**
 * Puts on the given items from the inventory, one per call, each counted only once it is seen
 * worn. FAILED when an item is neither worn nor carried (the kit did not bring it), or after
 * {@value #MAX_FAILED_ATTEMPTS} wears in a row that did not land.
 */
public class WearExecutor implements StepExecutor {
    static final int MAX_FAILED_ATTEMPTS = 3;
    private static final int TIMEOUT_MS = 3000;

    private final List<Integer> itemIds;
    private final String what;
    private int failedAttempts;
    private String status = "Not started";

    public WearExecutor(List<Integer> itemIds, String what) {
        this.itemIds = List.copyOf(itemIds);
        this.what = what;
    }

    @Override
    public Result execute(Step step) {
        Optional<Integer> next = itemIds.stream().filter(id -> !Rs2Equipment.isWearing(id)).findFirst();
        if (next.isEmpty()) {
            failedAttempts = 0;
            status = "Wearing " + what;
            return Result.DONE;
        }
        int id = next.get();
        if (!Rs2Inventory.hasItem(id)) {
            status = "Item " + id + " is neither worn nor carried";
            return Result.FAILED;
        }
        if (!Rs2Inventory.interact(id, "Wear") || !sleepUntil(() -> Rs2Equipment.isWearing(id), TIMEOUT_MS)) {
            failedAttempts++;
            status = "Could not put on item " + id + " (" + failedAttempts + "/" + MAX_FAILED_ATTEMPTS + ")";
            return failedAttempts < MAX_FAILED_ATTEMPTS ? Result.WORKING : Result.FAILED;
        }
        failedAttempts = 0;
        status = "Put on item " + id;
        return Result.WORKING;
    }

    @Override
    public String status() {
        return status;
    }
}
