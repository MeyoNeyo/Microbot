package net.runelite.client.plugins.microbot.f2pascent;

import net.runelite.api.coords.WorldPoint;
import net.runelite.client.plugins.microbot.util.bank.Rs2Bank;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;

/**
 * {@link FarmDropExecutor} for more than one inventory holds: each full one goes to the nearest bank, until
 * bank and inventory together hold the wanted number. The last load stays carried.
 */
public class FarmLoadsExecutor extends FarmDropExecutor {
    private final int dropId;
    private final int total;
    private final String dropName;

    public FarmLoadsExecutor(WorldPoint pen, String animal, int dropId, int total, String dropName,
            int lootRadius) {
        super(pen, animal, dropId, total, dropName, lootRadius);
        this.dropId = dropId;
        this.total = total;
        this.dropName = dropName;
    }

    @Override
    public Result execute(Step step) {
        int carried = Rs2Inventory.count(dropId);
        int wanted = total - Rs2Bank.count(dropId);
        if (carried < wanted && carried > 0 && Rs2Inventory.isFull()) {
            return bankAll(dropId, dropName);
        }
        if (Rs2Bank.isOpen()) {
            Rs2Bank.closeBank();
        }
        return execute(wanted);
    }

    /** The first load is banked and Death gives the rest back for free (the user's choice). */
    @Override
    protected int restBelow() {
        return 0;
    }

    @Override
    protected int respawnPatienceSeconds() {
        return TrainMeleeExecutor.GIANT_FROGS.getRespawnPatienceSeconds();
    }
}
