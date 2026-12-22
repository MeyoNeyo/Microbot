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
public class WearExecutor extends AttemptExecutor {
    static final int MAX_FAILED_ATTEMPTS = 3;
    private static final int TIMEOUT_MS = 3000;

    private final List<Integer> itemIds;
    private final String what;

    public WearExecutor(List<Integer> itemIds, String what) {
        super(MAX_FAILED_ATTEMPTS);
        this.itemIds = List.copyOf(itemIds);
        this.what = what;
    }

    @Override
    public Result execute(Step step) {
        Optional<Integer> next = itemIds.stream().filter(id -> !Rs2Equipment.isWearing(id)).findFirst();
        if (next.isEmpty()) {
            return done("Wearing " + what);
        }
        int id = next.get();
        if (!Rs2Inventory.hasItem(id)) {
            return failed("Item " + id + " is neither worn nor carried");
        }
        if (!Rs2Inventory.interact(id, "Wear") || !sleepUntil(() -> Rs2Equipment.isWearing(id), TIMEOUT_MS)) {
            return failedAttempt("Could not put on item " + id);
        }
        return working("Put on item " + id);
    }
}
