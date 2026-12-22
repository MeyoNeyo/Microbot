package net.runelite.client.plugins.microbot.f2pascent;

import static net.runelite.client.plugins.microbot.util.Global.sleepUntil;

import java.util.List;
import java.util.Optional;
import net.runelite.api.Skill;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.ObjectID;
import net.runelite.client.plugins.microbot.util.dialogues.Rs2Dialogue;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import net.runelite.client.plugins.microbot.util.player.Rs2Player;
import net.runelite.client.plugins.microbot.util.widget.Rs2Widget;

/**
 * Trains Cooking on cows' raw beef and keeps the food, one game action per call: kill cows in the
 * Lumbridge pen until the inventory is full of raw beef, cook it on the range in Lumbridge Castle's
 * kitchen, and again until Cooking reaches the target, the
 * inventory holds {@code stock} cooked meat and {@code burnt} burnt meat (Witch's Potion uses one).
 * Cooked and burnt meat past those numbers is dropped. A cook counts once raw beef is seen to go:
 * at low levels much of it burns, which is progress too. FAILED after
 * {@value #MAX_FAILED_ATTEMPTS} actions in a row that did not land, or when the cow part fails.
 */
public class CookingTrainer extends AttemptExecutor {
    static final int MAX_FAILED_ATTEMPTS = 4;
    /** Lumbridge cow pen, east of the river (the Quest Helper's Lumbridge diary spot). */
    static final WorldPoint COW_PEN = new WorldPoint(3257, 3267, 0);
    /** The Lumbridge Castle kitchen range (the Quest Helper's Lumbridge diary bread step). */
    static final WorldPoint LUMBRIDGE_RANGE = new WorldPoint(3212, 3216, 0);
    private static final int NEAR = 3;
    private static final int COOK_TIMEOUT_MS = 5000;
    private static final int DROP_TIMEOUT_MS = 2000;
    /**
     * What to pick in the make menu, in order. The menu names the product or the raw item (the
     * wiki does not say which); members also get "Make sinew", which neither text matches.
     */
    static final List<String> MENU_CHOICES = List.of("Cooked meat", "Raw beef");

    private final FarmDropExecutor cows;
    private final int level;
    private final int stock;
    private final int burnt;

    public CookingTrainer(int level, int stock, int burnt) {
        this(new FarmDropExecutor(COW_PEN, "Cow", ItemID.RAW_BEEF, Integer.MAX_VALUE, "raw beef"),
                level, stock, burnt);
    }

    CookingTrainer(FarmDropExecutor cows, int level, int stock, int burnt) {
        super(MAX_FAILED_ATTEMPTS);
        this.cows = cows;
        this.level = level;
        this.stock = stock;
        this.burnt = burnt;
    }

    @Override
    public Result execute(Step step) {
        int cooked = Rs2Inventory.count(ItemID.COOKED_MEAT);
        int burned = Rs2Inventory.count(ItemID.BURNT_MEAT);
        int raw = Rs2Inventory.count(ItemID.RAW_BEEF);
        int cooking = Rs2Player.getRealSkillLevel(Skill.COOKING);
        if (cooking >= level && cooked >= stock && burned >= burnt) {
            return done("Cooking " + cooking + ", " + cooked + " cooked meat, " + burned + " burnt");
        }
        boolean amongCows = near(COW_PEN, PenExecutor.PEN_RADIUS);
        // Among the cows the character animates from fighting, not cooking.
        if (!amongCows && Rs2Player.isAnimating()) {
            if (raw > 0 && sleepUntil(() -> Rs2Inventory.count(ItemID.RAW_BEEF) < raw, COOK_TIMEOUT_MS)) {
                return working(progress());
            }
            return working("Busy");
        }
        if (burned > burnt) {
            return drop(ItemID.BURNT_MEAT, burned, "burnt meat");
        }
        if (cooked > stock) {
            return drop(ItemID.COOKED_MEAT, cooked, "cooked meat");
        }
        if (raw == 0) {
            if (Rs2Inventory.emptySlotCount() == 0) {
                return failed("No room for raw beef");
            }
            return part("", cows, cows.execute(Rs2Inventory.emptySlotCount()));
        }
        if (Rs2Inventory.emptySlotCount() > 0 && amongCows) {
            // Still among the cows with room: fill up before the walk to the range.
            return part("", cows, cows.execute(raw + Rs2Inventory.emptySlotCount()));
        }
        Optional<Result> walk = walkTo(LUMBRIDGE_RANGE, NEAR, NEAR - 1, "the range",
                () -> Reach.object(LUMBRIDGE_RANGE, ObjectID.COOKSQUESTRANGE));
        if (walk.isPresent()) {
            return walk.get();
        }
        if (Rs2Widget.isProductionWidgetOpen()) {
            boolean picked = MENU_CHOICES.stream().anyMatch(Rs2Widget::handleProcessingInterface);
            if (!picked || !sleepUntil(() -> Rs2Inventory.count(ItemID.RAW_BEEF) < raw, COOK_TIMEOUT_MS)) {
                return failedAttempt("Picked cooking in the make menu but no beef went");
            }
            return working(progress());
        }
        if (Rs2Dialogue.hasSelectAnOption()) {
            // A chat choice instead of the make menu: cook, never sinew.
            if (!Rs2Dialogue.clickOption("Cook", false)
                    || !sleepUntil(() -> Rs2Inventory.count(ItemID.RAW_BEEF) < raw, COOK_TIMEOUT_MS)) {
                return failedAttempt("Picked cooking in the chat but no beef went");
            }
            return working(progress());
        }
        if (!Rs2Inventory.useItemOnObject(ItemID.RAW_BEEF, ObjectID.COOKSQUESTRANGE)
                || !sleepUntil(() -> Rs2Widget.isProductionWidgetOpen() || Rs2Dialogue.hasSelectAnOption()
                        || Rs2Inventory.count(ItemID.RAW_BEEF) < raw, Reach.CLICK_TIMEOUT_MS)) {
            return failedAttempt("Used raw beef on the range but nothing happened");
        }
        return working(Rs2Inventory.count(ItemID.RAW_BEEF) < raw ? progress() : "Choosing what to cook");
    }

    private Result drop(int itemId, int before, String name) {
        if (!Rs2Inventory.drop(itemId) || !sleepUntil(() -> Rs2Inventory.count(itemId) < before, DROP_TIMEOUT_MS)) {
            return failedAttempt("Could not drop spare " + name);
        }
        return working("Dropped spare " + name);
    }

    private String progress() {
        return "Cooking " + Rs2Player.getRealSkillLevel(Skill.COOKING) + "/" + level + ", "
                + Rs2Inventory.count(ItemID.COOKED_MEAT) + "/" + stock + " cooked meat";
    }

    @Override
    public void stop() {
        super.stop();
        cows.stop();
    }
}
