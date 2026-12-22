package net.runelite.client.plugins.microbot.f2pascent;

import static net.runelite.client.plugins.microbot.util.Global.sleepUntil;

import java.util.Map;
import java.util.Optional;
import net.runelite.api.Skill;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.api.npc.models.Rs2NpcModel;
import net.runelite.client.plugins.microbot.api.tileitem.models.Rs2TileItemModel;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import net.runelite.client.plugins.microbot.util.player.Rs2Player;
import net.runelite.client.plugins.microbot.util.tile.Rs2Tile;
import net.runelite.client.plugins.microbot.util.walker.Rs2Walker;

/** Killing animals in a pen, shared by the melee trainer and the drop farmer. */
abstract class PenExecutor extends AttemptExecutor {
    static final int PEN_RADIUS = 12;
    /** A cow hits at most 1, but a fight once begun is not broken off: enter it with hitpoints to spare. */
    static final int REST_BELOW_HITPOINTS = 6;
    protected static final int TIMEOUT_MS = 3000;
    /** How near the player the animal just killed lies. */
    private static final int DROP_DISTANCE = 2;
    private static final int ARRIVE_DISTANCE = 4;
    private static final int THROUGH_GATE_DISTANCE = 2;

    /** Longer than the walk to an animal across the pen: facing one this long without a hit is no fight. */
    private static final int MAX_FACING_TICKS = Ticks.in(12_000);

    private final int maxAttacksWithoutHit;
    /** Attacks since the last hit seen; the game may take the click and still not fight. */
    private int attacksWithoutHit;
    private int facingTicks;
    /** Whether an animal was faced since the last kill, so one dying animal is one kill. */
    private boolean fought;

    protected PenExecutor(int maxFailedAttempts) {
        super(maxFailedAttempts);
        this.maxAttacksWithoutHit = maxFailedAttempts;
    }

    /**
     * One tick of watching the fight; empty once there is none. Not Rs2Player.isInCombat(): that
     * stays true for ten seconds after the last hit, ten idle seconds per kill. The drop appears
     * only when the dead animal is gone, so one dying beside the player is waited for, unless the
     * executor loots later ({@link #waitsForDrop()}).
     */
    protected final Optional<Result> fight(WorldPoint pen, String animal, String purpose) {
        if (!near(pen, PEN_RADIUS)) {
            // Facing someone elsewhere (a quest NPC just talked to) is no fight.
            return Optional.empty();
        }
        boolean facing = Rs2Player.isInteracting();
        boolean hits = Rs2Player.isInCombat();
        if (hits) {
            attacksWithoutHit = 0;
        }
        if (!facing || hits) {
            facingTicks = 0;
        }
        fought |= facing;
        if (facing && ++facingTicks < MAX_FACING_TICKS) {
            // Facing it is not hitting it: only a hit is progress that clears the failures.
            String status = "Fighting a " + animal.toLowerCase() + " for " + purpose;
            return Optional.of(hits ? working(status) : waiting(status));
        }
        facingTicks = 0;
        boolean dying = Microbot.getRs2NpcCache().query().withName(animal)
                .where(npc -> npc.isDead())
                .nearestOnClientThread(DROP_DISTANCE) != null;
        if (dying && fought) {
            fought = false;
            killed();
        }
        return dying && waitsForDrop() ? Optional.of(waiting("Waiting for the " + animal.toLowerCase() + "'s drop")) : Optional.empty();
    }

    /** An animal the player fought died. */
    protected void killed() {
    }

    protected boolean waitsForDrop() {
        return true;
    }

    /** One action towards fighting in the pen (walk, gate, rest); empty once ready to. */
    protected final Optional<Result> enter(WorldPoint pen, String animal) {
        String where = "the " + animal.toLowerCase() + " pen";
        Optional<Result> walk = walkTo(pen, PEN_RADIUS, ARRIVE_DISTANCE, where);
        if (walk.isPresent()) {
            return walk;
        }
        if (!Rs2Tile.isTileReachable(pen) && !Rs2Walker.walkTo(pen, THROUGH_GATE_DISTANCE)) {
            return Optional.of(failedAttempt("Could not get past the gate of " + where));
        }
        if (Rs2Player.getBoostedSkillLevel(Skill.HITPOINTS) < REST_BELOW_HITPOINTS) {
            return Optional.of(waiting("Resting until hitpoints come back"));
        }
        return Optional.empty();
    }

    /** Takes the nearest of the drops (item id to name) around the player; empty when there is none. */
    protected final Optional<Result> loot(int radius, Map<Integer, String> drops) {
        Rs2TileItemModel drop = Microbot.getRs2TileItemCache().query()
                .withIds(drops.keySet().stream().mapToInt(Integer::intValue).toArray())
                .within(radius)
                .nearestReachableOnClientThread();
        if (drop == null) {
            return Optional.empty();
        }
        int itemId = drop.getId();
        String name = drops.get(itemId);
        // The quantity, not the slots: a stack that grows (feathers) stays one slot.
        int before = Rs2Inventory.itemQuantity(itemId);
        if (!drop.click("Take")) {
            return Optional.of(failedAttempt("Could not pick up the " + name));
        }
        return Optional.of(sleepUntil(() -> Rs2Inventory.itemQuantity(itemId) > before, TIMEOUT_MS)
                ? working("Picked up " + name)
                : failedAttempt("Could not pick up the " + name));
    }

    protected final Result attack(WorldPoint pen, String animal, String purpose) {
        // Picked in one client-thread visit: off it, the name of every NPC around and the place of
        // every animal each wait for a frame, which adds up to seconds between two kills.
        Rs2NpcModel target = Microbot.getRs2NpcCache().query().withName(animal)
                .where(npc -> !npc.isInteracting() && !npc.isDead())
                .within(pen, PEN_RADIUS)
                .nearestReachableOnClientThread();
        if (target == null || !target.click("Attack")
                || !sleepUntil(Rs2Player::isInteracting, TIMEOUT_MS)) {
            return failedAttempt("Could not attack a " + animal.toLowerCase());
        }
        if (++attacksWithoutHit > maxAttacksWithoutHit) {
            return failed("Attacked a " + animal.toLowerCase() + " " + maxAttacksWithoutHit + " times without a hit");
        }
        // The hitpoints each fight starts with show in the log what the last one cost.
        return waiting("Attacking a " + animal.toLowerCase() + " for " + purpose + " with "
                + Rs2Player.getBoostedSkillLevel(Skill.HITPOINTS) + " hitpoints");
    }
}
