package net.runelite.client.plugins.microbot.f2pascent;

import static net.runelite.client.plugins.microbot.util.Global.sleepUntil;

import net.runelite.api.Skill;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import net.runelite.client.plugins.microbot.util.player.Rs2Player;
import net.runelite.client.plugins.microbot.util.tile.Rs2Tile;
import net.runelite.client.plugins.microbot.util.walker.Rs2Walker;
import net.runelite.client.plugins.microbot.util.walker.WalkerState;

/**
 * Kills animals in a pen for one drop until the inventory holds the wanted number (Demon Slayer's
 * 25 bones, raw beef to cook), one game action per call: walk to the pen, pick up the drop beside
 * the player, else attack the nearest free animal. A pick-up counts only once the inventory count
 * rises. Below {@value TrainMeleeExecutor#REST_BELOW_HITPOINTS} hitpoints the player rests. FAILED
 * when the inventory is full first, or after {@value #MAX_FAILED_ATTEMPTS} actions in a row that
 * did not land.
 */
public class FarmDropExecutor implements StepExecutor {
    static final int MAX_FAILED_ATTEMPTS = 8;
    private static final int ARRIVE_DISTANCE = 4;
    private static final int THROUGH_GATE_DISTANCE = 2;
    private static final int LOOT_RADIUS = 4;
    private static final int TIMEOUT_MS = 3000;

    private final Approach approach = new Approach();
    private final WorldPoint pen;
    private final String animal;
    private final int dropId;
    private final int quantity;
    private final String dropName;
    private int failedAttempts;
    private String status = "Not started";

    public FarmDropExecutor(WorldPoint pen, String animal, int dropId, int quantity, String dropName) {
        this.pen = pen;
        this.animal = animal;
        this.dropId = dropId;
        this.quantity = quantity;
        this.dropName = dropName;
    }

    @Override
    public Result execute(Step step) {
        return execute(quantity);
    }

    /** One action towards {@code wanted} of the drop in the inventory. */
    Result execute(int wanted) {
        int carried = Rs2Inventory.count(dropId);
        if (carried >= wanted) {
            failedAttempts = 0;
            status = "Have " + carried + " " + dropName;
            return Result.DONE;
        }
        if (Rs2Player.isInCombat() || Rs2Player.isAnimating()) {
            return working("Fighting a " + animal.toLowerCase() + " for " + dropName + " (" + carried + "/" + wanted + ")");
        }
        if (Rs2Inventory.isFull()) {
            status = "Inventory full before " + wanted + " " + dropName;
            return Result.FAILED;
        }
        WorldPoint here = Rs2Player.getWorldLocation();
        if (here == null || here.getPlane() != pen.getPlane() || here.distanceTo(pen) > TrainMeleeExecutor.PEN_RADIUS) {
            WalkerState walk = approach.step(pen, ARRIVE_DISTANCE);
            if (walk == WalkerState.MOVING) {
                status = "Walking to the " + animal.toLowerCase() + "s";
                return Result.WORKING;
            }
            if (walk != WalkerState.ARRIVED) {
                return failedAttempt("Could not get to the " + animal.toLowerCase() + "s (" + walk + ")");
            }
        }
        if (!Rs2Tile.isTileReachable(pen) && !Rs2Walker.walkTo(pen, THROUGH_GATE_DISTANCE)) {
            return failedAttempt("Could not get past the gate to the " + animal.toLowerCase() + "s");
        }
        if (Rs2Player.getBoostedSkillLevel(Skill.HITPOINTS) < TrainMeleeExecutor.REST_BELOW_HITPOINTS) {
            status = "Resting until hitpoints come back";
            return Result.WORKING;
        }
        if (Microbot.getRs2TileItemCache().query().withId(dropId).within(LOOT_RADIUS).interact("Take")) {
            if (!sleepUntil(() -> Rs2Inventory.count(dropId) > carried, TIMEOUT_MS)) {
                return failedAttempt("Could not pick up the " + dropName);
            }
            return working(dropName + " " + Rs2Inventory.count(dropId) + "/" + wanted);
        }
        if (!Microbot.getRs2NpcCache().query().withName(animal)
                .where(npc -> !npc.isInteracting())
                .within(pen, TrainMeleeExecutor.PEN_RADIUS)
                .interact("Attack")
                || !sleepUntil(Rs2Player::isInCombat, TIMEOUT_MS)) {
            return failedAttempt("Could not attack a " + animal.toLowerCase());
        }
        return working("Attacking a " + animal.toLowerCase() + " for " + dropName);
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
