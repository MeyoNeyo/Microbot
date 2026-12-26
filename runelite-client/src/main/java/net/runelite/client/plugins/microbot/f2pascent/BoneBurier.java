package net.runelite.client.plugins.microbot.f2pascent;

import static net.runelite.client.plugins.microbot.util.Global.sleepUntil;

import java.util.Set;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import net.runelite.api.Skill;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.util.bank.Rs2Bank;
import net.runelite.client.plugins.microbot.util.dialogues.Rs2Dialogue;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;

/**
 * Buries the bones still carried when the route leaves the melee training, one per call: up to Prayer
 * {@value TrainMeleeExecutor#PRAYER_TARGET} for the level, after that only once Demon Slayer is done, whose
 * Traiborn wants {@value F2pRoute#BONES} ({@link RoomMaker} banks them until then). A prep of the next step rather than the end of the training: the plan moves on the moment
 * the levels are reached, which would cut the burying short. A bone counts once the Prayer
 * experience rises. After {@value #MAX_FAILED_ATTEMPTS} misses in a row the rest stays carried
 * during that step.
 */
@Slf4j
final class BoneBurier implements Prep {
    static final int MAX_FAILED_ATTEMPTS = 3;
    private static final int TIMEOUT_MS = 3000;
    /** The training decides for itself what it buries; Demon Slayer collects bones for Traiborn. */
    private static final Set<String> KEEPS_BONES = Set.of(F2pRoute.MELEE_20, F2pRoute.SAVE_BONES, F2pRoute.MELEE_30, F2pRoute.MELEE_40, F2pRoute.HITPOINTS_40,
            F2pRoute.questId(Quest.DEMON_SLAYER));

    private int failedAttempts;
    private boolean missed;
    private String givenUpFor;

    @Override
    public boolean due(Step step, AccountState account) {
        return !KEEPS_BONES.contains(step.getId()) && !step.getId().equals(givenUpFor)
                && noLongerNeeded(account) && Rs2Inventory.count(ItemID.BONES) > 0 && !Rs2Bank.isOpen() && !Rs2Dialogue.isInDialogue();
    }

    private static boolean noLongerNeeded(AccountState account) {
        Integer prayer = account.getLevels().get(Skill.PRAYER);
        return prayer != null && prayer < TrainMeleeExecutor.PRAYER_TARGET
                || account.getQuests().get(Quest.DEMON_SLAYER) == QuestState.FINISHED;
    }

    /** Also when the next step has to wait: the training is over either way. */
    @Override
    public boolean beforeRequirements() {
        return true;
    }

    @Override
    public boolean missed() {
        return missed;
    }

    @Override
    public String make(Step step, AccountState account) {
        int before = Microbot.getClient().getSkillExperience(Skill.PRAYER);
        missed = !Rs2Inventory.interact(ItemID.BONES, "Bury")
                || !sleepUntil(() -> Microbot.getClient().getSkillExperience(Skill.PRAYER) > before, TIMEOUT_MS);
        log.info(F2paLog.format("bury", "buried", !missed, "left", Rs2Inventory.count(ItemID.BONES)));
        if (!missed) {
            failedAttempts = 0;
            return "Buried a leftover bone";
        }
        if (++failedAttempts >= MAX_FAILED_ATTEMPTS) {
            failedAttempts = 0;
            givenUpFor = step.getId();
        }
        return "Could not bury a leftover bone";
    }
}
