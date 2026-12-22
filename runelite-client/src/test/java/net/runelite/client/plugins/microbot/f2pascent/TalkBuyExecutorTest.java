package net.runelite.client.plugins.microbot.f2pascent;

import static org.junit.Assert.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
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
        inventory.when(() -> Rs2Inventory.count(ItemID.BEER)).thenAnswer(i -> beers);
        inventory.when(() -> Rs2Inventory.count(ItemID.YELLOWDYE)).thenAnswer(i -> beers);
        inventory.when(() -> Rs2Inventory.count(ItemID.ONION)).thenAnswer(i -> onions);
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

    @Test
    public void tooFewIngredientsInTheBankFailAtOnce() {
        bankOnions = 1;
        TalkBuyExecutor aggie = new TalkBuyExecutor(F2pRoute.AGGIE, "Aggie",
                List.of("Okay, make me some yellow dye please."), ItemID.YELLOWDYE, 2, "yellow dye",
                Map.of(ItemID.ONION, 2));

        assertEquals(StepExecutor.Result.FAILED, run(aggie, 3));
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
