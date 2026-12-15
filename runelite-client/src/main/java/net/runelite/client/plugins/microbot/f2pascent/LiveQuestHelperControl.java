package net.runelite.client.plugins.microbot.f2pascent;

import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.plugins.PluginManager;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.questhelper.QuestHelperConfig;
import net.runelite.client.plugins.microbot.questhelper.QuestHelperPlugin;
import net.runelite.client.plugins.microbot.questhelper.questhelpers.QuestHelper;
import net.runelite.client.plugins.microbot.questhelper.questinfo.QuestHelperQuest;
import net.runelite.client.plugins.microbot.questhelper.steps.QuestStep;
import net.runelite.client.plugins.microbot.util.walker.Rs2Walker;

/**
 * Drives the built-in Quest Helper: select the quest and turn "Enable QuestHelper" on to start; turn
 * it off, clear the walk and deselect the quest to stop. "Obtain Missing Items" is set to No: the account
 * plays ironman-like, so the helper's own steps gather what a quest needs (egg, milk, flour) instead
 * of withdrawing or buying it, and its yes/no prompt never blocks an unattended run.
 */
final class LiveQuestHelperControl implements QuestHelperControl {
    static final String TURN_ON = "TurnOn";
    static final String OBTAIN_MISSING_ITEMS = "obtainMissingItems";

    /** Bumped by every stop(); a start still queued from before it then does nothing. */
    private final AtomicLong generation = new AtomicLong();

    @Override
    public Optional<String> selectedQuest() {
        return plugin().map(QuestHelperPlugin::getSelectedQuest).map(helper -> helper.getQuest().getName());
    }

    @Override
    public boolean start(String questName) {
        Optional<QuestHelperPlugin> plugin = plugin();
        PluginManager pluginManager = Microbot.getPluginManager();
        if (plugin.isEmpty() || pluginManager == null || !pluginManager.isActive(plugin.get())
                || QuestHelperQuest.getByName(questName) == null) {
            return false;
        }
        // The config proxy reads the plain (not RS-profile) value, so that is the one to write.
        ConfigManager config = Microbot.getConfigManager();
        config.setConfiguration(QuestHelperConfig.QUEST_HELPER_GROUP, OBTAIN_MISSING_ITEMS,
                QuestHelperConfig.ObtainMissingItemsOption.NO.name());
        // One client-thread task, queued behind stop()'s shutDownQuest: on the client thread
        // startQuestHelper selects at once, so "on" is written only after the new quest is selected.
        long startedIn = generation.get();
        Microbot.getClientThread().invokeLater(() -> {
            if (generation.get() == startedIn && plugin.get().startQuestHelper(questName)) {
                config.setConfiguration(QuestHelperConfig.QUEST_HELPER_GROUP, TURN_ON, "true");
            }
        });
        return true;
    }

    @Override
    public boolean isOn() {
        return Boolean.parseBoolean(Microbot.getConfigManager().getConfiguration(QuestHelperConfig.QUEST_HELPER_GROUP, TURN_ON));
    }

    @Override
    public void stop() {
        generation.incrementAndGet();
        Optional<QuestHelperPlugin> plugin = plugin();
        if (plugin.isEmpty()) {
            return;
        }
        // TurnOn going false makes QuestHelperPlugin interrupt the iteration in flight, which ends
        // a blocking walk; clearing the route covers a walk that is between iterations.
        ConfigManager config = Microbot.getConfigManager();
        config.setConfiguration(QuestHelperConfig.QUEST_HELPER_GROUP, TURN_ON, "false");
        Rs2Walker.clearWalkingRoute("f2pascent: quest part done");
        // Queued behind any start() still waiting, so that start cannot leave the helper on.
        Microbot.getClientThread().invokeLater(() -> {
            plugin.get().getQuestManager().shutDownQuest(true);
            config.setConfiguration(QuestHelperConfig.QUEST_HELPER_GROUP, TURN_ON, "false");
        });
    }

    @Override
    public String activeStepText() {
        return plugin().map(QuestHelperPlugin::getSelectedQuest)
                .map(QuestHelper::getCurrentStep)
                .map(step -> step.getActiveStep() != null ? step.getActiveStep() : step)
                .map(QuestStep::getText)
                .map(text -> String.join(" ", text))
                .orElse("");
    }

    @Override
    public String scriptStatus() {
        String status = Microbot.status;
        return status == null ? "" : status;
    }

    private static Optional<QuestHelperPlugin> plugin() {
        return Optional.ofNullable(Microbot.getPlugin(QuestHelperPlugin.class));
    }
}
