package net.runelite.client.plugins.microbot.f2pascent;

import static net.runelite.client.plugins.microbot.util.Global.sleepUntil;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Skill;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.plugins.microbot.util.dialogues.Rs2Dialogue;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import net.runelite.client.plugins.microbot.util.player.Rs2Player;

/**
 * Eats at or below {@value #EAT_AT_PERCENT}% health. Only the route's own food is eaten, never
 * the first thing with an "Eat" option: a cabbage (Black Knights' Fortress), bread (Below Ice
 * Mountain) or the redberry pie (The Knight's Sword) is a quest item. Of cooked meat the last
 * {@value #MEAT_RESERVE} is kept for Below Ice Mountain's sandwich. An eat counts only once the
 * food is seen to leave the inventory.
 */
@Slf4j
final class FoodEater implements Food {
    static final int EAT_AT_PERCENT = 50;
    static final int MEAT_RESERVE = 1;
    private static final int TIMEOUT_MS = 2000;
    private final int eatAtPercent;

    FoodEater() {
        this(EAT_AT_PERCENT);
    }

    /** Eats at this share of full health or below. */
    FoodEater(int eatAtPercent) {
        this.eatAtPercent = eatAtPercent;
    }

    /** Food the route may eat, best first, with how many of each to leave uneaten. */
    static final List<Map.Entry<Integer, Integer>> FOOD = List.of(
            Map.entry(ItemID.COOKED_CHICKEN, 0),
            Map.entry(ItemID.COOKED_MEAT, MEAT_RESERVE),
            Map.entry(ItemID.LOBSTER, 0));

    @Override
    public boolean due() {
        // The food first: it is known without a visit to the client thread, each level costs one.
        if (food().isEmpty()) {
            return false;
        }
        int max = Rs2Player.getRealSkillLevel(Skill.HITPOINTS);
        int now = Rs2Player.getBoostedSkillLevel(Skill.HITPOINTS);
        // The inventory does nothing during a cutscene, which must be clicked on instead.
        return max > 0 && now * 100 <= max * eatAtPercent && !Rs2Dialogue.isInCutScene();
    }

    @Override
    public String eat() {
        Optional<Integer> food = food();
        if (food.isEmpty()) {
            return "Nothing to eat";
        }
        int id = food.get();
        int before = Rs2Inventory.count(id);
        int hitpoints = Rs2Player.getBoostedSkillLevel(Skill.HITPOINTS);
        boolean eaten = Rs2Inventory.interact(id, "Eat") && sleepUntil(() -> Rs2Inventory.count(id) < before, TIMEOUT_MS);
        log.info(F2paLog.format("eat", "item", id, "hitpoints", hitpoints, "eaten", eaten));
        return eaten ? "Ate at " + hitpoints + " hitpoints" : "Could not eat at " + hitpoints + " hitpoints";
    }

    private static Optional<Integer> food() {
        return FOOD.stream().filter(f -> Rs2Inventory.count(f.getKey()) > f.getValue()).map(Map.Entry::getKey).findFirst();
    }
}
