package net.runelite.client.plugins.microbot.f2pascent;

import java.util.Map;
import java.util.Optional;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;

/**
 * Kills animals in a pen for one drop until the inventory holds the wanted number (Demon Slayer's
 * 25 bones, raw beef to cook), one game action per call: walk to the pen, pick up the drop beside
 * the player, else attack the nearest free animal. With more kills per round the drops are picked up
 * together after the last of them, or as soon as they are enough. A pick-up counts only once the inventory count
 * rises. Below {@value PenExecutor#REST_BELOW_HITPOINTS} hitpoints the player rests. FAILED
 * when the inventory is full first, or after {@value #MAX_FAILED_ATTEMPTS} actions in a row that
 * did not land.
 */
public class FarmDropExecutor extends PenExecutor {
    static final int MAX_FAILED_ATTEMPTS = 8;
    private static final int LOOT_RADIUS = 4;
    /** Animals that stand far apart: the first drop of a round may lie across the pen. */
    private static final int ROUND_LOOT_RADIUS = PEN_RADIUS;

    private final WorldPoint pen;
    private final String animal;
    private final int dropId;
    private final int quantity;
    private final String dropName;
    private final int killsPerRound;
    /** Seen dying since the last drops were picked up; an attack alone may come to nothing. */
    private int kills;
    /** The animal dying now was counted. */
    private boolean counted;
    /** What lay there at the start was picked up. */
    private boolean begun;

    public FarmDropExecutor(WorldPoint pen, String animal, int dropId, int quantity, String dropName) {
        this(pen, animal, dropId, quantity, dropName, 1);
    }

    public FarmDropExecutor(WorldPoint pen, String animal, int dropId, int quantity, String dropName, int killsPerRound) {
        super(MAX_FAILED_ATTEMPTS);
        this.pen = pen;
        this.animal = animal;
        this.dropId = dropId;
        this.quantity = quantity;
        this.dropName = dropName;
        this.killsPerRound = killsPerRound;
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
            counted = false;
            return fight.get();
        }
        boolean dying = near(pen, PEN_RADIUS) && isDying(animal);
        if (dying && !counted) {
            counted = true;
            kills++;
        }
        boolean lootDue = killsPerRound == 1 || !begun || kills >= killsPerRound || carried + kills >= wanted;
        if (dying && lootDue) {
            return waiting("Waiting for the " + animal.toLowerCase() + "'s drop");
        }
        if (Rs2Inventory.isFull()) {
            return failed("Inventory full before " + wanted + " " + dropName);
        }
        Optional<Result> entering = enter(pen, animal);
        if (entering.isPresent()) {
            return entering.get();
        }
        if (lootDue) {
            Optional<Result> picked = loot(killsPerRound > 1 ? ROUND_LOOT_RADIUS : LOOT_RADIUS, Map.of(dropId, dropName));
            if (picked.isPresent()) {
                return picked.get();
            }
            kills = 0;
            begun = true;
        }
        Result attack = attack(pen, animal, dropName);
        if (kills > 0 && isNoneFree()) {
            kills = killsPerRound; // time to pick up what lies there
        }
        return attack;
    }

    @Override
    public void stop() {
        super.stop();
        kills = 0;
        begun = false;
    }
}
