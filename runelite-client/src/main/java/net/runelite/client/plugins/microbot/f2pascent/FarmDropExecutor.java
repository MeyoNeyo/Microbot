package net.runelite.client.plugins.microbot.f2pascent;

import java.util.Map;
import java.util.Optional;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;

/**
 * Kills animals in a pen for one drop until the inventory holds the wanted number (Demon Slayer's
 * 25 bones, raw beef to cook), one game action per call: walk to the pen, pick up the drop beside
 * the player, else attack the nearest free animal. All drops within the loot radius
 * go before the next fight. A pick-up counts only once the inventory count
 * rises. Below {@value PenExecutor#REST_BELOW_HITPOINTS} hitpoints the player rests. FAILED
 * when the inventory is full first, or after {@value #MAX_FAILED_ATTEMPTS} actions in a row that
 * did not land.
 */
public class FarmDropExecutor extends PenExecutor {
    static final int MAX_FAILED_ATTEMPTS = 8;
    private static final int LOOT_RADIUS = 4;

    private final WorldPoint pen;
    private final String animal;
    private final int dropId;
    private final int quantity;
    private final String dropName;
    private final int lootRadius;

    public FarmDropExecutor(WorldPoint pen, String animal, int dropId, int quantity, String dropName) {
        this(pen, animal, dropId, quantity, dropName, LOOT_RADIUS);
    }

    public FarmDropExecutor(WorldPoint pen, String animal, int dropId, int quantity, String dropName, int lootRadius) {
        super(MAX_FAILED_ATTEMPTS);
        this.pen = pen;
        this.animal = animal;
        this.dropId = dropId;
        this.quantity = quantity;
        this.dropName = dropName;
        this.lootRadius = lootRadius;
    }

    @Override
    public Result execute(Step step) {
        return execute(quantity);
    }

    /** One action towards {@code wanted} of the drop in the inventory. */
    Result execute(int wanted) {
        int carried = Rs2Inventory.count(dropId);
        if (carried >= wanted) {
            return done("Have " + carried + " " + dropName);
        }
        Optional<Result> fight = facing(pen, animal, dropName + " (" + carried + "/" + wanted + ")");
        if (fight.isPresent()) {
            return fight.get();
        }
        if (Rs2Inventory.isFull()) {
            return failed("Inventory full before " + wanted + " " + dropName);
        }
        Optional<Result> entering = enter(pen, animal);
        if (entering.isPresent()) {
            return entering.get();
        }
        // Everything that lies there goes before the next fight, also what others left.
        Optional<Result> picked = loot(lootRadius, Map.of(dropId, dropName));
        if (picked.isPresent()) {
            return picked.get();
        }
        return near(pen, PEN_RADIUS) && isDying(animal) ? waiting("Waiting for the " + animal.toLowerCase() + "'s drop")
                : attack(pen, animal, dropName);
    }
}
