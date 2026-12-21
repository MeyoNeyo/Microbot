package net.runelite.client.plugins.microbot.f2pascent;

import static net.runelite.client.plugins.microbot.util.Global.sleepUntil;

import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Skill;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.globval.WidgetIndices.GenieLampWindow;
import net.runelite.client.plugins.microbot.util.dialogues.Rs2Dialogue;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import net.runelite.client.plugins.microbot.util.inventory.Rs2ItemModel;
import net.runelite.client.plugins.microbot.util.player.Rs2Player;
import net.runelite.client.plugins.microbot.util.widget.Rs2Widget;

/**
 * Rubs XP lamps on the skill chosen in the settings (Prayer by default: the slowest free-to-play
 * skill, see docs/fork/f2p-route.md). Quest rewards are "Antique lamp", the genie's is "Lamp"; both
 * open the same skill window. A use counts only once the skill's XP is seen to rise. After
 * {@value #MAX_FAILED_ATTEMPTS} failed uses in a row the lamps are left alone, so a changed window
 * never stalls the route.
 */
@Slf4j
final class LampUser implements Lamps {
    static final int MAX_FAILED_ATTEMPTS = 3;
    static final Set<String> LAMP_NAMES = Set.of("Antique lamp", "Lamp");
    private static final int WINDOW = GenieLampWindow.GROUP_INDEX;
    private static final int TIMEOUT_MS = 3000;
    private static final Map<Skill, Integer> SKILL_CHILD = new EnumMap<>(Skill.class);

    static {
        SKILL_CHILD.put(Skill.ATTACK, GenieLampWindow.ATTACK_DYNAMIC_CONTAINER);
        SKILL_CHILD.put(Skill.STRENGTH, GenieLampWindow.STRENGHT_DYNAMIC_CONTAINER);
        SKILL_CHILD.put(Skill.RANGED, GenieLampWindow.RANGED_DYNAMIC_CONTAINER);
        SKILL_CHILD.put(Skill.MAGIC, GenieLampWindow.MAGIC_DYNAMIC_CONTAINER);
        SKILL_CHILD.put(Skill.DEFENCE, GenieLampWindow.DEFENSE_DYNAMIC_CONTAINER);
        SKILL_CHILD.put(Skill.HITPOINTS, GenieLampWindow.HITPOINTS_DYNAMIC_CONTAINER);
        SKILL_CHILD.put(Skill.PRAYER, GenieLampWindow.PRAYER_DYNAMIC_CONTAINER);
        SKILL_CHILD.put(Skill.AGILITY, GenieLampWindow.AGILITY_DYNAMIC_CONTAINER);
        SKILL_CHILD.put(Skill.HERBLORE, GenieLampWindow.HERBOLORE_DYNAMIC_CONTAINER);
        SKILL_CHILD.put(Skill.THIEVING, GenieLampWindow.THIEVING_DYNAMIC_CONTAINER);
        SKILL_CHILD.put(Skill.CRAFTING, GenieLampWindow.CRAFTING_DYNAMIC_CONTAINER);
        SKILL_CHILD.put(Skill.RUNECRAFT, GenieLampWindow.RUNECRAFTING_DYNAMIC_CONTAINER);
        SKILL_CHILD.put(Skill.SLAYER, GenieLampWindow.SLAYER_DYNAMIC_CONTAINER);
        SKILL_CHILD.put(Skill.FARMING, GenieLampWindow.FARMING_DYNAMIC_CONTAINER);
        SKILL_CHILD.put(Skill.MINING, GenieLampWindow.MINING_DYNAMIC_CONTAINER);
        SKILL_CHILD.put(Skill.SMITHING, GenieLampWindow.SMITHING_DYNAMIC_CONTAINER);
        SKILL_CHILD.put(Skill.FISHING, GenieLampWindow.FISHING_DYNAMIC_CONTAINER);
        SKILL_CHILD.put(Skill.COOKING, GenieLampWindow.COOKING_DYNAMIC_CONTAINER);
        SKILL_CHILD.put(Skill.FIREMAKING, GenieLampWindow.FIREMAKING_DYNAMIC_CONTAINER);
        SKILL_CHILD.put(Skill.WOODCUTTING, GenieLampWindow.WOODCUTTING_DYNAMIC_CONTAINER);
        SKILL_CHILD.put(Skill.FLETCHING, GenieLampWindow.FLETCHING_DYNAMIC_CONTAINER);
        SKILL_CHILD.put(Skill.CONSTRUCTION, GenieLampWindow.CONSTRUCTION_DYNAMIC_CONTAINER);
    }

    private final Supplier<Skill> skill;
    private int failedAttempts;

    LampUser(Supplier<Skill> skill) {
        this.skill = skill;
    }

    @Override
    public boolean due() {
        return failedAttempts < MAX_FAILED_ATTEMPTS && lamp().isPresent()
                && !Rs2Dialogue.isInDialogue() && !Rs2Player.isAnimating();
    }

    @Override
    public String use() {
        Skill target = skill.get();
        Integer child = SKILL_CHILD.get(target);
        Optional<Rs2ItemModel> lamp = lamp();
        if (child == null || lamp.isEmpty()) {
            failedAttempts = MAX_FAILED_ATTEMPTS;
            return "No lamp choice for " + target;
        }
        String name = lamp.get().getName();
        int before = Microbot.getClient().getSkillExperience(target);
        boolean used = (Rs2Widget.isWidgetVisible(WINDOW, 0)
                        || Rs2Inventory.interact(lamp.get().getId(), "Rub")
                        && sleepUntil(() -> Rs2Widget.isWidgetVisible(WINDOW, 0), TIMEOUT_MS))
                && Rs2Widget.clickWidget(WINDOW, child)
                && Rs2Widget.clickWidget("Confirm", Optional.of(WINDOW), 0, false)
                && sleepUntil(() -> Microbot.getClient().getSkillExperience(target) > before, TIMEOUT_MS);
        int after = Microbot.getClient().getSkillExperience(target);
        log.info(F2paLog.format("lamp", "item", name, "skill", target.getName(), "used", used,
                "xpBefore", before, "xpAfter", after));
        if (used) {
            failedAttempts = 0;
            return "Used " + ("AEIOU".indexOf(name.charAt(0)) >= 0 ? "an " : "a ") + name + " on " + target.getName();
        }
        failedAttempts++;
        return "Could not use the " + name + " on " + target.getName() + " (" + failedAttempts + "/"
                + MAX_FAILED_ATTEMPTS + (failedAttempts >= MAX_FAILED_ATTEMPTS ? ", leaving it" : "") + ")";
    }

    private static Optional<Rs2ItemModel> lamp() {
        return Rs2Inventory.items().filter(item -> LAMP_NAMES.contains(item.getName())).findFirst();
    }
}
