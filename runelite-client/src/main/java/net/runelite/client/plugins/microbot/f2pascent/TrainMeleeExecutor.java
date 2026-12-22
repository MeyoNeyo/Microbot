package net.runelite.client.plugins.microbot.f2pascent;

import static net.runelite.client.plugins.microbot.util.Global.sleepUntil;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import net.runelite.api.Skill;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import net.runelite.client.plugins.microbot.util.player.Rs2Player;
import net.runelite.client.plugins.microbot.util.tabs.Rs2Tab;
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
public class TrainMeleeExecutor extends PenExecutor {
    static final int MAX_FAILED_ATTEMPTS = 8;
    /** Lumbridge cow pen, east of the river (the Quest Helper's Lumbridge diary spot). */
    static final WorldPoint COW_PEN = new WorldPoint(3257, 3267, 0);
    /** Chicken pen by the mill (the Quest Helper's Cook's Assistant egg spot). */
    static final WorldPoint CHICKEN_PEN = new WorldPoint(3177, 3296, 0);
    /** Below this level of the trained skill the animals are chickens, from it on cows. */
    static final int CHICKENS_UNTIL = 10;
    private static final int LOOT_RADIUS = 3;
    /** Picked up beside the player: bones to bury, feathers (stackable) to keep. */
    static final List<Integer> LOOT = List.of(ItemID.BONES, ItemID.FEATHER);
    /** Levels per round; within a round the skills come in {@link #SKILLS} order. */
    static final int ROUND = 5;
    static final List<Skill> SKILLS = List.of(Skill.STRENGTH, Skill.ATTACK, Skill.DEFENCE);
    /** Sword styles: stab trains Attack, lunge Strength, block Defence (varp COM_MODE values). */
    static final Map<Skill, Integer> STYLE = Map.of(Skill.ATTACK, 0, Skill.STRENGTH, 1, Skill.DEFENCE, 3);
    private static final Map<Integer, Integer> STYLE_BUTTON = Map.of(0, InterfaceID.CombatInterface._0,
            1, InterfaceID.CombatInterface._1, 3, InterfaceID.CombatInterface._3);

    private final Map<Skill, Integer> targets;

    /** The same target for all three. */
    public TrainMeleeExecutor(int level) {
        this(Map.of(Skill.STRENGTH, level, Skill.ATTACK, level, Skill.DEFENCE, level));
    }

    public TrainMeleeExecutor(Map<Skill, Integer> targets) {
        super(MAX_FAILED_ATTEMPTS);
        this.targets = Map.copyOf(targets);
    }

    /** The skill to train now: the first below the current round's level; empty when all reached their target. */
    Optional<Skill> skillToTrain() {
        return skillToTrain(levels());
    }

    /** Read once per tick: each level is a trip to the client thread. */
    private static Map<Skill, Integer> levels() {
        return SKILLS.stream().collect(Collectors.toMap(skill -> skill, Rs2Player::getRealSkillLevel));
    }

    private Optional<Skill> skillToTrain(Map<Skill, Integer> levels) {
        int highest = targets.values().stream().mapToInt(Integer::intValue).max().orElse(0);
        for (int round = ROUND; round < highest + ROUND; round += ROUND) {
            for (Skill skill : SKILLS) {
                if (levels.get(skill) < Math.min(round, targets.getOrDefault(skill, 0))) {
                    return Optional.of(skill);
                }
            }
        }
        return Optional.empty();
    }

    private int goal(Skill skill, int level) {
        return Math.min(targets.getOrDefault(skill, 0), (level / ROUND + 1) * ROUND);
    }

    @Override
    public Result execute(Step step) {
        Map<Skill, Integer> levels = levels();
        Optional<Skill> train = skillToTrain(levels);
        if (train.isEmpty()) {
            return done("Strength, Attack and Defence reached " + targets);
        }
        Skill skill = train.get();
        int level = levels.get(skill);
        boolean chickens = level < CHICKENS_UNTIL;
        WorldPoint pen = chickens ? CHICKEN_PEN : COW_PEN;
        String animal = chickens ? "Chicken" : "Cow";
        Optional<Result> fight = fight(pen, animal, name(skill) + " " + level + "/" + goal(skill, level));
        if (fight.isPresent()) {
            return fight.get();
        }
        int bones = Rs2Inventory.count(ItemID.BONES);
        if (bones > 0) {
            if (!Rs2Inventory.interact(ItemID.BONES, "Bury")
                    || !sleepUntil(() -> Rs2Inventory.count(ItemID.BONES) < bones, TIMEOUT_MS)) {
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
        Optional<Result> entering = enter(pen, animal);
        if (entering.isPresent()) {
            return entering.get();
        }
        for (int loot : LOOT) {
            if (!Rs2Inventory.isFull() || (loot == ItemID.FEATHER && Rs2Inventory.hasItem(ItemID.FEATHER))) {
                Optional<Result> looted = loot(loot, LOOT_RADIUS, loot == ItemID.BONES ? "bones" : "feathers");
                if (looted.isPresent()) {
                    return looted.get();
                }
            }
        }
        return attack(pen, animal, name(skill));
    }

    private static String name(Skill skill) {
        return skill.getName();
    }
}
