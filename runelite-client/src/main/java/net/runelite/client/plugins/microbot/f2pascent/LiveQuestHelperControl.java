package net.runelite.client.plugins.microbot.f2pascent;

import java.util.Optional;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.plugins.PluginManager;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.questhelper.QuestHelperConfig;
import net.runelite.client.plugins.microbot.questhelper.QuestHelperPlugin;
import net.runelite.client.plugins.microbot.questhelper.questhelpers.QuestHelper;
import net.runelite.client.plugins.microbot.questhelper.steps.QuestStep;

/**
 * Drives the built-in Quest Helper the way its agent-server handler does: select the quest, turn
 * "Enable QuestHelper" on, and deselect it to stop. "Obtain Missing Items" is set to No: the account
 * plays ironman-like, so the helper's own steps gather what a quest needs (egg, milk, flour) instead
 * of withdrawing or buying it, and its yes/no prompt never blocks an unattended run.
 */
final class LiveQuestHelperControl implements QuestHelperControl {
    static final String TURN_ON = "TurnOn";
    static final String OBTAIN_MISSING_ITEMS = "obtainMissingItems";

    @Override
    public Optional<String> selectedQuest() {
        return plugin().map(QuestHelperPlugin::getSelectedQuest).map(helper -> helper.getQuest().getName());
    }

    @Override
    public boolean run(String questName) {
        Optional<QuestHelperPlugin> plugin = plugin();
        PluginManager pluginManager = Microbot.getPluginManager();
        if (plugin.isEmpty() || pluginManager == null || !pluginManager.isActive(plugin.get())) {
            return false;
        }
        ConfigManager config = Microbot.getConfigManager();
        // The config proxy reads the plain (not RS-profile) value, so that is the one to write.
        config.setConfiguration(QuestHelperConfig.QUEST_HELPER_GROUP, OBTAIN_MISSING_ITEMS,
                QuestHelperConfig.ObtainMissingItemsOption.NO.name());
        config.setConfiguration(QuestHelperConfig.QUEST_HELPER_GROUP, TURN_ON, "true");
        if (selectedQuest().filter(questName::equals).isPresent()) {
            return true;
        }
        return plugin.get().startQuestHelper(questName);
    }

    @Override
    public void stop() {
        // shutDownQuest touches the client; invoke queues it without blocking the caller.
        plugin().ifPresent(p -> Microbot.getClientThread().invoke(() -> p.getQuestManager().shutDownQuest(true)));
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
