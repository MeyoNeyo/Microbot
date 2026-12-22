package net.runelite.client.plugins.microbot.f2pascent;

import static net.runelite.client.plugins.microbot.util.Global.sleepUntil;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;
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
 * (3 hitpoints, quick and safe kills), cows after that. After every {@value #KILLS_PER_ROUND} kills
 * comes one short loot round: bones and feathers around the player, whoever left them there, at most
 * {@value #MAX_PICKS} picks or {@value #ROUND_SECONDS} seconds; then the bones are buried for Prayer and
 * the fight goes on, also when more lies there. Below {@value #REST_BELOW_HITPOINTS} hitpoints the player rests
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
    /** Kills before a loot round: the first drop still lies there after the last kill. */
    static final int KILLS_PER_ROUND = 3;
    /** Bones and feathers of each kill; drops others left must not keep the training waiting. */
    static final int MAX_PICKS = 2 * KILLS_PER_ROUND;
    static final int ROUND_SECONDS = 10;
    private static final int LOOT_RADIUS = 5;
    /** Picked up around the player: bones to bury, feathers (stackable) to keep. */
    static final Map<Integer, String> LOOT = Map.of(ItemID.BONES, "bones", ItemID.FEATHER, "feathers");
    /** Levels per round; within a round the skills come in {@link #SKILLS} order. */
    static final int ROUND = 5;
    static final List<Skill> SKILLS = List.of(Skill.STRENGTH, Skill.ATTACK, Skill.DEFENCE);
    /** Sword styles: stab trains Attack, lunge Strength, block Defence (varp COM_MODE values). */
    static final Map<Skill, Integer> STYLE = Map.of(Skill.ATTACK, 0, Skill.STRENGTH, 1, Skill.DEFENCE, 3);
    private static final Map<Integer, Integer> STYLE_BUTTON = Map.of(0, InterfaceID.CombatInterface._0,
            1, InterfaceID.CombatInterface._1, 3, InterfaceID.CombatInterface._3);

    private final Map<Skill, Integer> targets;
    private final LongSupplier nanos;
    private int kills;
    private boolean looting;
    private int picks;
    private long lootingSince;

    /** The same target for all three. */
    public TrainMeleeExecutor(int level) {
        this(Map.of(Skill.STRENGTH, level, Skill.ATTACK, level, Skill.DEFENCE, level));
    }

    public TrainMeleeExecutor(Map<Skill, Integer> targets) {
        this(targets, System::nanoTime);
    }

    TrainMeleeExecutor(Map<Skill, Integer> targets, LongSupplier nanos) {
        super(MAX_FAILED_ATTEMPTS);
        this.targets = Map.copyOf(targets);
        this.nanos = nanos;
    }

    @Override
    protected void killed() {
        kills++;
    }

    /** Only the last kill of a round: the earlier drops are looted together with it. */
    @Override
    protected boolean waitsForDrop() {
        return kills >= KILLS_PER_ROUND;
    }

    /** One pick of the loot round; empty when no round is due or this one is over. */
    private Optional<Result> lootRound() {
        if (!looting) {
            if (kills < KILLS_PER_ROUND) {
                return Optional.empty();
            }
            looting = true;
            picks = 0;
            lootingSince = nanos.getAsLong();
        }
        if (picks < MAX_PICKS && nanos.getAsLong() - lootingSince < TimeUnit.SECONDS.toNanos(ROUND_SECONDS)) {
            Map<Integer, String> takes = !Rs2Inventory.isFull() ? LOOT
                    : Rs2Inventory.hasItem(ItemID.FEATHER) ? Map.of(ItemID.FEATHER, LOOT.get(ItemID.FEATHER)) : Map.of();
            Optional<Result> looted = takes.isEmpty() ? Optional.empty() : loot(LOOT_RADIUS, takes);
            if (looted.isPresent()) {
                picks++;
                return looted;
            }
        }
        looting = false;
        kills = 0;
        return Optional.empty();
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
        Optional<Result> looted = lootRound();
        if (looted.isPresent()) {
            return looted.get();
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
        return attack(pen, animal, name(skill));
    }

    private static String name(Skill skill) {
        return skill.getName();
    }
}
