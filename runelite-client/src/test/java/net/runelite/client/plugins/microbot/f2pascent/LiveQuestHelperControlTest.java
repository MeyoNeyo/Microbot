package net.runelite.client.plugins.microbot.f2pascent;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.NpcID;
import net.runelite.api.gameval.ObjectID;
import net.runelite.client.plugins.microbot.api.tileobject.Rs2TileObjectCache;
import net.runelite.client.plugins.microbot.api.tileobject.Rs2TileObjectQueryable;
import net.runelite.client.plugins.microbot.api.tileitem.Rs2TileItemCache;
import net.runelite.client.plugins.microbot.api.tileitem.Rs2TileItemQueryable;
import net.runelite.client.plugins.microbot.api.tileitem.models.Rs2TileItemModel;
import net.runelite.client.plugins.microbot.questhelper.requirements.item.ItemRequirement;
import net.runelite.client.plugins.microbot.questhelper.steps.ItemStep;
import net.runelite.client.plugins.microbot.questhelper.steps.QuestStep;
import net.runelite.client.plugins.microbot.questhelper.steps.choice.DialogChoiceStep;
import net.runelite.client.plugins.microbot.questhelper.steps.choice.DialogChoiceSteps;
import net.runelite.client.plugins.microbot.questhelper.steps.tools.DefinedPoint;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import net.runelite.api.Client;
import net.runelite.api.WorldView;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import net.runelite.api.NPC;
import net.runelite.api.TileObject;
import net.runelite.api.coords.WorldArea;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.plugins.PluginManager;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.api.npc.models.Rs2NpcModel;
import net.runelite.client.plugins.microbot.api.tileobject.models.Rs2TileObjectModel;
import net.runelite.client.plugins.microbot.questhelper.QuestHelperPlugin;
import net.runelite.client.plugins.microbot.questhelper.managers.QuestManager;
import net.runelite.client.plugins.microbot.questhelper.questhelpers.QuestHelper;
import net.runelite.client.plugins.microbot.questhelper.steps.NpcStep;
import net.runelite.client.plugins.microbot.questhelper.steps.ObjectStep;
import net.runelite.client.plugins.microbot.shortestpath.pathfinder.CollisionMap;
import net.runelite.client.plugins.microbot.shortestpath.pathfinder.SplitFlagMap;
import net.runelite.client.plugins.microbot.util.dialogues.Rs2Dialogue;
import net.runelite.client.plugins.microbot.util.player.Rs2Player;
import net.runelite.client.plugins.microbot.util.tile.Rs2Tile;
import net.runelite.client.plugins.microbot.util.walker.Rs2PathApi;
import net.runelite.client.plugins.microbot.util.walker.Rs2Walker;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.MockedConstruction;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

public class LiveQuestHelperControlTest {
    private final ConfigManager config = mock(ConfigManager.class);
    private final QuestHelperPlugin plugin = mock(QuestHelperPlugin.class);
    private final QuestManager questManager = mock(QuestManager.class);
    private final ClientThread clientThread = mock(ClientThread.class);
    private final PluginManager pluginManager = mock(PluginManager.class);
    private final LiveQuestHelperControl control = new LiveQuestHelperControl();
    private MockedStatic<Microbot> microbot;
    private MockedStatic<Rs2Walker> walker;

    @Before
    public void setUp() {
        microbot = Mockito.mockStatic(Microbot.class);
        microbot.when(() -> Microbot.getPlugin(QuestHelperPlugin.class)).thenReturn(plugin);
        microbot.when(Microbot::getConfigManager).thenReturn(config);
        microbot.when(Microbot::getClientThread).thenReturn(clientThread);
        microbot.when(Microbot::getPluginManager).thenReturn(pluginManager);
        when(pluginManager.isActive(plugin)).thenReturn(true);
        when(plugin.getQuestManager()).thenReturn(questManager);
        // Run what is queued for the client thread at once, in the order it was queued.
        Mockito.doAnswer(i -> {
            i.<Runnable>getArgument(0).run();
            return null;
        }).when(clientThread).invokeLater(Mockito.any(Runnable.class));
        walker = Mockito.mockStatic(Rs2Walker.class);
    }

    @After
    public void tearDown() {
        walker.close();
        microbot.close();
    }

    @Test
    public void stopTurnsTheHelperOffAtOnceClearsTheWalkThenDeselects() {
        List<String> calls = new ArrayList<>();
        Mockito.doAnswer(i -> calls.add("TurnOn=" + i.getArgument(2))).when(config)
                .setConfiguration(eq("questhelper"), eq("TurnOn"), anyString());
        walker.when(() -> Rs2Walker.clearWalkingRoute(anyString())).thenAnswer(i -> calls.add("clearWalk"));
        Mockito.doAnswer(i -> calls.add("shutDownQuest")).when(questManager).shutDownQuest(true);

        control.stop();

        assertEquals(List.of("TurnOn=false", "clearWalk", "shutDownQuest", "TurnOn=false"), calls);
    }

    /** Run of 2026-12-24: the fortress' meeting room door asks first, and walking off broke that talk each time. */
    @Test
    public void aDoorThatAsksSomethingIsNotWalkedAwayFrom() {
        WorldPoint here = new WorldPoint(3019, 3515, 0);
        TileObject ladder = mock(TileObject.class);
        when(clientThread.runOnClientThreadOptional(Mockito.any())).thenReturn(Optional.of(ladder));
        try (MockedStatic<Rs2Player> player = Mockito.mockStatic(Rs2Player.class);
                MockedStatic<Rs2Dialogue> dialogue = Mockito.mockStatic(Rs2Dialogue.class);
                MockedStatic<Rs2Tile> tile = Mockito.mockStatic(Rs2Tile.class);
                MockedConstruction<Rs2TileObjectModel> model = Mockito.mockConstruction(Rs2TileObjectModel.class,
                        (mocked, context) -> when(mocked.getWorldArea())
                                .thenReturn(new WorldArea(new WorldPoint(3022, 3518, 0), 1, 1)))) {
            player.when(Rs2Player::getWorldLocation).thenReturn(here);
            tile.when(() -> Rs2Tile.isWalkable(Mockito.any(WorldPoint.class))).thenReturn(true);
            assertTrue(control.walledOffEntry().isPresent());

            dialogue.when(Rs2Dialogue::isInDialogue).thenReturn(true);

            assertFalse(control.walledOffEntry().isPresent());
        }
    }

    /** Run 2026-12-25T00-28-01: the walker refused the blocked tile south of the staircase, three times over. */
    @Test
    public void aWalledOffStaircaseIsEnteredByATileTheWalkerCanWalkTo() {
        WorldPoint here = new WorldPoint(3102, 3159, 0);
        CollisionMap map = new CollisionMap(SplitFlagMap.fromResources());
        TileObject staircase = mock(TileObject.class);
        when(clientThread.runOnClientThreadOptional(Mockito.any())).thenReturn(Optional.of(staircase));
        try (MockedStatic<Rs2Player> player = Mockito.mockStatic(Rs2Player.class);
                MockedStatic<Rs2Dialogue> dialogue = Mockito.mockStatic(Rs2Dialogue.class);
                MockedStatic<Rs2Tile> tile = Mockito.mockStatic(Rs2Tile.class);
                MockedStatic<Rs2PathApi> path = Mockito.mockStatic(Rs2PathApi.class);
                MockedConstruction<Rs2TileObjectModel> model = Mockito.mockConstruction(Rs2TileObjectModel.class,
                        (mocked, context) -> when(mocked.getWorldArea())
                                .thenReturn(new WorldArea(new WorldPoint(3103, 3159, 0), 2, 2)))) {
            player.when(Rs2Player::getWorldLocation).thenReturn(here);
            tile.when(() -> Rs2Tile.isWalkable(Mockito.any(WorldPoint.class))).thenReturn(true);
            // West of the staircase is outside the tower, where the player stands.
            tile.when(() -> Rs2Tile.isTileReachable(Mockito.any(WorldPoint.class)))
                    .thenAnswer(i -> i.<WorldPoint>getArgument(0).getX() <= 3102);
            path.when(() -> Rs2PathApi.hasWalkableTileWithin(Mockito.any(), eq(0))).thenAnswer(i -> {
                WorldPoint t = i.getArgument(0);
                return !map.isBlocked(t.getX(), t.getY(), t.getPlane());
            });

            WorldPoint entry = control.walledOffEntry().orElseThrow();

            assertEquals("the north side, inside the tower", new WorldPoint(3103, 3161, 0), entry);
        }
    }

    /** Run 2026-12-25T00-44-56: two doors in the Wizards' Tower, and each ended the walk that opened it. */
    @Test
    public void aWalkEndedByADoorItOpenedGoesOn() {
        WorldPoint inside = new WorldPoint(3103, 3161, 0);
        walker.when(() -> Rs2Walker.walkTo(inside, 0)).thenReturn(false, false, true);

        assertTrue(control.walkTo(inside));

        walker.when(() -> Rs2Walker.walkTo(inside, 0)).thenReturn(false);
        assertFalse("not for ever", control.walkTo(inside));
    }

    /** Run 2026-12-26: the Guildmaster's menu had new texts, and the helper paused at it until the run failed. */
    @Test
    public void aStepLearnsTheNewTextOfItsOwnOptionOnceAndNoOther() {
        DialogChoiceSteps choices = new DialogChoiceSteps(new DialogChoiceStep(null, "About my quest to kill the dragon..."),
                new DialogChoiceStep(null, "Where can I find the right ship?"));
        QuestStep step = mock(QuestStep.class);
        when(step.getChoices()).thenReturn(choices);
        when(step.addDialogStep(anyString())).thenAnswer(i -> {
            choices.addChoice(new DialogChoiceStep(null, i.<String>getArgument(0)));
            return step;
        });
        QuestHelper helper = mock(QuestHelper.class);
        when(helper.getCurrentStep()).thenReturn(step);
        when(plugin.getSelectedQuest()).thenReturn(helper);

        control.correctActiveStep();
        control.correctActiveStep();

        verify(step, Mockito.times(1)).addDialogStep(anyString());
        verify(step).addDialogStep("What kind of ship do I need?");
        verify(step, Mockito.times(1)).highlightChoice();
    }

    /** Run 2026-12-26T17-45-33: "or kill him" made the helper attack Wormbrain through his bars instead of paying him. */
    @Test
    public void wormbrainIsPaidAndNotAttacked() {
        NpcStep step = new NpcStep(null, NpcID.WORMBRAIN, "Go to Port Sarim Jail. You can either pay Wormbrain there 10,000 coins "
                + "for Lozar's map piece, or kill him with ranged/mage and telegrab it with level 33 magic.");
        QuestHelper helper = mock(QuestHelper.class);
        when(helper.getCurrentStep()).thenReturn(step);
        when(plugin.getSelectedQuest()).thenReturn(helper);

        control.correctActiveStep();

        assertEquals(List.of("Go to Port Sarim Jail. You can either pay Wormbrain there 10,000 coins for Lozar's map piece."),
                step.getText());
    }

    /** Run of 2026-12-26: only "Open" was clicked, on Thalzar's chest and on Melzar's. */
    @Test
    public void anOpenChestIsSearchedUntilItsMapPieceIsCarried() {
        Rs2TileObjectModel chest = mock(Rs2TileObjectModel.class);
        when(chest.click("Search")).thenReturn(true);
        Rs2TileObjectQueryable query = mock(Rs2TileObjectQueryable.class, Mockito.RETURNS_SELF);
        Rs2TileObjectQueryable none = mock(Rs2TileObjectQueryable.class, Mockito.RETURNS_SELF);
        Rs2TileObjectQueryable melzars = mock(Rs2TileObjectQueryable.class, Mockito.RETURNS_SELF);
        Mockito.doReturn(none).when(query).withId(Mockito.anyInt());
        Mockito.doReturn(melzars).when(query).withId(ObjectID.FUNCHESTOPEN);
        Mockito.doReturn(null).when(none).nearestOnClientThread();
        Mockito.doReturn(chest).when(melzars).nearestOnClientThread();
        Rs2TileObjectCache cache = mock(Rs2TileObjectCache.class);
        when(cache.query()).thenReturn(query);
        microbot.when(Microbot::getRs2TileObjectCache).thenReturn(cache);
        when(plugin.getSelectedQuest()).thenReturn(mock(QuestHelper.class));
        try (MockedStatic<Rs2Dialogue> dialogue = Mockito.mockStatic(Rs2Dialogue.class);
                MockedStatic<Rs2Inventory> inventory = Mockito.mockStatic(Rs2Inventory.class)) {
            assertTrue(control.searchOpenChest().isPresent());

            dialogue.when(Rs2Dialogue::isInDialogue).thenReturn(true);
            assertFalse("the chest's text is read first", control.searchOpenChest().isPresent());

            dialogue.when(Rs2Dialogue::isInDialogue).thenReturn(false);
            inventory.when(() -> Rs2Inventory.contains(ItemID.MAPPART1)).thenReturn(true);
            assertFalse("has it", control.searchOpenChest().isPresent());
        }
    }

    /** Run 2026-12-26T18-23-54: the bot stood still before a staircase that has another id now. */
    @Test
    public void lumbridgeCastlesStaircaseIsKnownByItsNewId() {
        ObjectStep step = Mockito.spy(new ObjectStep(null, ObjectID.SPIRALSTAIRS, new WorldPoint(3205, 3208, 0),
                "Talk to Duke Horacio on the first floor of Lumbridge castle."));
        QuestHelper helper = mock(QuestHelper.class);
        when(helper.getCurrentStep()).thenReturn(step);
        when(plugin.getSelectedQuest()).thenReturn(helper);

        control.correctActiveStep();
        control.correctActiveStep();

        verify(step, Mockito.times(1)).addAlternateObjects(ObjectID.SPIRALSTAIRSBOTTOM_3);
    }

    /** Run 2026-12-26T17-54-22: the rats' keys were left on the floor and the helper went on killing rats. */
    @Test
    public void theZombieRatsKeyIsAskedForOnceSoThatItIsPickedUp() {
        NpcStep step = new NpcStep(null, NpcID.DRAGONSLAYER_GIANTRAT_1_KEY, "Kill the marked zombie rat for a key.");
        QuestHelper helper = mock(QuestHelper.class);
        when(helper.getCurrentStep()).thenReturn(step);
        when(plugin.getSelectedQuest()).thenReturn(helper);

        control.correctActiveStep();
        control.correctActiveStep();

        assertEquals(1, step.getRequirements().size());
        assertTrue(((ItemRequirement) step.getRequirements().get(0)).getAllIds().contains(ItemID.REDKEY));
    }

    @Test
    public void startSelectsTheQuestBeforeTurningTheHelperOnWithoutBuying() {
        List<String> calls = new ArrayList<>();
        when(plugin.startQuestHelper("Cook's Assistant")).thenAnswer(i -> calls.add("select"));
        Mockito.doAnswer(i -> calls.add("TurnOn=" + i.getArgument(2))).when(config)
                .setConfiguration(eq("questhelper"), eq("TurnOn"), anyString());

        assertTrue(control.start("Cook's Assistant"));

        verify(config).setConfiguration("questhelper", "obtainMissingItems", "NO");
        assertEquals(List.of("select", "TurnOn=true"), calls);
    }

    @Test
    public void unknownQuestIsRefusedWithoutTouchingTheHelper() {
        assertFalse(control.start("Not A Quest"));

        verify(clientThread, never()).invokeLater(Mockito.any(Runnable.class));
        verify(config, never()).setConfiguration(eq("questhelper"), eq("TurnOn"), anyString());
    }

    private boolean clickLands = true;
    private static final WorldPoint HERE = new WorldPoint(3208, 3220, 0);

    /** The Cook six tiles away, reachable and in sight, the helper walking to him; each argument breaks one of that. */
    private boolean talks(String text, WorldPoint goal, boolean reachable, boolean inSight, boolean busy) {
        WorldPoint cook = HERE.dy(-6);
        NpcStep step = mock(NpcStep.class);
        when(step.getText()).thenReturn(List.of(text));
        when(step.getIconItemID()).thenReturn(-1);
        when(step.getNpcs()).thenReturn(new ArrayList<>(List.of(mock(NPC.class))));
        QuestHelper helper = mock(QuestHelper.class);
        when(helper.getCurrentStep()).thenReturn(step);
        when(plugin.getSelectedQuest()).thenReturn(helper);
        Mockito.doAnswer(i -> Optional.ofNullable(i.<Callable<?>>getArgument(0).call()))
                .when(clientThread).runOnClientThreadOptional(Mockito.any());
        walker.when(Rs2Walker::getCurrentTarget).thenReturn(goal);
        try (MockedStatic<Rs2Player> player = Mockito.mockStatic(Rs2Player.class);
                MockedStatic<Rs2Dialogue> dialogue = Mockito.mockStatic(Rs2Dialogue.class);
                MockedStatic<Rs2Tile> tile = Mockito.mockStatic(Rs2Tile.class);
                MockedConstruction<Rs2NpcModel> npcs = Mockito.mockConstruction(Rs2NpcModel.class, (npc, context) -> {
                    when(npc.getWorldLocation()).thenReturn(cook);
                    when(npc.hasLineOfSight()).thenReturn(inSight);
                    when(npc.click("Talk-to")).thenReturn(clickLands);
                })) {
            player.when(Rs2Player::getWorldLocation).thenReturn(HERE);
            player.when(Rs2Player::isInteracting).thenReturn(busy);
            tile.when(() -> Rs2Tile.isTileReachable(cook)).thenReturn(reachable);
            return control.talkToStepNpc();
        }
    }

    /** Beside the bucket above the palace kitchen; the arguments each break one condition. */
    private Optional<String> takes(QuestStep step, boolean carried, boolean reachable) {
        return atBucket(step, carried, reachable, control::takeStepItem);
    }

    private <T> T atBucket(QuestStep step, boolean carried, boolean reachable, java.util.function.Supplier<T> look) {
        WorldPoint spot = new WorldPoint(3221, 3497, 1);
        QuestHelper helper = mock(QuestHelper.class);
        when(helper.getCurrentStep()).thenReturn(step);
        when(plugin.getSelectedQuest()).thenReturn(helper);
        if (step instanceof ItemStep) {
            ItemRequirement bucket = mock(ItemRequirement.class);
            when(bucket.getAllIds()).thenReturn(List.of(ItemID.BUCKET_EMPTY));
            when(((ItemStep) step).getRequirements()).thenReturn(List.of(bucket));
            when(((ItemStep) step).getDefinedPoint()).thenReturn(DefinedPoint.of(spot));
        }
        Rs2TileItemModel item = mock(Rs2TileItemModel.class);
        when(item.getName()).thenReturn("Bucket");
        when(item.getWorldLocation()).thenReturn(spot);
        when(item.click("Take")).thenReturn(true);
        Rs2TileItemQueryable query = mock(Rs2TileItemQueryable.class, Mockito.RETURNS_SELF);
        Mockito.doReturn(item).when(query).nearestOnClientThread();
        Rs2TileItemCache cache = mock(Rs2TileItemCache.class);
        when(cache.query()).thenReturn(query);
        microbot.when(Microbot::getRs2TileItemCache).thenReturn(cache);
        try (MockedStatic<Rs2Player> player = Mockito.mockStatic(Rs2Player.class);
                MockedStatic<Rs2Dialogue> dialogue = Mockito.mockStatic(Rs2Dialogue.class);
                MockedStatic<Rs2Inventory> inventory = Mockito.mockStatic(Rs2Inventory.class);
                MockedStatic<Rs2Tile> tile = Mockito.mockStatic(Rs2Tile.class)) {
            inventory.when(() -> Rs2Inventory.contains(ItemID.BUCKET_EMPTY)).thenReturn(carried);
            inventory.when(() -> Rs2Inventory.contains(new int[] {ItemID.BUCKET_EMPTY})).thenReturn(carried);
            tile.when(() -> Rs2Tile.isTileReachable(spot)).thenReturn(reachable);
            player.when(Rs2Player::getWorldLocation).thenReturn(spot.dx(-2));
            return look.get();
        }
    }

    private Optional<String> fights(String text, boolean instance, boolean npcThere, boolean walking) {
        NpcStep step = mock(NpcStep.class);
        when(step.getText()).thenReturn(List.of(text));
        when(step.getNpcs()).thenReturn(npcThere ? new ArrayList<>(List.of(mock(NPC.class))) : new ArrayList<>());
        QuestHelper helper = mock(QuestHelper.class);
        when(helper.getCurrentStep()).thenReturn(step);
        when(plugin.getSelectedQuest()).thenReturn(helper);
        Mockito.doAnswer(i -> Optional.ofNullable(i.<Callable<?>>getArgument(0).call()))
                .when(clientThread).runOnClientThreadOptional(Mockito.any());
        Client client = mock(Client.class);
        WorldView view = mock(WorldView.class);
        when(client.getTopLevelWorldView()).thenReturn(view);
        when(view.isInstance()).thenReturn(instance);
        microbot.when(Microbot::getClient).thenReturn(client);
        walker.when(Rs2Walker::getCurrentTarget).thenReturn(walking ? HERE : null);
        try (MockedStatic<Rs2Player> player = Mockito.mockStatic(Rs2Player.class);
                MockedStatic<Rs2Dialogue> dialogue = Mockito.mockStatic(Rs2Dialogue.class);
                MockedConstruction<Rs2NpcModel> npcs = Mockito.mockConstruction(Rs2NpcModel.class,
                        (npc, context) -> when(npc.click("Attack")).thenReturn(true))) {
            return control.fightInInstance();
        }
    }

    /** Run 2026-12-24T21-41-07: the walk went on inside Delrith's stone circle and led out of the fight again. */
    @Test
    public void insideTheFightsOwnAreaTheWalkIsEndedAndTheNpcAttacked() {
        assertEquals(Optional.of("walk ended, attacked"), fights("Kill Delrith.", true, true, true));

        walker.verify(() -> Rs2Walker.clearWalkingRoute(anyString()));
    }

    @Test
    public void theWalkToAFightIsLeftAloneOutsideAnInstanceOrForAnotherStep() {
        assertEquals("still outside", Optional.empty(), fights("Kill Delrith.", false, true, true));
        assertEquals("not a fight", Optional.empty(), fights("Talk to Delrith.", true, true, true));

        walker.verify(() -> Rs2Walker.clearWalkingRoute(anyString()), never());
    }

    /** Run 2026-12-24T21-19-58, seen by the user: the bucket's room has a shut door the helper does not open. */
    @Test
    public void theStepsItemBehindAShutDoorIsWalkedTo() {
        Mockito.doAnswer(i -> Optional.ofNullable(i.<Callable<?>>getArgument(0).call()))
                .when(clientThread).runOnClientThreadOptional(Mockito.any());
        assertEquals(Optional.of(new WorldPoint(3221, 3497, 1)),
                atBucket(mock(ItemStep.class), false, false, control::walledOffEntry));
        assertEquals("in the same room", Optional.empty(),
                atBucket(mock(ItemStep.class), false, true, control::walledOffEntry));
        assertEquals("carried already", Optional.empty(),
                atBucket(mock(ItemStep.class), true, false, control::walledOffEntry));
    }

    @Test
    public void theStepsItemOnTheGroundIsTakenByItsAction() {
        assertEquals(Optional.of("Bucket"), takes(mock(ItemStep.class), false, true));
        assertEquals("carried already", Optional.empty(), takes(mock(ItemStep.class), true, true));
        assertEquals("behind a door", Optional.empty(), takes(mock(ItemStep.class), false, false));
        assertEquals("not an item step", Optional.empty(), takes(mock(NpcStep.class), false, true));
    }

    @Test
    public void theStepsNpcInSightIsTalkedToAndTheWalkToHimEnded() {
        assertTrue(talks("Talk to the Cook.", HERE.dy(-6), true, true, false));

        walker.verify(() -> Rs2Walker.clearWalkingRoute(anyString()));
    }

    /** Else the next tick would end the helper's new walk again, and so on for ever. */
    @Test
    public void anEndedWalkIsReportedEvenWhenTheClickDidNotLand() {
        clickLands = false;

        assertTrue(talks("Talk to the Cook.", HERE.dy(-6), true, true, false));
    }

    @Test
    public void theHelpersWalkIsLeftAloneWhenTalkingFromHereIsNotTheStep() {
        WorldPoint cook = HERE.dy(-6);
        assertFalse("no walk under way", talks("Talk to the Cook.", null, true, true, false));
        assertFalse("walking to something else first", talks("Talk to the Cook.", HERE.dx(60), true, true, false));
        assertFalse("behind a shut door", talks("Talk to the Cook.", cook, false, true, false));
        assertFalse("out of sight", talks("Talk to the Cook.", cook, true, false, false));
        assertFalse("already on the way to someone", talks("Talk to the Cook.", cook, true, true, true));
        assertFalse("not a talk", talks("Kill the Cook.", cook, true, true, false));

        walker.verify(() -> Rs2Walker.clearWalkingRoute(anyString()), never());
    }
}
