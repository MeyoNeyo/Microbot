package net.runelite.client.plugins.microbot.f2pascent;

import static net.runelite.client.plugins.microbot.util.Global.sleepUntil;

import java.util.Optional;
import net.runelite.api.Skill;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import net.runelite.client.plugins.microbot.util.player.Rs2Player;
import net.runelite.client.plugins.microbot.util.tile.Rs2Tile;
import net.runelite.client.plugins.microbot.util.walker.Rs2Walker;

/** Killing animals in a pen, shared by the melee trainer and the drop farmer. */
abstract class PenExecutor extends AttemptExecutor {
    static final int PEN_RADIUS = 12;
    static final int REST_BELOW_HITPOINTS = 4;
    protected static final int TIMEOUT_MS = 3000;
    /** How near the player the animal just killed lies. */
    private static final int DROP_DISTANCE = 2;
    private static final int ARRIVE_DISTANCE = 4;
    private static final int THROUGH_GATE_DISTANCE = 2;

    protected PenExecutor(int maxFailedAttempts) {
        super(maxFailedAttempts);
    }

    /**
     * One tick of watching the fight; empty once there is none. Not Rs2Player.isInCombat(): that
     * stays true for ten seconds after the last hit, ten idle seconds per kill. The drop appears
     * only when the dead animal is gone, so one dying beside the player is waited for.
     */
    protected final Optional<Result> fight(WorldPoint pen, String animal, String purpose) {
        if (!near(pen, PEN_RADIUS)) {
            // Facing someone elsewhere (a quest NPC just talked to) is no fight.
            return Optional.empty();
        }
        if (Rs2Player.isInteracting()) {
            return Optional.of(working("Fighting a " + animal.toLowerCase() + " for " + purpose));
        }
        boolean dying = Microbot.getRs2NpcCache().query().withName(animal)
                .where(npc -> npc.isDead())
                .nearestOnClientThread(DROP_DISTANCE) != null;
        return dying ? Optional.of(waiting("Waiting for the " + animal.toLowerCase() + "'s drop")) : Optional.empty();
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

    /** Takes a drop beside the player; empty when there is none. */
    protected final Optional<Result> loot(int itemId, int radius, String name) {
        int before = Rs2Inventory.count(itemId);
        if (!Microbot.getRs2TileItemCache().query().withId(itemId).within(radius).interact("Take")) {
            return Optional.empty();
        }
        return Optional.of(sleepUntil(() -> Rs2Inventory.count(itemId) > before, TIMEOUT_MS)
                ? working("Picked up " + name)
                : failedAttempt("Could not pick up the " + name));
    }

    protected final Result attack(WorldPoint pen, String animal, String purpose) {
        if (!Microbot.getRs2NpcCache().query().withName(animal)
                .where(npc -> !npc.isInteracting() && !npc.isDead())
                .within(pen, PEN_RADIUS)
                .interact("Attack")
                || !sleepUntil(Rs2Player::isInteracting, TIMEOUT_MS)) {
            return failedAttempt("Could not attack a " + animal.toLowerCase());
        }
        return working("Attacking a " + animal.toLowerCase() + " for " + purpose);
    }
}
