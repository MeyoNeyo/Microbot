package net.runelite.client.plugins.microbot.f2pascent;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.when;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.api.npc.Rs2NpcCache;
import net.runelite.client.plugins.microbot.api.npc.Rs2NpcQueryable;
import net.runelite.client.plugins.microbot.util.Global;
import net.runelite.client.plugins.microbot.util.bank.Rs2Bank;
import net.runelite.client.plugins.microbot.util.dialogues.Rs2Dialogue;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import net.runelite.client.plugins.microbot.util.player.Rs2Player;
import net.runelite.client.plugins.microbot.util.walker.Rs2Walker;
import net.runelite.client.plugins.microbot.util.walker.WalkerState;
import net.runelite.client.plugins.microbot.util.widget.Rs2Widget;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

public class TalkBuyExecutorTest {
    private static final String ALE = "A glass of your finest ale please.";
    private final Step step = new Step(F2pRoute.BUY_BEERS, "Buy 3 beers", Step.Kind.GATHER,
            Requirements.itemOwned(ItemID.BEER, 3, "Beer"), List.of());
    private final Rs2NpcCache cache = mock(Rs2NpcCache.class);
    private final Rs2NpcQueryable query = mock(Rs2NpcQueryable.class, RETURNS_SELF);

    private int beers;
    private int onions;
    private int bankOnions = 10;
    private boolean inDialogue;
    private boolean menu;
    private boolean bankOpen;
    /** Whether picking the ale option hands over a beer (false: out of coins). */
    private boolean sells = true;
    private MockedStatic<Microbot> microbot;
    private MockedStatic<Rs2Inventory> inventory;
    private MockedStatic<Rs2Dialogue> dialogue;
    private MockedStatic<Rs2Player> player;
    private MockedStatic<Rs2Walker> walker;
    private MockedStatic<Rs2Bank> bank;
    private MockedStatic<Global> global;
    private MockedStatic<Rs2Widget> widget;
    private boolean makeOpen;

    @Before
    public void setUp() {
        when(cache.query()).thenReturn(query);
        when(query.interact(anyString())).thenAnswer(i -> {
            inDialogue = true;
            menu = true;
            return true;
        });
        microbot = Mockito.mockStatic(Microbot.class);
        microbot.when(Microbot::getRs2NpcCache).thenReturn(cache);
        inventory = Mockito.mockStatic(Rs2Inventory.class);
        inventory.when(() -> Rs2Inventory.itemQuantity(ItemID.BEER)).thenAnswer(i -> beers);
        inventory.when(() -> Rs2Inventory.itemQuantity(ItemID.YELLOWDYE)).thenAnswer(i -> beers);
        inventory.when(() -> Rs2Inventory.itemQuantity(ItemID.ONION)).thenAnswer(i -> onions);
        dialogue = Mockito.mockStatic(Rs2Dialogue.class);
        dialogue.when(Rs2Dialogue::isInDialogue).thenAnswer(i -> inDialogue);
        dialogue.when(Rs2Dialogue::hasSelectAnOption).thenAnswer(i -> inDialogue && menu);
        dialogue.when(Rs2Dialogue::hasContinue).thenAnswer(i -> inDialogue && !menu);
        dialogue.when(() -> Rs2Dialogue.clickOption(any(String[].class))).thenAnswer(i -> {
            boolean wanted = List.of(i.getArguments()).contains(ALE)
                    || List.of(i.getArguments()).contains("Okay, make me some yellow dye please.");
            if (wanted) {
                menu = false;
                if (sells) {
                    beers++;
                    onions -= 2;
                }
            }
            return wanted;
        });
        dialogue.when(Rs2Dialogue::clickContinue).thenAnswer(i -> {
            inDialogue = false;
            return null;
        });
        player = Mockito.mockStatic(Rs2Player.class);
        player.when(Rs2Player::getWorldLocation).thenReturn(F2pRoute.BLUE_MOON_INN);
        walker = Mockito.mockStatic(Rs2Walker.class);
        walker.when(() -> Rs2Walker.walkStep(any(WorldPoint.class), anyInt())).thenReturn(WalkerState.ARRIVED);
        bank = Mockito.mockStatic(Rs2Bank.class);
        bank.when(Rs2Bank::isOpen).thenAnswer(i -> bankOpen);
        bank.when(Rs2Bank::walkToBankAndUseBank).thenAnswer(i -> bankOpen = true);
        bank.when(Rs2Bank::closeBank).thenAnswer(i -> {
            bankOpen = false;
            return true;
        });
        bank.when(() -> Rs2Bank.count(ItemID.ONION)).thenAnswer(i -> bankOnions);
        bank.when(() -> Rs2Bank.withdrawX(eqInt(ItemID.ONION), anyInt())).thenAnswer(i -> {
            int amount = i.getArgument(1);
            onions += amount;
            bankOnions -= amount;
            return true;
        });
        widget = Mockito.mockStatic(Rs2Widget.class);
        widget.when(Rs2Widget::isProductionWidgetOpen).thenAnswer(i -> makeOpen);
        global = Mockito.mockStatic(Global.class);
        global.when(() -> Global.sleepUntil(any(BooleanSupplier.class), anyInt()))
                .thenAnswer(i -> i.<BooleanSupplier>getArgument(0).getAsBoolean());
    }

    private static int eqInt(int value) {
        return org.mockito.ArgumentMatchers.eq(value);
    }

    @After
    public void tearDown() {
        global.close();
        widget.close();
        bank.close();
        walker.close();
        player.close();
        dialogue.close();
        inventory.close();
        microbot.close();
    }

    private StepExecutor.Result run(TalkBuyExecutor executor, int maxTicks) {
        StepExecutor.Result result = StepExecutor.Result.WORKING;
        for (int tick = 0; tick < maxTicks && result == StepExecutor.Result.WORKING; tick++) {
            result = executor.execute(step);
        }
        return result;
    }

    private TalkBuyExecutor bartender() {
        return new TalkBuyExecutor(F2pRoute.BLUE_MOON_INN, "Bartender", List.of(ALE), ItemID.BEER, 3, "beer");
    }

    @Test
    public void talksAndPicksTheAleOptionUntilThreeBeersAreCarried() {
        assertEquals(StepExecutor.Result.DONE, run(bartender(), 50));

        assertEquals(3, beers);
    }

    @Test
    public void talksThatGiveNoBeerEndTheStepAsFailed() {
        sells = false;

        assertEquals(StepExecutor.Result.FAILED, run(bartender(), 50));

        assertEquals(0, beers);
    }

    @Test
    public void aMenuWithoutTheWantedOptionIsAFailedAttemptNotAClick() {
        TalkBuyExecutor executor = new TalkBuyExecutor(F2pRoute.BLUE_MOON_INN, "Bartender",
                List.of("Something else"), ItemID.BEER, 3, "beer");

        assertEquals(StepExecutor.Result.FAILED, run(executor, 50));
    }

    /** Run 2026-12-24: the skill menu of a lamp rubbed in Falador used up the three tries at Aggie. */
    @Test
    public void aMenuOpenFarFromTheNpcIsNotTakenForTheTalk() {
        player.when(Rs2Player::getWorldLocation).thenReturn(new WorldPoint(2960, 3338, 0));
        walker.when(() -> Rs2Walker.walkStep(any(WorldPoint.class), anyInt())).thenReturn(WalkerState.MOVING);
        inDialogue = true;
        menu = true;

        assertEquals(StepExecutor.Result.WORKING, run(bartender(), 10));

        dialogue.verify(() -> Rs2Dialogue.clickOption(any(String[].class)), never());
        walker.verify(() -> Rs2Walker.walkStep(any(WorldPoint.class), anyInt()), Mockito.atLeastOnce());
    }

    @Test
    public void walksFirstWhenFarFromTheNpc() {
        player.when(Rs2Player::getWorldLocation).thenReturn(new WorldPoint(3100, 3250, 0));
        walker.when(() -> Rs2Walker.walkStep(any(WorldPoint.class), anyInt())).thenReturn(WalkerState.MOVING);

        assertEquals(StepExecutor.Result.WORKING, bartender().execute(step));

        Mockito.verify(query, never()).interact(anyString());
    }

    @Test
    public void takesTheIngredientsForEveryDyeStillToMakeOutOfTheBankFirst() {
        TalkBuyExecutor aggie = new TalkBuyExecutor(F2pRoute.AGGIE, "Aggie",
                List.of("Okay, make me some yellow dye please."), ItemID.YELLOWDYE, 2, "yellow dye",
                Map.of(ItemID.ONION, 2));

        assertEquals(StepExecutor.Result.DONE, run(aggie, 50));

        assertEquals(2, beers);
        assertEquals(6, bankOnions);
        bank.verify(() -> Rs2Bank.withdrawX(ItemID.ONION, 4));
    }

    /** Run 2026-12-24T20-47-59: two woad leaves in one stack counted as one, and the bank had no other. */
    @Test
    public void aStackOfIngredientsCountsByItsQuantity() {
        bankOnions = 0;
        onions = 2;
        inventory.when(() -> Rs2Inventory.count(ItemID.ONION)).thenReturn(1);
        TalkBuyExecutor aggie = new TalkBuyExecutor(F2pRoute.AGGIE, "Aggie",
                List.of("Okay, make me some yellow dye please."), ItemID.YELLOWDYE, 1, "yellow dye",
                Map.of(ItemID.ONION, 2));

        assertEquals(StepExecutor.Result.DONE, run(aggie, 50));

        bank.verify(Rs2Bank::walkToBankAndUseBank, never());
    }

    @Test
    public void tooFewIngredientsInTheBankFailAtOnce() {
        bankOnions = 1;
        TalkBuyExecutor aggie = new TalkBuyExecutor(F2pRoute.AGGIE, "Aggie",
                List.of("Okay, make me some yellow dye please."), ItemID.YELLOWDYE, 2, "yellow dye",
                Map.of(ItemID.ONION, 2));

        assertEquals(StepExecutor.Result.FAILED, run(aggie, 3));
    }

    /** Matches as {@link Rs2Dialogue#clickOption(String...)} does: the first option holding a wanted text. */
    private void aggieAnswers(String colour, String opening, Runnable colourChosen) {
        String[][] pages = {
            {"Cool, do you turn people into frogs?", opening, "You mad old witch, you can't help me."},
            {"What do you need to make red dye?", "What do you need to make yellow dye?",
                "What do you need to make blue dye?"},
            {"I can do without dye at that price.", "Okay, make me some " + colour + " dye please."}};
        String[] right = {opening, "What do you need to make " + colour + " dye?",
            "Okay, make me some " + colour + " dye please."};
        AtomicInteger page = new AtomicInteger();
        dialogue.when(() -> Rs2Dialogue.clickOption(any(String[].class))).thenAnswer(i -> {
            Optional<String> hit = Arrays.stream(pages[page.get()]).filter(shown -> Arrays.stream(i.getArguments())
                    .anyMatch(wanted -> shown.toLowerCase().contains(((String) wanted).toLowerCase()))).findFirst();
            if (hit.isEmpty()) {
                return false;
            }
            assertEquals(right[page.get()], hit.get());
            if (page.get() == 1 && colourChosen != null) {
                page.set(0);
                inDialogue = false;
                colourChosen.run();
            } else if (page.incrementAndGet() == pages.length) {
                page.set(0);
                menu = false;
                beers++;
                onions -= 2;
            }
            return true;
        });
    }

    private StepExecutor aggie(String stepId) {
        player.when(Rs2Player::getWorldLocation).thenReturn(F2pRoute.AGGIE);
        return StepExecutors.create().get(stepId);
    }

    private StepExecutor.Result runDye(StepExecutor executor) {
        StepExecutor.Result result = StepExecutor.Result.WORKING;
        for (int tick = 0; tick < 50 && result == StepExecutor.Result.WORKING; tick++) {
            result = executor.execute(step);
        }
        return result;
    }

    /** Run 2026-12-22: no option of Aggie's first menu matched and the route ended there. */
    @Test
    public void aggieMakesTheYellowDyesHoweverTheOpeningOptionIsWritten() {
        for (String opening : List.of("Can you make dyes for me, please?", "Can you make dyes for me please?",
                "What could you make for me?")) {
            beers = 0;
            onions = 4;
            aggieAnswers("yellow", opening, null);

            assertEquals(opening, StepExecutor.Result.DONE, runDye(aggie(F2pRoute.MAKE_YELLOW_DYE)));

            assertEquals(2, beers);
        }
    }

    @Test
    public void redAndBlueDyeFollowTheirOwnColour() {
        inventory.when(() -> Rs2Inventory.itemQuantity(ItemID.REDBERRIES)).thenReturn(3);
        inventory.when(() -> Rs2Inventory.itemQuantity(ItemID.WOADLEAF)).thenReturn(2);
        inventory.when(() -> Rs2Inventory.itemQuantity(ItemID.REDDYE)).thenAnswer(i -> beers);
        inventory.when(() -> Rs2Inventory.itemQuantity(ItemID.BLUEDYE)).thenAnswer(i -> beers);

        aggieAnswers("red", "Can you make dyes for me, please?", null);
        assertEquals(StepExecutor.Result.DONE, runDye(aggie(F2pRoute.MAKE_RED_DYE)));

        beers = 0;
        aggieAnswers("blue", "Can you make dyes for me, please?", null);
        assertEquals(StepExecutor.Result.DONE, runDye(aggie(F2pRoute.MAKE_BLUE_DYE)));
    }

    @Test
    public void aMakeInterfaceDuringTheTalkIsAnsweredWithTheDye() {
        onions = 4;
        aggieAnswers("yellow", "Can you make dyes for me, please?", () -> makeOpen = true);
        widget.when(() -> Rs2Widget.handleProcessingInterface("yellow dye")).thenAnswer(i -> {
            makeOpen = false;
            beers++;
            onions -= 2;
            return true;
        });

        assertEquals(StepExecutor.Result.DONE, runDye(aggie(F2pRoute.MAKE_YELLOW_DYE)));

        assertEquals(2, beers);
        // Only for the last one: with two to go, "All" is what is wanted.
        widget.verify(() -> Rs2Widget.enableQuantityOption("1"));
    }

    @Test
    public void aMakeInterfaceThatGivesNothingEndsTheStepAsFailed() {
        onions = 4;
        aggieAnswers("yellow", "Can you make dyes for me, please?", () -> makeOpen = true);

        assertEquals(StepExecutor.Result.FAILED, runDye(aggie(F2pRoute.MAKE_YELLOW_DYE)));
    }

    /** The helper answers false when a page follows the dye; the dye in the inventory is what counts. */
    @Test
    public void aMakeInterfaceThatOpensAtOnceCountsByTheDyeNotByTheHelpersAnswer() {
        onions = 4;
        Mockito.doAnswer(i -> makeOpen = true).when(query).interact(anyString());
        widget.when(() -> Rs2Widget.handleProcessingInterface("yellow dye")).thenAnswer(i -> {
            makeOpen = false;
            beers++;
            onions -= 2;
            return false;
        });
        StepExecutor executor = aggie(F2pRoute.MAKE_YELLOW_DYE);

        for (int tick = 0; tick < 4; tick++) {
            executor.execute(step);
            assertFalse(executor.missed());
        }

        assertEquals(2, beers);
    }

    /** Run 2026-12-22: the last page of the yellow dye's talk counted as a failed talk for the red one. */
    @Test
    public void aPageLeftFromAnEarlierTalkIsNoFailedTalk() {
        TalkBuyExecutor executor = bartender();
        inDialogue = true; // a page to continue, no menu

        executor.execute(step);
        assertFalse(inDialogue);
        executor.execute(step);

        assertEquals("Talking to Bartender", executor.status());
        assertFalse(executor.missed());
    }

    @Test
    public void aMakeInterfaceThatClosesWithoutADyeCountsAsOneFailure() {
        onions = 4;
        aggieAnswers("yellow", "Can you make dyes for me, please?", () -> makeOpen = true);
        widget.when(() -> Rs2Widget.handleProcessingInterface("yellow dye")).thenAnswer(i -> makeOpen = false);
        StepExecutor executor = aggie(F2pRoute.MAKE_YELLOW_DYE);

        for (int tick = 0; tick < 10 && !executor.missed(); tick++) {
            executor.execute(step);
        }
        assertEquals("Chose but got no yellow dye from Aggie (1/3)", executor.status());

        executor.execute(step);
        assertEquals("Talking to Aggie", executor.status());
    }

    @Test
    public void aMakeInterfaceLeftOpenBySomethingElseDoesNotStopTheTalk() {
        makeOpen = true;

        assertEquals(StepExecutor.Result.WORKING, bartender().execute(step));

        Mockito.verify(query).interact("Talk-to");
    }

    /** Between two pages no dialogue shows for a moment; a talk is over only when none follows. */
    @Test
    public void aGapBetweenTwoPagesIsNotTheEndOfTheTalk() {
        TalkBuyExecutor executor = bartender();
        executor.execute(step); // talking
        inDialogue = false;
        global.when(() -> Global.sleepUntil(any(BooleanSupplier.class), anyInt())).thenAnswer(i -> {
            inDialogue = true; // the next page comes while waiting
            return i.<BooleanSupplier>getArgument(0).getAsBoolean();
        });

        assertEquals(StepExecutor.Result.WORKING, executor.execute(step));

        assertEquals("Talking to Bartender", executor.status());
        Mockito.verify(query).interact("Talk-to");
    }
}
