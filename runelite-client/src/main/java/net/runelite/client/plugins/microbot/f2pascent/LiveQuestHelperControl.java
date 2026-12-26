package net.runelite.client.plugins.microbot.f2pascent;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import net.runelite.api.TileObject;
import net.runelite.api.coords.WorldArea;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.ObjectID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.plugins.microbot.api.npc.models.Rs2NpcModel;
import net.runelite.client.plugins.microbot.api.tileobject.models.Rs2TileObjectModel;
import net.runelite.client.plugins.microbot.api.tileitem.models.Rs2TileItemModel;
import net.runelite.client.plugins.microbot.questhelper.requirements.Requirement;
import net.runelite.client.plugins.microbot.questhelper.requirements.item.ItemRequirement;
import net.runelite.client.plugins.microbot.questhelper.steps.ItemStep;
import net.runelite.client.plugins.microbot.questhelper.steps.NpcStep;
import net.runelite.client.plugins.microbot.questhelper.steps.ObjectStep;
import net.runelite.client.plugins.microbot.util.dialogues.Rs2Dialogue;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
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
import net.runelite.client.plugins.microbot.questhelper.steps.choice.WidgetChoiceStep;
import net.runelite.client.plugins.microbot.util.walker.Rs2PathApi;
import net.runelite.client.plugins.microbot.util.walker.Rs2Walker;

/**
 * Drives the built-in Quest Helper: select the quest and turn "Enable QuestHelper" on to start; turn
 * it off, clear the walk and deselect the quest to stop. "Obtain Missing Items" is set to No: the account
 * plays ironman-like, so the helper's own steps gather what a quest needs (egg, milk, flour) instead
 * of withdrawing or buying it, and its yes/no prompt never blocks an unattended run.
 */
final class LiveQuestHelperControl implements QuestHelperControl {
    /**
     * The helper calls its walk done within 3 tiles of a tile beside the object, walls or not, and then
     * stands still for good (run of 2026-12-24: a ladder 3 tiles off in the Black Knights' Fortress).
     */
    static final int WALLED_OFF_RANGE = 4;
    /** Each door on the way can end one. */
    private static final int MAX_WALKS = 4;
    static final String TALK = "Talk-to";
    static final String TAKE = "Take";
    static final String ATTACK = "Attack";
    static final String SEARCH = "Search";
    /** Chests that shut again by themselves, once open, by what is in them: Thalzar's and Melzar's map pieces. */
    private static final Map<Integer, Integer> QUEST_CHESTS = Map.of(
            ObjectID.ORACLECHESTOPEN, ItemID.MAPPART3, ObjectID.FUNCHESTOPEN, ItemID.MAPPART1);
    /** Inside the chest's own room. */
    private static final int CHEST_RADIUS = 4;
    /** How far from the step's spot its item may lie, as in the helper's own pickup. */
    private static final int ITEM_RADIUS = 10;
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
        return activeStep()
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
        // A door can ask something first; walking off breaks that talk, and the helper knows the answer
        // (run of 2026-12-24: the meeting room in the Black Knights' Fortress).
        if (here == null || Rs2Player.isMoving() || Rs2Dialogue.isInDialogue()) {
            return Optional.empty();
        }
        Optional<WorldPoint> item = walledOffItem(here);
        if (item.isPresent()) {
            return item;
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
                // The walker refuses a tile its own map calls blocked, whatever the scene says (run
                // 2026-12-25T00-28-01: the tile south of the Wizards' Tower staircase).
                .filter(tile -> Rs2PathApi.hasWalkableTileWithin(tile, 0))
                .filter(tile -> !Rs2Tile.isTileReachable(tile))
                .min(Comparator.comparingInt(here::distanceTo));
    }

    @Override
    public List<String> menuOptions() {
        return Rs2Dialogue.getDialogueOptions().stream().map(Widget::getText).collect(Collectors.toList());
    }

    @Override
    public String menuQuestion() {
        String question = Rs2Dialogue.getQuestion();
        return question == null ? "" : question;
    }

    @Override
    public boolean pickOption(String option) {
        return Rs2Dialogue.clickOption(option, true);
    }

    @Override
    public boolean walkTo(WorldPoint tile) {
        // A door on the way that the walker walks up to clears its target, which ends the walk half way.
        for (int walk = 0; walk < MAX_WALKS && !Thread.currentThread().isInterrupted(); walk++) {
            if (Rs2Walker.walkTo(tile, 0)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean talkToStepNpc() {
        WorldPoint here = Rs2Player.getWorldLocation();
        WorldPoint goal = Rs2Walker.getCurrentTarget();
        if (here == null || goal == null || Rs2Player.isInteracting() || Rs2Dialogue.isInDialogue()) {
            return false;
        }
        Optional<Rs2NpcModel> npc = Microbot.getClientThread().runOnClientThreadOptional(() -> stepNpcNear(here, goal));
        if (npc.isEmpty() || !Rs2Tile.isTileReachable(npc.get().getWorldLocation()) || !npc.get().hasLineOfSight()) {
            return false;
        }
        Rs2Walker.clearWalkingRoute("f2pascent: quest NPC in sight");
        // Also true when the click misses: the walk was ended, so the caller must leave the helper be.
        npc.get().click(TALK);
        return true;
    }

    /**
     * The helper's walk to a fight goes on once the player is inside the arena, and its next click there
     * leads out over the edge, which leaves the fight (run of 2026-12-24T21-41-07: in and out of Delrith's
     * stone circle for minutes).
     */
    @Override
    public Optional<String> fightInInstance() {
        QuestStep step = activeStep().orElse(null);
        if (!(step instanceof NpcStep)
                || step.getText().stream().noneMatch(text -> text.toLowerCase(Locale.ROOT).startsWith("kill "))) {
            return Optional.empty();
        }
        boolean inside = Microbot.getClientThread().runOnClientThreadOptional(
                () -> Microbot.getClient().getTopLevelWorldView().isInstance()).orElse(false);
        if (!inside || Rs2Dialogue.isInDialogue() || BrutusDodger.isDodging()) {
            return Optional.empty();
        }
        boolean walked = Rs2Walker.getCurrentTarget() != null;
        if (walked) {
            Rs2Walker.clearWalkingRoute("f2pascent: inside the fight's own area");
        }
        Optional<Rs2NpcModel> npc = Microbot.getClientThread().runOnClientThreadOptional(
                () -> new ArrayList<>(((NpcStep) step).getNpcs()).stream().findFirst().map(Rs2NpcModel::new).orElse(null));
        boolean attacked = npc.isPresent() && !Rs2Player.isInteracting() && npc.get().click(ATTACK);
        if (!walked && !attacked) {
            return Optional.empty();
        }
        return Optional.of((walked ? "walk ended" : "no walk") + ", "
                + (attacked ? "attacked" : npc.isPresent() ? "npc there" : "no npc"));
    }

    /** The helper clicks a ground item without naming an action, which depends on a list it may fail to read. */
    @Override
    public Optional<String> takeStepItem() {
        if (Rs2Player.isMoving() || Rs2Dialogue.isInDialogue()) {
            return Optional.empty();
        }
        return stepItem()
                .filter(item -> Rs2Tile.isTileReachable(item.getWorldLocation()) && item.click(TAKE))
                .map(Rs2TileItemModel::getName);
    }

    @Override
    public Optional<String> searchOpenChest() {
        if (Rs2Dialogue.isInDialogue() || Rs2Inventory.contains(ItemID.DRAGONMAP)) {
            return Optional.empty();
        }
        return QUEST_CHESTS.entrySet().stream()
                .filter(chest -> !Rs2Inventory.contains(chest.getValue()))
                .filter(chest -> {
                    Rs2TileObjectModel open = Microbot.getRs2TileObjectCache().query()
                            .withId(chest.getKey()).within(CHEST_RADIUS).nearestOnClientThread();
                    return open != null && open.click(SEARCH);
                })
                .findFirst()
                .map(chest -> "map piece " + chest.getValue());
    }

    /** The nearest item on the ground that the active step asks for and the player lacks. */
    private static Optional<Rs2TileItemModel> stepItem() {
        QuestStep step = activeStep().orElse(null);
        if (!(step instanceof ItemStep) || ((ItemStep) step).getDefinedPoint() == null) {
            return Optional.empty();
        }
        WorldPoint spot = ((ItemStep) step).getDefinedPoint().getWorldPoint();
        for (Requirement requirement : ((ItemStep) step).getRequirements()) {
            if (!(requirement instanceof ItemRequirement)) {
                continue;
            }
            int[] ids = ((ItemRequirement) requirement).getAllIds().stream().mapToInt(i -> i).toArray();
            if (Rs2Inventory.contains(ids)) {
                continue;
            }
            Rs2TileItemModel item = Microbot.getRs2TileItemCache().query()
                    .withIds(ids)
                    .within(spot, ITEM_RADIUS)
                    .where(Rs2TileItemModel::isLootAble)
                    .nearestOnClientThread();
            if (item != null) {
                return Optional.of(item);
            }
        }
        return Optional.empty();
    }

    /** The step's item when it lies near but behind a shut door: the helper clicks it through the wall for ever. */
    private static Optional<WorldPoint> walledOffItem(WorldPoint here) {
        return stepItem().map(Rs2TileItemModel::getWorldLocation)
                .filter(at -> at.getPlane() == here.getPlane() && at.distanceTo(here) <= ITEM_RADIUS)
                .filter(at -> !Rs2Tile.isTileReachable(at));
    }

    /**
     * The NPC the active step talks to, when it is close and the walk under way goes to it (not to
     * an item the step needs first); on the client thread. Steps that use an item on the NPC, or
     * pick from several, are left to the helper.
     */
    private static Rs2NpcModel stepNpcNear(WorldPoint here, WorldPoint goal) {
        QuestStep step = activeStep().orElse(null);
        if (!(step instanceof NpcStep) || ((NpcStep) step).isAllowMultipleHighlights() || step.getIconItemID() != -1
                || step.getText().stream().noneMatch(text -> text.toLowerCase(Locale.ROOT).contains("talk to"))) {
            return null;
        }
        return new ArrayList<>(((NpcStep) step).getNpcs()).stream()
                .findFirst()
                .map(Rs2NpcModel::new)
                .filter(npc -> npc.getWorldLocation().getPlane() == here.getPlane())
                .filter(npc -> npc.getWorldLocation().distanceTo(here) <= Reach.CLICK_DISTANCE)
                .filter(npc -> npc.getWorldLocation().distanceTo(goal) <= Reach.CLICK_DISTANCE)
                .orElse(null);
    }

    /** The active object step's nearest object within {@value #WALLED_OFF_RANGE} tiles; on the client thread. */
    private static TileObject stepObjectNear(WorldPoint here) {
        QuestStep step = activeStep().orElse(null);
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

    /** The object step last looked at, so that its new id is added once; only used on the client thread. */
    private QuestStep renumberedStep;

    /** On the client thread, which goes through the same list when a menu opens. */
    @Override
    public void correctActiveStep() {
        Microbot.getClientThread().invokeLater(() -> activeStep().ifPresent(step -> {
            List<String> text = step.getText();
            if (text != null && !QuestAnswers.withoutMisleading(text).equals(text)) {
                step.setText(new ArrayList<>(QuestAnswers.withoutMisleading(text)));
            }
            if (text != null && step instanceof NpcStep && ((NpcStep) step).getRequirements().isEmpty()) {
                QuestAnswers.forgottenDrop(text)
                        .ifPresent(id -> ((NpcStep) step).addRequirement(new ItemRequirement("Key", id)));
            }
            if (step instanceof ObjectStep && step != renumberedStep) {
                renumberedStep = step;
                QuestAnswers.renumberedObject(((ObjectStep) step).getDefinedPoint().getWorldPoint())
                        .ifPresent(id -> ((ObjectStep) step).addAlternateObjects(id));
            }
            List<String> reworded = QuestAnswers.reworded(step.getChoices().getChoices().stream()
                    .map(WidgetChoiceStep::getChoice).filter(Objects::nonNull).collect(Collectors.toList()));
            if (!reworded.isEmpty()) {
                reworded.forEach(step::addDialogStep);
                // The menu may be open already, and is only looked at as it opens.
                step.highlightChoice();
            }
        }));
    }

    private static Optional<QuestStep> activeStep() {
        return plugin().map(QuestHelperPlugin::getSelectedQuest)
                .map(QuestHelper::getCurrentStep)
                .map(step -> step.getActiveStep() != null ? step.getActiveStep() : step);
    }

    private static Optional<QuestHelperPlugin> plugin() {
        return Optional.ofNullable(Microbot.getPlugin(QuestHelperPlugin.class));
    }
}
