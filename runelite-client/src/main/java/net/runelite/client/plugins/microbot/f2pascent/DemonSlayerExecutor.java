package net.runelite.client.plugins.microbot.f2pascent;

import static net.runelite.client.plugins.microbot.util.Global.sleepUntil;

import net.runelite.api.gameval.ItemID;
import net.runelite.client.plugins.microbot.util.bank.Rs2Bank;
import net.runelite.client.plugins.microbot.util.dialogues.Rs2Dialogue;
import net.runelite.client.plugins.microbot.util.equipment.Rs2Equipment;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;

/**
 * Demon Slayer through the Quest Helper, with Traiborn's 25 bones collected on the way, since the
 * Quest Helper only lists them. Once Rovin's and the drain key are carried and Traiborn's is not,
 * the bones saved during the melee training come out of the bank (not before: the keys need the room),
 * and what is short is farmed from the Lumbridge chickens until {@value F2pRoute#BONES} are carried or the
 * inventory is full, then the Quest Helper hands them over; Traiborn takes them in several trips,
 * so this repeats until his key comes. No game value counts the bones he holds, so the
 * bones seen to go are counted here; that count is lost at a restart and then costs some extra bones only:
 * the loop ends on the key. While a dialogue is open, and for {@link #HANDOVER_GRACE_TICKS} calls
 * after carried bones are seen to go, the Quest Helper keeps the turn, so the key that follows the
 * handover is not walked away from.
 */
public class DemonSlayerExecutor implements StepExecutor {
    static final int HANDOVER_GRACE_TICKS = Ticks.in(9000);

    static final int MAX_FAILED_FETCHES = 3;
    private static final int BANK_TIMEOUT_MS = 3000;

    private final StepExecutor quest;
    private final FarmDropExecutor bones;
    private boolean handing;
    private int grace;
    private boolean farming;
    /** Bones Traiborn took so far, and the bones carried at the last look. */
    private int given;
    private int lastCarried;
    private int failedFetches;
    private boolean fetchMissed;
    private String status = "Not started";

    public DemonSlayerExecutor(StepExecutor quest, FarmDropExecutor bones) {
        this.quest = quest;
        this.bones = bones;
    }

    @Override
    public Result execute(Step step) {
        fetchMissed = false;
        int carried = Rs2Inventory.count(ItemID.BONES);
        boolean needsBones = needsBones();
        if (needsBones && carried < lastCarried) {
            given += lastCarried - carried;
            if (given >= F2pRoute.BONES) {
                grace = HANDOVER_GRACE_TICKS;
            }
        }
        lastCarried = carried;
        if (Rs2Dialogue.isInDialogue() || !needsBones) {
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
        if (given >= F2pRoute.BONES) {
            // All of them and still no key: the count is wrong, so it starts again.
            given = 0;
        }
        int missing = F2pRoute.BONES - given;
        if (handing || carried >= missing || carried > 0 && Rs2Inventory.emptySlotCount() == 0) {
            handing = true;
            return runQuest(step);
        }
        int target = Math.min(missing, carried + Rs2Inventory.emptySlotCount());
        if (target == 0) {
            status = "No room for Traiborn's bones";
            return Result.FAILED;
        }
        if (!farming) {
            quest.stop();
            farming = true;
        }
        int banked = Math.min(target - carried, Rs2Bank.count(ItemID.BONES));
        if (banked > 0 && failedFetches < MAX_FAILED_FETCHES) {
            fetch(banked, carried);
            return Result.WORKING;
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

    /** One bank action; after {@value #MAX_FAILED_FETCHES} misses in a row the bones are farmed instead. */
    private void fetch(int amount, int carried) {
        boolean landed;
        if (!Rs2Bank.isOpen()) {
            status = "Bones for Traiborn: going to the bank";
            landed = Rs2Bank.walkToBankAndUseBank() && Rs2Bank.isOpen();
        } else {
            status = "Bones for Traiborn: " + amount + " out of the bank";
            landed = Rs2Bank.withdrawX(ItemID.BONES, amount)
                    && sleepUntil(() -> Rs2Inventory.count(ItemID.BONES) > carried, BANK_TIMEOUT_MS);
            if (landed) {
                failedFetches = 0;
            }
        }
        if (!landed) {
            failedFetches++;
            fetchMissed = true;
        }
        if (landed && Rs2Inventory.count(ItemID.BONES) > carried || failedFetches >= MAX_FAILED_FETCHES) {
            Rs2Bank.closeBank();
        }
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
        lastCarried = 0;
    }

    @Override
    public boolean busy() {
        return !farming && quest.busy();
    }

    @Override
    public boolean missed() {
        return farming ? fetchMissed || bones.missed() : quest.missed();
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
