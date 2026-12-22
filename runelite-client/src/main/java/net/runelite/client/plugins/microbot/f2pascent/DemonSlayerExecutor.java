package net.runelite.client.plugins.microbot.f2pascent;

import net.runelite.api.gameval.ItemID;
import net.runelite.client.plugins.microbot.util.dialogues.Rs2Dialogue;
import net.runelite.client.plugins.microbot.util.equipment.Rs2Equipment;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;

/**
 * Demon Slayer through the Quest Helper, with Traiborn's 25 bones collected on the way, since the
 * Quest Helper only lists them. Once Rovin's and the drain key are carried and Traiborn's is not,
 * bones are farmed from the Lumbridge chickens until {@value F2pRoute#BONES} are carried or the
 * inventory is full, then the Quest Helper hands them over; Traiborn takes them in several trips,
 * so this repeats until his key comes. No game value counts the bones he holds, so none is needed:
 * the loop ends on the key. While a dialogue is open, and for {@link #HANDOVER_GRACE_TICKS} calls
 * after carried bones are seen to go, the Quest Helper keeps the turn, so the key that follows the
 * handover is not walked away from.
 */
public class DemonSlayerExecutor implements StepExecutor {
    static final int HANDOVER_GRACE_TICKS = Ticks.in(9000);

    private final StepExecutor quest;
    private final FarmDropExecutor bones;
    private boolean handing;
    private int grace;
    private boolean farming;
    private String status = "Not started";

    public DemonSlayerExecutor(StepExecutor quest, FarmDropExecutor bones) {
        this.quest = quest;
        this.bones = bones;
    }

    @Override
    public Result execute(Step step) {
        int carried = Rs2Inventory.count(ItemID.BONES);
        if (Rs2Dialogue.isInDialogue() || !needsBones()) {
            handing = false;
            return runQuest(step);
        }
        if (handing && carried == 0) {
            // Handed over: Traiborn's key may still be on its way.
            handing = false;
            grace = HANDOVER_GRACE_TICKS;
        }
        if (grace > 0) {
            grace--;
            return runQuest(step);
        }
        if (handing || carried >= F2pRoute.BONES || carried > 0 && Rs2Inventory.emptySlotCount() == 0) {
            handing = true;
            return runQuest(step);
        }
        int target = Math.min(F2pRoute.BONES, carried + Rs2Inventory.emptySlotCount());
        if (target == 0) {
            status = "No room for Traiborn's bones";
            return Result.FAILED;
        }
        if (!farming) {
            quest.stop();
            farming = true;
        }
        Result farmed = bones.execute(target);
        status = "Bones for Traiborn: " + bones.status();
        if (farmed == Result.FAILED) {
            return Result.FAILED;
        }
        if (farmed == Result.DONE) {
            handing = true;
        }
        return Result.WORKING;
    }

    /** Rovin's and the drain key carried, Traiborn's not, Silverlight not yet given. */
    private static boolean needsBones() {
        return Rs2Inventory.hasItem(F2pRoute.ROVIN_KEY) && Rs2Inventory.hasItem(F2pRoute.DRAIN_KEY)
                && !Rs2Inventory.hasItem(F2pRoute.TRAIBORN_KEY)
                && !Rs2Inventory.hasItem(ItemID.SILVERLIGHT) && !Rs2Equipment.isWearing(ItemID.SILVERLIGHT);
    }

    private Result runQuest(Step step) {
        if (farming) {
            bones.stop();
            farming = false;
        }
        Result result = quest.execute(step);
        status = quest.status();
        return result;
    }

    @Override
    public void stop() {
        quest.stop();
        bones.stop();
        farming = false;
        handing = false;
        grace = 0;
    }

    @Override
    public boolean busy() {
        return !farming && quest.busy();
    }

    @Override
    public boolean missed() {
        return farming ? bones.missed() : quest.missed();
    }

    @Override
    public boolean ownsScriptStatus() {
        return farming || quest.ownsScriptStatus();
    }

    @Override
    public String status() {
        return status;
    }
}
