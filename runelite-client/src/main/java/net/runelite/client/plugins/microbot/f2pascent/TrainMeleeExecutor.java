package net.runelite.client.plugins.microbot.f2pascent;

import static net.runelite.client.plugins.microbot.util.Global.sleepUntil;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.runelite.api.Skill;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import net.runelite.client.plugins.microbot.util.player.Rs2Player;
import net.runelite.client.plugins.microbot.util.tabs.Rs2Tab;
import net.runelite.client.plugins.microbot.util.tile.Rs2Tile;
import net.runelite.client.plugins.microbot.util.walker.Rs2Walker;
import net.runelite.client.plugins.microbot.util.walker.WalkerState;
import net.runelite.client.plugins.microbot.util.widget.Rs2Widget;

/**
 * Trains Strength, Attack and Defence to their targets in rounds of {@value #ROUND} levels, Strength
 * first because it raises the max hit: Strength to 5, Attack to 5, Defence to 5, then each to 10,
 * and so on, a round never past a skill's own target. One game action per call: the combat style
 * is set for the skill of the moment, and
 * the nearest free animal is attacked: chickens while that skill is below {@value #CHICKENS_UNTIL}
 * (3 hitpoints, quick and safe kills), cows after that. Bones beside the player are picked up and
 * buried for Prayer, feathers are picked up (one stacked slot). Below {@value #REST_BELOW_HITPOINTS} hitpoints the player rests
 * (a cow hits at most 1). FAILED after {@value #MAX_FAILED_ATTEMPTS} actions in a row that did not land.
 */
public class TrainMeleeExecutor implements StepExecutor {
    static final int MAX_FAILED_ATTEMPTS = 8;
    static final int REST_BELOW_HITPOINTS = 4;
    /** Lumbridge cow pen, east of the river (the Quest Helper's Lumbridge diary spot). */
    static final WorldPoint COW_PEN = new WorldPoint(3257, 3267, 0);
    /** Chicken pen by the mill (the Quest Helper's Cook's Assistant egg spot). */
    static final WorldPoint CHICKEN_PEN = new WorldPoint(3177, 3296, 0);
    /** Below this level of the trained skill the animals are chickens, from it on cows. */
    static final int CHICKENS_UNTIL = 10;
    static final int PEN_RADIUS = 12;
    private static final int ARRIVE_DISTANCE = 4;
    private static final int THROUGH_GATE_DISTANCE = 2;
    private static final int LOOT_RADIUS = 3;
    private static final int TIMEOUT_MS = 3000;
    /** Picked up beside the player: bones to bury, feathers (stackable) to keep. */
    static final List<Integer> LOOT = List.of(ItemID.BONES, ItemID.FEATHER);
    /** Levels per round; within a round the skills come in {@link #SKILLS} order. */
    static final int ROUND = 5;
    static final List<Skill> SKILLS = List.of(Skill.STRENGTH, Skill.ATTACK, Skill.DEFENCE);
    /** Sword styles: stab trains Attack, lunge Strength, block Defence (varp COM_MODE values). */
    static final Map<Skill, Integer> STYLE = Map.of(Skill.ATTACK, 0, Skill.STRENGTH, 1, Skill.DEFENCE, 3);
    private static final Map<Integer, Integer> STYLE_BUTTON = Map.of(0, InterfaceID.CombatInterface._0,
            1, InterfaceID.CombatInterface._1, 3, InterfaceID.CombatInterface._3);

    private final Approach approach = new Approach();
    private final Map<Skill, Integer> targets;
    private int failedAttempts;
    private String status = "Not started";

    /** The same target for all three. */
    public TrainMeleeExecutor(int level) {
        this(Map.of(Skill.STRENGTH, level, Skill.ATTACK, level, Skill.DEFENCE, level));
    }

    public TrainMeleeExecutor(Map<Skill, Integer> targets) {
        this.targets = Map.copyOf(targets);
    }

    /** The skill to train now: the first below the current round's level; empty when all reached their target. */
    Optional<Skill> skillToTrain() {
        int highest = targets.values().stream().mapToInt(Integer::intValue).max().orElse(0);
        for (int round = ROUND; round < highest + ROUND; round += ROUND) {
            for (Skill skill : SKILLS) {
                int goal = Math.min(round, targets.getOrDefault(skill, 0));
                if (Rs2Player.getRealSkillLevel(skill) < goal) {
                    return Optional.of(skill);
                }
            }
        }
        return Optional.empty();
    }

    private int goal(Skill skill) {
        int real = Rs2Player.getRealSkillLevel(skill);
        return Math.min(targets.getOrDefault(skill, 0), (real / ROUND + 1) * ROUND);
    }

    @Override
    public Result execute(Step step) {
        Optional<Skill> train = skillToTrain();
        if (train.isEmpty()) {
            failedAttempts = 0;
            status = "Strength, Attack and Defence reached " + targets;
            return Result.DONE;
        }
        Skill skill = train.get();
        if (Rs2Player.isInCombat() || Rs2Player.isAnimating()) {
            return working("Fighting (" + name(skill) + " " + Rs2Player.getRealSkillLevel(skill) + "/" + goal(skill) + ")");
        }
        if (Rs2Inventory.hasItem(ItemID.BONES)) {
            if (!Rs2Inventory.interact(ItemID.BONES, "Bury")
                    || !sleepUntil(() -> !Rs2Inventory.hasItem(ItemID.BONES), TIMEOUT_MS)) {
                return failedAttempt("Could not bury the bones");
            }
            return working("Buried bones");
        }
        int style = STYLE.get(skill);
        if (Microbot.getVarbitPlayerValue(VarPlayerID.COM_MODE) != style) {
            Rs2Tab.switchToCombatOptionsTab();
            if (!Rs2Widget.clickWidget(STYLE_BUTTON.get(style))
                    || !sleepUntil(() -> Microbot.getVarbitPlayerValue(VarPlayerID.COM_MODE) == style, TIMEOUT_MS)) {
                return failedAttempt("Could not set the combat style for " + name(skill));
            }
            Rs2Tab.switchToInventoryTab();
            return working("Combat style set for " + name(skill));
        }
        boolean chickens = Rs2Player.getRealSkillLevel(skill) < CHICKENS_UNTIL;
        WorldPoint pen = chickens ? CHICKEN_PEN : COW_PEN;
        String animal = chickens ? "Chicken" : "Cow";
        WorldPoint here = Rs2Player.getWorldLocation();
        if (here == null || here.getPlane() != pen.getPlane() || here.distanceTo(pen) > PEN_RADIUS) {
            WalkerState walk = approach.step(pen, ARRIVE_DISTANCE);
            if (walk == WalkerState.MOVING) {
                status = "Walking to the " + animal.toLowerCase() + " pen";
                return Result.WORKING;
            }
            if (walk != WalkerState.ARRIVED) {
                return failedAttempt("Could not get to the " + animal.toLowerCase() + " pen (" + walk + ")");
            }
        }
        if (!Rs2Tile.isTileReachable(pen) && !Rs2Walker.walkTo(pen, THROUGH_GATE_DISTANCE)) {
            return failedAttempt("Could not get past the " + animal.toLowerCase() + " pen gate");
        }
        if (Rs2Player.getBoostedSkillLevel(Skill.HITPOINTS) < REST_BELOW_HITPOINTS) {
            status = "Resting until hitpoints come back";
            return Result.WORKING;
        }
        for (int loot : LOOT) {
            if (!Rs2Inventory.isFull() || (loot == ItemID.FEATHER && Rs2Inventory.hasItem(ItemID.FEATHER))) {
                int before = Rs2Inventory.count(loot);
                if (Microbot.getRs2TileItemCache().query().withId(loot).within(LOOT_RADIUS).interact("Take")) {
                    String what = loot == ItemID.BONES ? "bones" : "feathers";
                    if (!sleepUntil(() -> Rs2Inventory.count(loot) > before, TIMEOUT_MS)) {
                        return failedAttempt("Could not pick up the " + what);
                    }
                    return working("Picked up " + what);
                }
            }
        }
        if (!Microbot.getRs2NpcCache().query().withName(animal)
                .where(npc -> !npc.isInteracting())
                .within(pen, PEN_RADIUS)
                .interact("Attack")
                || !sleepUntil(Rs2Player::isInCombat, TIMEOUT_MS)) {
            return failedAttempt("Could not attack a " + animal.toLowerCase());
        }
        return working("Attacking a " + animal.toLowerCase() + " for " + name(skill));
    }

    private static String name(Skill skill) {
        return skill.getName();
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
