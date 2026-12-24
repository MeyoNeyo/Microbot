package net.runelite.client.plugins.microbot.f2pascent;

import static net.runelite.client.plugins.microbot.util.Global.sleepUntil;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Skill;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.util.dialogues.Rs2Dialogue;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import net.runelite.client.plugins.microbot.util.inventory.Rs2ItemModel;
import net.runelite.client.plugins.microbot.util.player.Rs2Player;
import net.runelite.client.plugins.microbot.util.widget.Rs2Widget;

/**
 * Rubs XP lamps on the skill chosen in the settings (Prayer by default: the slowest free-to-play
 * skill, see docs/fork/f2p-route.md). Quest rewards are "Antique lamp", the genie's is "Lamp"; both
 * open the same skill window. The lamps of the reworked combat quests ask in the chat instead: four
 * skills a page and "More options..." (Black Knights' Fortress, run 2026-12-24). A use counts only once the skill's XP is seen to rise. After
 * {@value #MAX_FAILED_ATTEMPTS} failed uses in a row the lamps are left alone, so a changed window
 * never stalls the route.
 */
@Slf4j
final class LampUser implements Lamps {
    static final int MAX_FAILED_ATTEMPTS = 3;
    static final Set<String> LAMP_NAMES = Set.of("Antique lamp", "Lamp");
    private static final String NEXT_PAGE = "More options";
    private static final int TIMEOUT_MS = 3000;
    /** Two game ticks: the XP follows on the click within that. */
    private static final int PAGE_TIMEOUT_MS = 1200;
    private static final int MAX_PAGES_AFTER = 4;
    /**
     * The skill buttons from the game's own interface ids, which follow game updates. The older
     * WidgetIndices.GenieLampWindow numbers predate Sailing (child 7) and put a Prayer pick on
     * Hitpoints (run 2026-12-21).
     */
    private static final Map<Skill, Integer> SKILL_BUTTON = new EnumMap<>(Skill.class);

    static {
        SKILL_BUTTON.put(Skill.ATTACK, InterfaceID.Xpreward.ATTACK);
        SKILL_BUTTON.put(Skill.STRENGTH, InterfaceID.Xpreward.STRENGTH);
        SKILL_BUTTON.put(Skill.RANGED, InterfaceID.Xpreward.RANGED);
        SKILL_BUTTON.put(Skill.MAGIC, InterfaceID.Xpreward.MAGIC);
        SKILL_BUTTON.put(Skill.DEFENCE, InterfaceID.Xpreward.DEFENCE);
        SKILL_BUTTON.put(Skill.HITPOINTS, InterfaceID.Xpreward.HITPOINTS);
        SKILL_BUTTON.put(Skill.PRAYER, InterfaceID.Xpreward.PRAYER);
        SKILL_BUTTON.put(Skill.AGILITY, InterfaceID.Xpreward.AGILITY);
        SKILL_BUTTON.put(Skill.HERBLORE, InterfaceID.Xpreward.HERBLORE);
        SKILL_BUTTON.put(Skill.THIEVING, InterfaceID.Xpreward.THIEVING);
        SKILL_BUTTON.put(Skill.CRAFTING, InterfaceID.Xpreward.CRAFTING);
        SKILL_BUTTON.put(Skill.RUNECRAFT, InterfaceID.Xpreward.RUNECRAFT);
        SKILL_BUTTON.put(Skill.SLAYER, InterfaceID.Xpreward.SLAYER);
        SKILL_BUTTON.put(Skill.FARMING, InterfaceID.Xpreward.FARMING);
        SKILL_BUTTON.put(Skill.MINING, InterfaceID.Xpreward.MINING);
        SKILL_BUTTON.put(Skill.SMITHING, InterfaceID.Xpreward.SMITHING);
        SKILL_BUTTON.put(Skill.FISHING, InterfaceID.Xpreward.FISHING);
        SKILL_BUTTON.put(Skill.COOKING, InterfaceID.Xpreward.COOKING);
        SKILL_BUTTON.put(Skill.FIREMAKING, InterfaceID.Xpreward.FIREMAKING);
        SKILL_BUTTON.put(Skill.WOODCUTTING, InterfaceID.Xpreward.WOODCUTTING);
        SKILL_BUTTON.put(Skill.FLETCHING, InterfaceID.Xpreward.FLETCHING);
        SKILL_BUTTON.put(Skill.CONSTRUCTION, InterfaceID.Xpreward.CONSTRUCTION);
        SKILL_BUTTON.put(Skill.HUNTER, InterfaceID.Xpreward.HUNTER);
    }

    private final Supplier<Skill> skill;
    private int failedAttempts;
    private boolean missed;

    LampUser(Supplier<Skill> skill) {
        this.skill = skill;
    }

    @Override
    public boolean due() {
        return failedAttempts < MAX_FAILED_ATTEMPTS && lamp().isPresent()
                && !Rs2Dialogue.isInDialogue() && !Rs2Player.isAnimating();
    }

    @Override
    public boolean missed() {
        return missed;
    }

    @Override
    public String use() {
        missed = false;
        Skill target = skill.get();
        Integer button = SKILL_BUTTON.get(target);
        Optional<Rs2ItemModel> lamp = lamp();
        if (button == null || lamp.isEmpty()) {
            failedAttempts = MAX_FAILED_ATTEMPTS;
            return "No lamp choice for " + target;
        }
        String name = lamp.get().getName();
        int before = Microbot.getClient().getSkillExperience(target);
        boolean open = Rs2Widget.isWidgetVisible(InterfaceID.Xpreward.UNIVERSE)
                || Rs2Inventory.interact(lamp.get().getId(), "Rub")
                && sleepUntil(() -> Rs2Widget.isWidgetVisible(InterfaceID.Xpreward.UNIVERSE)
                        || Rs2Dialogue.hasSelectAnOption(), TIMEOUT_MS);
        if (open && Rs2Dialogue.hasSelectAnOption()) {
            return useInChat(name, target, before);
        }
        // A use cannot be undone, so confirm only once the button names the chosen skill: a
        // moved layout then costs an attempt, not the lamp.
        boolean picked = open && Rs2Widget.clickWidget(button)
                && sleepUntil(() -> Rs2Widget.hasWidgetText(target.getName(), InterfaceID.Xpreward.CONFIRM, false), TIMEOUT_MS);
        boolean used = picked && Rs2Widget.clickWidget(InterfaceID.Xpreward.CONFIRM)
                && sleepUntil(() -> Microbot.getClient().getSkillExperience(target) > before, TIMEOUT_MS);
        int after = Microbot.getClient().getSkillExperience(target);
        log.info(F2paLog.format("lamp", "item", name, "skill", target.getName(), "opened", open, "picked", picked, "used", used,
                "xpBefore", before, "xpAfter", after));
        return outcome(used, name, target);
    }

    /** The lamp that asks in the chat: turn the pages up to the one with the skill, and pick it there. */
    private String useInChat(String name, Skill target, int before) {
        Set<String> seen = new HashSet<>();
        String page = shownOptions();
        while (!Rs2Dialogue.hasDialogueOption(target.getName())) {
            String turned = page;
            if (!seen.add(page) || !Rs2Dialogue.clickOption(NEXT_PAGE)
                    || !sleepUntil(() -> Rs2Dialogue.hasSelectAnOption() && !shownOptions().equals(turned), TIMEOUT_MS)) {
                log.info(F2paLog.format("lamp", "item", name, "skill", target.getName(), "offered", false,
                        "pages", String.join(" || ", seen), "shown", shownOptions()));
                failedAttempts = MAX_FAILED_ATTEMPTS;
                missed = true;
                return "The " + name + " does not offer " + target.getName() + ", leaving it";
            }
            page = shownOptions();
        }
        String asked = page;
        // The chosen option turns into "Please wait..."; the XP comes only once the page after it is clicked on.
        boolean picked = Rs2Dialogue.clickOption(target.getName())
                && sleepUntil(() -> gained(target, before) || !Rs2Dialogue.hasSelectAnOption()
                        || Rs2Dialogue.hasDialogueOption("Yes"), TIMEOUT_MS);
        List<String> then = new ArrayList<>();
        for (int click = 0; picked && click < MAX_PAGES_AFTER && !gained(target, before); click++) {
            sleepUntil(() -> gained(target, before) || Rs2Dialogue.hasContinue()
                    || Rs2Dialogue.hasDialogueOption("Yes"), TIMEOUT_MS);
            if (Rs2Dialogue.hasContinue()) {
                then.add("continue");
                Rs2Dialogue.clickContinue();
            } else if (Rs2Dialogue.hasDialogueOption("Yes")) {
                then.add(shownOptions());
                Rs2Dialogue.clickOption("Yes");
            } else {
                break;
            }
            sleepUntil(() -> gained(target, before), PAGE_TIMEOUT_MS);
        }
        boolean used = gained(target, before);
        log.info(F2paLog.format("lamp", "item", name, "skill", target.getName(), "offered", true, "shown", asked,
                "picked", picked, "then", String.join(" || ", then), "used", used, "xpBefore", before,
                "xpAfter", Microbot.getClient().getSkillExperience(target)));
        return outcome(used, name, target);
    }

    private static boolean gained(Skill skill, int before) {
        return Microbot.getClient().getSkillExperience(skill) > before;
    }

    private static String shownOptions() {
        return Rs2Dialogue.getDialogueOptions().stream().map(Widget::getText).collect(Collectors.joining(" | "));
    }

    private String outcome(boolean used, String name, Skill target) {
        if (used) {
            failedAttempts = 0;
            return "Used " + ("AEIOU".indexOf(name.charAt(0)) >= 0 ? "an " : "a ") + name + " on " + target.getName();
        }
        failedAttempts++;
        missed = true;
        return "Could not use the " + name + " on " + target.getName() + " (" + failedAttempts + "/"
                + MAX_FAILED_ATTEMPTS + (failedAttempts >= MAX_FAILED_ATTEMPTS ? ", leaving it" : "") + ")";
    }

    private static Optional<Rs2ItemModel> lamp() {
        return Rs2Inventory.items().filter(item -> LAMP_NAMES.contains(item.getName())).findFirst();
    }
}
