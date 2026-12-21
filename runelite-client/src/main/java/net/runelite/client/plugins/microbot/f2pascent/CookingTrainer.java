package net.runelite.client.plugins.microbot.f2pascent;

import static net.runelite.client.plugins.microbot.util.Global.sleepUntil;

import java.util.List;
import net.runelite.api.Skill;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.ObjectID;
import net.runelite.client.plugins.microbot.util.dialogues.Rs2Dialogue;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import net.runelite.client.plugins.microbot.util.player.Rs2Player;
import net.runelite.client.plugins.microbot.util.walker.WalkerState;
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
public class CookingTrainer implements StepExecutor {
    static final int MAX_FAILED_ATTEMPTS = 4;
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

    private final Approach approach = new Approach();
    private final FarmDropExecutor cows;
    private final int level;
    private final int stock;
    private final int burnt;
    private int failedAttempts;
    private String status = "Not started";

    public CookingTrainer(int level, int stock, int burnt) {
        this(new FarmDropExecutor(TrainMeleeExecutor.COW_PEN, "Cow", ItemID.RAW_BEEF, Integer.MAX_VALUE, "raw beef"),
                level, stock, burnt);
    }

    CookingTrainer(FarmDropExecutor cows, int level, int stock, int burnt) {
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
            failedAttempts = 0;
            status = "Cooking " + cooking + ", " + cooked + " cooked meat, " + burned + " burnt";
            return Result.DONE;
        }
        if (Rs2Player.isAnimating()) {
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
                status = "No room for raw beef";
                return Result.FAILED;
            }
            Result farmed = cows.execute(Rs2Inventory.emptySlotCount());
            if (farmed == Result.FAILED) {
                status = cows.status();
                return Result.FAILED;
            }
            status = cows.status();
            return Result.WORKING;
        }
        if (Rs2Inventory.emptySlotCount() > 0 && Rs2Player.getWorldLocation() != null
                && Rs2Player.getWorldLocation().distanceTo(TrainMeleeExecutor.COW_PEN) <= TrainMeleeExecutor.PEN_RADIUS) {
            // Still among the cows with room: fill up before the walk to the range.
            Result farmed = cows.execute(raw + Rs2Inventory.emptySlotCount());
            status = cows.status();
            return farmed == Result.FAILED ? Result.FAILED : Result.WORKING;
        }
        WorldPoint here = Rs2Player.getWorldLocation();
        if (here == null || here.getPlane() != LUMBRIDGE_RANGE.getPlane() || here.distanceTo(LUMBRIDGE_RANGE) > NEAR) {
            WalkerState walk = approach.step(LUMBRIDGE_RANGE, NEAR - 1);
            if (walk == WalkerState.MOVING) {
                return working("Walking to the range");
            }
            if (walk != WalkerState.ARRIVED) {
                return failedAttempt("Could not get to the range (" + walk + ")");
            }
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
                        || Rs2Inventory.count(ItemID.RAW_BEEF) < raw, COOK_TIMEOUT_MS)) {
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
        approach.reset();
        cows.stop();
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
