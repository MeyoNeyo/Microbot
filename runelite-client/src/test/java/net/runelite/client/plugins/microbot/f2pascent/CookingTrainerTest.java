package net.runelite.client.plugins.microbot.f2pascent;

import static org.junit.Assert.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import net.runelite.api.Skill;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.ObjectID;
import net.runelite.client.plugins.microbot.util.Global;
import net.runelite.client.plugins.microbot.util.dialogues.Rs2Dialogue;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import net.runelite.client.plugins.microbot.util.player.Rs2Player;
import net.runelite.client.plugins.microbot.util.widget.Rs2Widget;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

public class CookingTrainerTest {
    private final Step step = new Step(F2pRoute.TRAIN_COOKING, "Cooking", Step.Kind.TRAIN, Requirements.bankKnown(), List.of());
    private final FarmDropExecutor cows = mock(FarmDropExecutor.class);
    private final CookingTrainer trainer = new CookingTrainer(cows, 10, 3, 1);
    private final Map<Integer, Integer> carried = new HashMap<>();
    private int cooking = 10;
    private int emptySlots = 10;
    private boolean widgetOpen;
    /** The text the make menu shows for cooking; the game might name the raw item instead. */
    private String menuName = "Cooked meat";
    /** The range asks in the chat instead of the make menu. */
    private boolean chatChoice;
    private boolean chatOpen;
    /** What the next cooked piece of beef turns into. */
    private int cooksInto = ItemID.COOKED_MEAT;
    private MockedStatic<Rs2Inventory> inventory;
    private MockedStatic<Rs2Player> player;
    private MockedStatic<Rs2Widget> widget;
    private MockedStatic<Global> global;
    private MockedStatic<Rs2Dialogue> dialogue;

    @Before
    public void setUp() {
        when(cows.status()).thenReturn("cows");
        inventory = Mockito.mockStatic(Rs2Inventory.class);
        inventory.when(() -> Rs2Inventory.count(anyInt())).thenAnswer(i -> carried.getOrDefault(i.<Integer>getArgument(0), 0));
        inventory.when(Rs2Inventory::emptySlotCount).thenAnswer(i -> emptySlots);
        inventory.when(() -> Rs2Inventory.useItemOnObject(ItemID.RAW_BEEF, ObjectID.COOKSQUESTRANGE)).thenAnswer(i -> {
            if (chatChoice) {
                chatOpen = true;
            } else {
                widgetOpen = true;
            }
            return true;
        });
        inventory.when(() -> Rs2Inventory.drop(anyInt())).thenAnswer(i -> {
            carried.merge(i.<Integer>getArgument(0), -1, Integer::sum);
            emptySlots++;
            return true;
        });
        player = Mockito.mockStatic(Rs2Player.class);
        player.when(() -> Rs2Player.getRealSkillLevel(Skill.COOKING)).thenAnswer(i -> cooking);
        player.when(Rs2Player::getWorldLocation).thenReturn(CookingTrainer.LUMBRIDGE_RANGE);
        widget = Mockito.mockStatic(Rs2Widget.class);
        widget.when(Rs2Widget::isProductionWidgetOpen).thenAnswer(i -> widgetOpen);
        widget.when(() -> Rs2Widget.handleProcessingInterface(anyString())).thenAnswer(i -> {
            if (!menuName.equals(i.getArgument(0))) {
                return false;
            }
            widgetOpen = false;
            cookOne();
            return true;
        });
        dialogue = Mockito.mockStatic(Rs2Dialogue.class);
        dialogue.when(Rs2Dialogue::hasSelectAnOption).thenAnswer(i -> chatOpen);
        dialogue.when(() -> Rs2Dialogue.clickOption(anyString(), Mockito.anyBoolean())).thenAnswer(i -> {
            if (!chatOpen || !"Cook".equals(i.getArgument(0))) {
                return false;
            }
            chatOpen = false;
            cookOne();
            return true;
        });
        global = Mockito.mockStatic(Global.class);
        global.when(() -> Global.sleepUntil(any(BooleanSupplier.class), anyInt()))
                .thenAnswer(i -> i.<BooleanSupplier>getArgument(0).getAsBoolean());
    }

    private void cookOne() {
        carried.merge(ItemID.RAW_BEEF, -1, Integer::sum);
        carried.merge(cooksInto, 1, Integer::sum);
    }

    @After
    public void tearDown() {
        dialogue.close();
        global.close();
        widget.close();
        player.close();
        inventory.close();
    }

    @Test
    public void rawBeefIsCookedOnTheRangeAsMeatNotSinew() {
        carried.put(ItemID.RAW_BEEF, 2);

        trainer.execute(step);
        trainer.execute(step);

        widget.verify(() -> Rs2Widget.handleProcessingInterface("Cooked meat"));
        assertEquals(1, (int) carried.get(ItemID.COOKED_MEAT));
    }

    @Test
    public void aMakeMenuNamingTheRawBeefStillCooks() {
        carried.put(ItemID.RAW_BEEF, 2);
        menuName = "Raw beef";

        trainer.execute(step);
        trainer.execute(step);

        assertEquals(1, (int) carried.get(ItemID.COOKED_MEAT));
    }

    @Test
    public void aChatChoiceIsAnsweredWithCook() {
        carried.put(ItemID.RAW_BEEF, 2);
        chatChoice = true;

        trainer.execute(step);
        trainer.execute(step);

        dialogue.verify(() -> Rs2Dialogue.clickOption("Cook", false));
        assertEquals(1, (int) carried.get(ItemID.COOKED_MEAT));
    }

    @Test
    public void aMenuWithoutACookingChoiceIsAFailedAttemptNotSinew() {
        carried.put(ItemID.RAW_BEEF, 2);
        menuName = "Sinew";

        trainer.execute(step);
        trainer.execute(step);

        assertEquals(2, (int) carried.get(ItemID.RAW_BEEF));
        assertEquals("Picked cooking in the make menu but no beef went (1/" + CookingTrainer.MAX_FAILED_ATTEMPTS + ")",
                trainer.status());
    }

    @Test
    public void aBurntPieceIsProgressNotAFailure() {
        carried.put(ItemID.RAW_BEEF, 8);
        cooksInto = ItemID.BURNT_MEAT;

        for (int tick = 0; tick < 2 * CookingTrainer.MAX_FAILED_ATTEMPTS; tick++) {
            assertEquals(StepExecutor.Result.WORKING, trainer.execute(step));
        }
        assertEquals("the spare burnt meat went too", 1, (int) carried.get(ItemID.BURNT_MEAT));
    }

    @Test
    public void withoutBeefTheCowsAreKilledForAsMuchAsFits() {
        when(cows.execute(anyInt())).thenReturn(StepExecutor.Result.WORKING);
        cooking = 5;

        assertEquals(StepExecutor.Result.WORKING, trainer.execute(step));

        verify(cows).execute(10);
    }

    @Test
    public void spareBurntAndCookedMeatIsDroppedSoTheBeefHasRoom() {
        cooking = 5;
        carried.put(ItemID.BURNT_MEAT, 2);
        carried.put(ItemID.COOKED_MEAT, 4);

        trainer.execute(step);
        trainer.execute(step);

        assertEquals(1, (int) carried.get(ItemID.BURNT_MEAT));
        assertEquals(3, (int) carried.get(ItemID.COOKED_MEAT));
    }

    @Test
    public void doneOnceTheLevelTheFoodAndTheBurntMeatAreThere() {
        carried.put(ItemID.COOKED_MEAT, 3);
        carried.put(ItemID.BURNT_MEAT, 1);

        assertEquals(StepExecutor.Result.DONE, trainer.execute(step));
        verify(cows, never()).execute(anyInt());
    }

    @Test
    public void aFullInventoryWithoutBeefFails() {
        emptySlots = 0;
        cooking = 5;

        assertEquals(StepExecutor.Result.FAILED, trainer.execute(step));
    }
}
