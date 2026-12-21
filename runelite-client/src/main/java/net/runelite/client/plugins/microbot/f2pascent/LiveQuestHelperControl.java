package net.runelite.client.plugins.microbot.f2pascent;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import net.runelite.api.TileObject;
import net.runelite.api.coords.WorldArea;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.plugins.microbot.api.tileobject.models.Rs2TileObjectModel;
import net.runelite.client.plugins.microbot.questhelper.steps.ObjectStep;
import net.runelite.client.plugins.microbot.util.player.Rs2Player;
import net.runelite.client.plugins.microbot.util.tile.Rs2Tile;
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
    /** Only an object this close counts: farther off, the helper's own walk is still under way. */
    static final int WALLED_OFF_RANGE = 2;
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

    @Override
    public Optional<WorldPoint> walledOffEntry() {
        WorldPoint here = Rs2Player.getWorldLocation();
        if (here == null) {
            return Optional.empty();
        }
        Optional<TileObject> object = Microbot.getClientThread().runOnClientThreadOptional(() -> stepObjectNear(here));
        // Rs2Tile.isTileObjectReachable reads the wall edge between a reachable tile and the object;
        // Rs2TileObjectModel.isReachable() does not, and answers "reachable" across a wall.
        if (object.isEmpty() || Rs2Tile.isTileObjectReachable(object.get())) {
            return Optional.empty();
        }
        WorldArea area = new Rs2TileObjectModel(object.get()).getWorldArea();
        if (area == null) {
            return Optional.empty();
        }
        // A tile beside the object that the player cannot walk to now lies on the object's side of
        // the wall or door; the full walker opens the way to it.
        return besideArea(area).stream()
                .filter(Rs2Tile::isWalkable)
                .filter(tile -> !Rs2Tile.isTileReachable(tile))
                .min(Comparator.comparingInt(here::distanceTo));
    }

    @Override
    public boolean walkTo(WorldPoint tile) {
        return Rs2Walker.walkTo(tile, 0);
    }

    /** The active object step's nearest object within {@value #WALLED_OFF_RANGE} tiles; on the client thread. */
    private static TileObject stepObjectNear(WorldPoint here) {
        QuestStep step = plugin().map(QuestHelperPlugin::getSelectedQuest)
                .map(QuestHelper::getCurrentStep)
                .map(current -> current.getActiveStep() != null ? current.getActiveStep() : current)
                .orElse(null);
        if (!(step instanceof ObjectStep)) {
            return null;
        }
        return new ArrayList<>(((ObjectStep) step).getObjects()).stream()
                .filter(o -> o.getWorldLocation().getPlane() == here.getPlane())
                .filter(o -> o.getWorldLocation().distanceTo(here) <= WALLED_OFF_RANGE)
                .min(Comparator.comparingInt(o -> o.getWorldLocation().distanceTo(here)))
                .orElse(null);
    }

    /** The tiles sharing an edge with the area (no corners), outside it. */
    static List<WorldPoint> besideArea(WorldArea area) {
        List<WorldPoint> tiles = new ArrayList<>();
        int minX = area.getX();
        int minY = area.getY();
        int maxX = minX + area.getWidth() - 1;
        int maxY = minY + area.getHeight() - 1;
        for (int x = minX; x <= maxX; x++) {
            tiles.add(new WorldPoint(x, minY - 1, area.getPlane()));
            tiles.add(new WorldPoint(x, maxY + 1, area.getPlane()));
        }
        for (int y = minY; y <= maxY; y++) {
            tiles.add(new WorldPoint(minX - 1, y, area.getPlane()));
            tiles.add(new WorldPoint(maxX + 1, y, area.getPlane()));
        }
        return tiles;
    }

    private static Optional<QuestHelperPlugin> plugin() {
        return Optional.ofNullable(Microbot.getPlugin(QuestHelperPlugin.class));
    }
}
