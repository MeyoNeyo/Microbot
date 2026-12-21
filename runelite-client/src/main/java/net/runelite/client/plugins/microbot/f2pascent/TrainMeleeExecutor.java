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
 * Trains Attack, Strength and Defence to {@code level}, one game action per call: the lowest of
 * the three below the target is trained (ties in that order), the combat style is set for it, and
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
    static final List<Skill> SKILLS = List.of(Skill.ATTACK, Skill.STRENGTH, Skill.DEFENCE);
    /** Sword styles: stab trains Attack, lunge Strength, block Defence (varp COM_MODE values). */
    static final Map<Skill, Integer> STYLE = Map.of(Skill.ATTACK, 0, Skill.STRENGTH, 1, Skill.DEFENCE, 3);
    private static final Map<Integer, Integer> STYLE_BUTTON = Map.of(0, InterfaceID.CombatInterface._0,
            1, InterfaceID.CombatInterface._1, 3, InterfaceID.CombatInterface._3);

    private final Approach approach = new Approach();
    private final int level;
    private int failedAttempts;
    private String status = "Not started";

    public TrainMeleeExecutor(int level) {
        this.level = level;
    }

    /** The skill to train now: the lowest of the three below the target; empty when all reached it. */
    Optional<Skill> skillToTrain() {
        Skill lowest = null;
        for (Skill skill : SKILLS) {
            int real = Rs2Player.getRealSkillLevel(skill);
            if (real < level && (lowest == null || real < Rs2Player.getRealSkillLevel(lowest))) {
                lowest = skill;
            }
        }
        return Optional.ofNullable(lowest);
    }

    @Override
    public Result execute(Step step) {
        Optional<Skill> train = skillToTrain();
        if (train.isEmpty()) {
            failedAttempts = 0;
            status = "Attack, Strength and Defence are " + level;
            return Result.DONE;
        }
        Skill skill = train.get();
        if (Rs2Player.isInCombat() || Rs2Player.isAnimating()) {
            return working("Fighting (" + name(skill) + " " + Rs2Player.getRealSkillLevel(skill) + "/" + level + ")");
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
                    sleepUntil(() -> Rs2Inventory.count(loot) > before, TIMEOUT_MS);
                    return working(loot == ItemID.BONES ? "Picked up bones" : "Picked up feathers");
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
