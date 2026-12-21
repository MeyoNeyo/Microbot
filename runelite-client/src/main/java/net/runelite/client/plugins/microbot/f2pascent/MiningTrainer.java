package net.runelite.client.plugins.microbot.f2pascent;

import static net.runelite.client.plugins.microbot.util.Global.sleepUntil;

import net.runelite.api.Skill;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import net.runelite.client.plugins.microbot.util.player.Rs2Player;

/**
 * Trains Mining on the tin rocks of the south-east Varrock mine to a level (15 for the iron of
 * Doric's Quest), one game action per call: mine through {@link GatherExecutor}, and when the
 * inventory is full drop the tin, which nothing on the route uses any more. Other ores (Doric's
 * copper) are never dropped. FAILED when the mining part fails or a drop is not seen to land
 * {@value #MAX_FAILED_DROPS} times in a row.
 */
public class MiningTrainer implements StepExecutor {
    static final int MAX_FAILED_DROPS = 3;
    private static final int DROP_TIMEOUT_MS = 3000;

    private final StepExecutor mine;
    private final int level;
    private int failedDrops;
    private String status = "Not started";

    public MiningTrainer(int level) {
        this(new GatherExecutor(F2pRoute.VARROCK_SE_MINE, GatherExecutor.Source.object("Tin rocks", "Mine"),
                ItemID.TIN_ORE, Integer.MAX_VALUE, "tin ore"), level);
    }

    MiningTrainer(StepExecutor mine, int level) {
        this.mine = mine;
        this.level = level;
    }

    @Override
    public Result execute(Step step) {
        int mining = Rs2Player.getRealSkillLevel(Skill.MINING);
        if (mining >= level) {
            status = "Mining " + mining;
            return Result.DONE;
        }
        int tin = Rs2Inventory.count(ItemID.TIN_ORE);
        if (Rs2Inventory.isFull() && tin > 0) {
            if (!Rs2Inventory.dropAll(ItemID.TIN_ORE)
                    || !sleepUntil(() -> Rs2Inventory.count(ItemID.TIN_ORE) < tin, DROP_TIMEOUT_MS)) {
                failedDrops++;
                status = "Could not drop the tin (" + failedDrops + "/" + MAX_FAILED_DROPS + ")";
                return failedDrops < MAX_FAILED_DROPS ? Result.WORKING : Result.FAILED;
            }
            failedDrops = 0;
            status = "Dropped " + tin + " tin ore";
            return Result.WORKING;
        }
        Result mined = mine.execute(step);
        status = "Mining " + mining + "/" + level + ": " + mine.status();
        return mined == Result.FAILED ? Result.FAILED : Result.WORKING;
    }

    @Override
    public void stop() {
        mine.stop();
    }

    @Override
    public String status() {
        return status;
    }
}
