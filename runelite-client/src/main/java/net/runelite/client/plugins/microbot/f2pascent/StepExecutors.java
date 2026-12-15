package net.runelite.client.plugins.microbot.f2pascent;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import net.runelite.api.Quest;
import net.runelite.api.gameval.ItemID;

/** Which executor carries out which route step, by step id. A step without one is shown, not run. */
public final class StepExecutors {
    private StepExecutors() {
    }

    /**
     * New executors each time, so a restarted runner starts with clean attempt counts. Every quest
     * step and quest part whose quest has a built-in Quest Helper runs through it.
     */
    public static Map<String, StepExecutor> create() {
        Map<String, StepExecutor> executors = new HashMap<>();
        executors.put(F2pRoute.BANK_SNAPSHOT, new BankSnapshotExecutor());
        executors.put(F2pRoute.STARTER_KIT, new LoadoutExecutor(F2pRoute.STARTER_LOADOUT));
        executors.put(F2pRoute.BUY_SPADE,
                new ShopBuyExecutor(F2pRoute.LUMBRIDGE_GENERAL_STORE, "Shop keeper", ItemID.SPADE, "spade"));
        for (Step step : F2pRoute.build()) {
            questOf(step).filter(quest -> QuestHelpers.of(quest).isPresent())
                    .ifPresent(quest -> executors.put(step.getId(), new QuestHelperExecutor(quest)));
        }
        return Map.copyOf(executors);
    }

    /** The quest a quest step or quest part is about, read from its done check. */
    static Optional<Quest> questOf(Step step) {
        if (step.getDone() instanceof Requirements.QuestDone) {
            return Optional.of(((Requirements.QuestDone) step.getDone()).getQuest());
        }
        if (step.getDone() instanceof Requirements.QuestStage) {
            return Optional.of(((Requirements.QuestStage) step.getDone()).getQuest());
        }
        return Optional.empty();
    }
}
