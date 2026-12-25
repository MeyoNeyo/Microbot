package net.runelite.client.plugins.microbot.f2pascent;

import static net.runelite.client.plugins.microbot.util.Global.sleepUntil;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Skill;
import net.runelite.api.TileItem;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.api.npc.models.Rs2NpcModel;
import net.runelite.client.plugins.microbot.api.tileitem.models.Rs2TileItemModel;
import net.runelite.client.plugins.microbot.util.bank.Rs2Bank;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import net.runelite.client.plugins.microbot.util.player.Rs2Player;
import net.runelite.client.plugins.microbot.util.tile.Rs2Tile;
import net.runelite.client.plugins.microbot.util.walker.Rs2Walker;

/** Killing animals in a pen, shared by the melee trainer and the drop farmer. */
@Slf4j
abstract class PenExecutor extends AttemptExecutor {
    static final int PEN_RADIUS = 12;
    /** A cow hits at most 1, but a fight once begun is not broken off: enter it with hitpoints to spare. */
    static final int REST_BELOW_HITPOINTS = 6;
    protected static final int TIMEOUT_MS = 3000;
    private static final int IN_INVENTORY_MS = 800;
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
    private static final long NOT_WAITING = Long.MIN_VALUE;
    /** Since when there has been no animal to attack. */
    private long noneSince = NOT_WAITING;
    /** Behind the chatbox or a side panel; tried again after the next attack, from another spot. */
    private final Set<TileItem> covered = new HashSet<>();

    protected PenExecutor(int maxFailedAttempts) {
        this(maxFailedAttempts, System::nanoTime);
    }

    protected PenExecutor(int maxFailedAttempts, LongSupplier nanos) {
        super(maxFailedAttempts, nanos);
        this.maxAttacksWithoutHit = maxFailedAttempts;
    }

    /** A hit fell: the attacks do lead to a fight. */
    protected final void hit() {
        attacksWithoutHit = 0;
    }

    /** Counts an attack; the step's failure once too many in a row had no hit. */
    protected final Optional<Result> countAttack(String animal) {
        return ++attacksWithoutHit <= maxAttacksWithoutHit ? Optional.empty()
                : Optional.of(failed("Attacked a " + animal.toLowerCase() + " " + maxAttacksWithoutHit
                        + " times without a hit"));
    }

    /**
     * One tick of watching the fight; empty once there is none. Not Rs2Player.isInCombat(): that
     * stays true for ten seconds after the last hit, ten idle seconds per kill. The drop appears
     * only when the dead animal is gone, so one dying beside the player is waited for.
     */
    protected final Optional<Result> fight(WorldPoint pen, String animal, String purpose) {
        Optional<Result> facing = facing(pen, animal, purpose);
        return facing.isPresent() || !near(pen, PEN_RADIUS) || !isDying(animal) ? facing
                : Optional.of(waiting("Waiting for the " + animal.toLowerCase() + "'s drop"));
    }

    /** {@link #fight} without the wait for the dying animal's drop. */
    protected final Optional<Result> facing(WorldPoint pen, String animal, String purpose) {
        if (!near(pen, PEN_RADIUS)) {
            // Facing someone elsewhere (a quest NPC just talked to) is no fight.
            return Optional.empty();
        }
        boolean facing = Rs2Player.isInteracting();
        boolean hits = Rs2Player.isInCombat();
        if (hits) {
            hit();
        }
        if (!facing || hits) {
            facingTicks = 0;
        }
        if (facing && ++facingTicks < MAX_FACING_TICKS) {
            // Facing it is not hitting it: only a hit is progress that clears the failures.
            String status = "Fighting a " + animal.toLowerCase() + " for " + purpose;
            return Optional.of(hits ? working(status) : waiting(status));
        }
        facingTicks = 0;
        return Optional.empty();
    }

    /** One of these animals falls beside the player. */
    protected static boolean isDying(String animal) {
        return Microbot.getRs2NpcCache().query().withName(animal)
                .where(npc -> npc.isDead())
                .nearestOnClientThread(DROP_DISTANCE) != null;
    }

    /** 0 fights on until death: only where nothing of worth is lost and Death's office is near. */
    protected int restBelow() {
        return REST_BELOW_HITPOINTS;
    }

    /** One action towards fighting in the pen (walk, gate, rest); empty once ready to. */
    protected final Optional<Result> enter(WorldPoint pen, String animal) {
        Optional<Result> walk = walkToPen(pen, animal);
        if (walk.isPresent()) {
            return walk;
        }
        if (!Rs2Tile.isTileReachable(pen) && !throughGate(pen)) {
            return Optional.of(failedAttempt(noWayIn(animal)));
        }
        if (Rs2Player.getBoostedSkillLevel(Skill.HITPOINTS) < restBelow()) {
            return Optional.of(waiting("Resting until hitpoints come back"));
        }
        return Optional.empty();
    }

    protected final Optional<Result> walkToPen(WorldPoint pen, String animal) {
        return walkTo(pen, PEN_RADIUS, ARRIVE_DISTANCE, "the " + animal.toLowerCase() + " pen");
    }

    protected static boolean throughGate(WorldPoint pen) {
        return Rs2Walker.walkTo(pen, THROUGH_GATE_DISTANCE);
    }

    protected static String noWayIn(String animal) {
        return "Could not get past the gate of the " + animal.toLowerCase() + " pen";
    }

    /** How long to wait for one when all are dead or taken; 0 where there are always more. */
    protected int respawnPatienceSeconds() {
        return 0;
    }

    protected final boolean isNoneFree() {
        return noneSince != NOT_WAITING;
    }

    /** No animal to attack: waits for one in the middle of them, a failed attempt once that takes too long. */
    protected final Result noneFree(WorldPoint pen, String animal) {
        String name = animal.toLowerCase();
        if (noneSince == NOT_WAITING) {
            noneSince = now();
            List<Rs2NpcModel> all = Microbot.getRs2NpcCache().query().withName(animal).toListOnClientThread();
            log.info(F2paLog.format("nonefree", "animal", name, "seen", all.size(),
                    "dead", all.stream().filter(Rs2NpcModel::isDead).count(),
                    "taken", all.stream().filter(Rs2NpcModel::isInteracting).count(),
                    "at", Rs2Player.getWorldLocation()));
        }
        if (now() - noneSince >= TimeUnit.SECONDS.toNanos(respawnPatienceSeconds())) {
            return failedAttempt("Could not attack a " + name);
        }
        return walkTo(pen, ARRIVE_DISTANCE, ARRIVE_DISTANCE, "the middle of the " + name + " pen")
                .orElseGet(() -> waiting("Waiting for a free " + name));
    }

    /**
     * The animal that fights the player, for with it no other can be fought; else the nearest in the pen that can be
     * reached and nobody fights; null when there is none.
     */
    protected final Rs2NpcModel freeAnimal(WorldPoint pen, String animal) {
        Rs2NpcModel found = nearestToFight(pen, animal);
        if (found != null) {
            noneSince = NOT_WAITING;
        }
        return found;
    }

    private static Rs2NpcModel nearestToFight(WorldPoint pen, String animal) {
        Rs2NpcModel attacker = Microbot.getRs2NpcCache().query().withName(animal)
                .where(npc -> !npc.isDead() && npc.isInteractingWithPlayer())
                .within(pen, PEN_RADIUS)
                .nearestReachableOnClientThread();
        if (attacker != null) {
            return attacker;
        }
        // Picked in one client-thread visit: off it, the name of every NPC around and the place of
        // every animal each wait for a frame, which adds up to seconds between two kills.
        return Microbot.getRs2NpcCache().query().withName(animal)
                .where(npc -> !npc.isInteracting() && !npc.isDead())
                .within(pen, PEN_RADIUS)
                .nearestReachableOnClientThread();
    }

    /** Takes the nearest of the drops (item id to name) around the player; empty when there is none. */
    protected final Optional<Result> loot(int radius, Map<Integer, String> drops) {
        Rs2TileItemModel drop = Microbot.getRs2TileItemCache().query()
                .withIds(drops.keySet().stream().mapToInt(Integer::intValue).toArray())
                .within(radius)
                .where(item -> !covered.contains(item.getTileItem()))
                .nearestReachableOnClientThread();
        if (drop == null) {
            return Optional.empty();
        }
        int itemId = drop.getId();
        String name = drops.get(itemId);
        // The quantity, not the slots: a stack that grows (feathers) stays one slot.
        int before = Rs2Inventory.itemQuantity(itemId);
        int walkMs = pickUpTimeout(drop);
        if (!drop.click("Take")) {
            // Left for now, no reason to give the step up: eight such clicks in a row would (run 2026-12-22).
            covered.add(drop.getTileItem());
            return Optional.of(waiting("Leaving the " + name + ", it cannot be clicked"));
        }
        TileItem item = drop.getTileItem();
        sleepUntil(() -> Rs2Inventory.itemQuantity(itemId) > before || isGone(item), walkMs);
        // The inventory may show it a moment after the ground no longer does.
        if (sleepUntil(() -> Rs2Inventory.itemQuantity(itemId) > before, IN_INVENTORY_MS)) {
            return Optional.of(working("Picked up " + name));
        }
        return Optional.of(isGone(item) ? waiting("Someone else took the " + name)
                : failedAttempt("Could not pick up the " + name));
    }

    private static boolean isGone(TileItem item) {
        return Microbot.getRs2TileItemCache().getStream().noneMatch(other -> other.getTileItem() == item);
    }

    /** With the time to walk there: a tile per game tick. */
    protected static int pickUpTimeout(Rs2TileItemModel drop) {
        WorldPoint here = Rs2Player.getWorldLocation();
        WorldPoint there = drop.getWorldLocation();
        return here == null || there == null ? TIMEOUT_MS : TIMEOUT_MS + 600 * Math.min(PEN_RADIUS, here.distanceTo(there));
    }

    /** One action towards all of an item in the nearest bank. */
    protected final Result bankAll(int itemId, String name) {
        int carried = Rs2Inventory.count(itemId);
        if (!Rs2Bank.isOpen()) {
            return Rs2Bank.walkToBankAndUseBank() && Rs2Bank.isOpen() ? working("Bank opened for " + carried + " " + name)
                    : failedAttempt("Could not reach a bank for the " + name);
        }
        return Rs2Bank.depositAll(itemId) && sleepUntil(() -> Rs2Inventory.count(itemId) == 0, TIMEOUT_MS)
                ? working("Banked " + carried + " " + name) : failedAttempt("Could not bank the " + name);
    }

    protected final Result attack(WorldPoint pen, String animal, String purpose) {
        covered.clear();
        Rs2NpcModel target = freeAnimal(pen, animal);
        if (target == null) {
            return noneFree(pen, animal);
        }
        if (!target.click("Attack")
                || !sleepUntil(Rs2Player::isInteracting, TIMEOUT_MS)) {
            return failedAttempt("Could not attack a " + animal.toLowerCase());
        }
        Optional<Result> hopeless = countAttack(animal);
        if (hopeless.isPresent()) {
            return hopeless.get();
        }
        // The hitpoints each fight starts with show in the log what the last one cost.
        return waiting("Attacking a " + animal.toLowerCase() + " for " + purpose + " with "
                + Rs2Player.getBoostedSkillLevel(Skill.HITPOINTS) + " hitpoints");
    }
}
