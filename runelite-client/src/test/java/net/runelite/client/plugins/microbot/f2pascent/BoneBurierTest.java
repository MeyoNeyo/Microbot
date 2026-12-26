package net.runelite.client.plugins.microbot.f2pascent;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.stream.Collectors;
import net.runelite.api.Client;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import net.runelite.api.Skill;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.util.Global;
import net.runelite.client.plugins.microbot.util.bank.Rs2Bank;
import net.runelite.client.plugins.microbot.util.dialogues.Rs2Dialogue;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

public class BoneBurierTest {
    private final BoneBurier burier = new BoneBurier();
    private AccountState account = account(12, QuestState.NOT_STARTED);
    private int bones;
    private int prayerXp;
    private int xpPerBone = 4;
    private MockedStatic<Microbot> microbot;
    private MockedStatic<Rs2Inventory> inventory;
    private MockedStatic<Rs2Bank> bank;
    private MockedStatic<Rs2Dialogue> dialogue;
    private MockedStatic<Global> global;

    @Before
    public void setUp() {
        Client client = mock(Client.class);
        when(client.getSkillExperience(Skill.PRAYER)).thenAnswer(i -> prayerXp);
        microbot = Mockito.mockStatic(Microbot.class);
        microbot.when(Microbot::getClient).thenReturn(client);
        inventory = Mockito.mockStatic(Rs2Inventory.class);
        inventory.when(() -> Rs2Inventory.count(ItemID.BONES)).thenAnswer(i -> bones);
        inventory.when(() -> Rs2Inventory.interact(ItemID.BONES, "Bury")).thenAnswer(i -> {
            if (xpPerBone > 0) {
                bones--;
                prayerXp += xpPerBone;
            }
            return true;
        });
        bank = Mockito.mockStatic(Rs2Bank.class);
        dialogue = Mockito.mockStatic(Rs2Dialogue.class);
        global = Mockito.mockStatic(Global.class);
        global.when(() -> Global.sleepUntil(any(BooleanSupplier.class), anyInt()))
                .thenAnswer(i -> i.<BooleanSupplier>getArgument(0).getAsBoolean());
    }

    @After
    public void tearDown() {
        global.close();
        dialogue.close();
        bank.close();
        inventory.close();
        microbot.close();
    }

    private static Step step(String id) {
        return new Step(id, id, Step.Kind.GATHER, Requirements.bankKnown(), List.of());
    }

    private static AccountState account(int prayer, QuestState demonSlayer) {
        return AccountState.builder().levels(Map.of(Skill.PRAYER, prayer))
                .quests(Map.of(Quest.DEMON_SLAYER, demonSlayer)).build();
    }

    private int buryAll(Step step) {
        int calls = 0;
        while (calls < 20 && burier.due(step, account)) {
            burier.make(step, account);
            calls++;
        }
        return calls;
    }

    /** Run 2026-12-22: the training ended with bones carried, and the route walked off with them. */
    @Test
    public void bonesLeftFromTheTrainingAreAllBuriedBeforeTheNextStep() {
        bones = 3;

        assertEquals(3, buryAll(step(F2pRoute.MAKE_YELLOW_DYE)));

        assertEquals(0, bones);
        assertTrue("also when that step still waits for something", burier.beforeRequirements());
    }

    /** Asked by the user: from Prayer 20 the bones are for Traiborn, not for the ground. */
    @Test
    public void fromPrayerTwentyOnTheyAreKeptUntilDemonSlayerIsDone() {
        bones = 2;
        account = account(20, QuestState.IN_PROGRESS);
        assertEquals(0, buryAll(step(F2pRoute.MAKE_YELLOW_DYE)));

        account = account(20, QuestState.FINISHED);
        assertEquals(2, buryAll(step(F2pRoute.BUY_EYE_OF_NEWT)));

        bones = 2;
        account = AccountState.builder().build();
        assertEquals("nothing read yet", 0, buryAll(step(F2pRoute.MAKE_YELLOW_DYE)));
    }

    @Test
    public void itsTurnComesBeforeAnythingWalksToABank() {
        List<Class<?>> order = Arrays.stream(F2pAscentPlugin.preps(null, null)).map(Object::getClass)
                .collect(Collectors.toList());

        assertTrue(order.contains(BoneBurier.class));
        assertTrue(order.indexOf(BoneBurier.class) < order.indexOf(TrainingPacker.class));
        assertTrue(order.indexOf(BoneBurier.class) < order.indexOf(NearBanks.class));
    }

    @Test
    public void onlyTheTrainingBeforeDemonSlayerSavesBones() {
        assertEquals(F2pRoute.BONES, ((TrainMeleeExecutor) StepExecutors.create().get(F2pRoute.MELEE_20)).bonesToSave);
        assertEquals("big bones, to sell", F2pRoute.TRAINING_BONES,
                ((TrainMeleeExecutor) StepExecutors.create().get(F2pRoute.SAVE_BONES)).bonesToSave);
    }

    @Test
    public void theTrainingAndDemonSlayerKeepTheirBones() {
        bones = 25;

        assertFalse(burier.due(step(F2pRoute.MELEE_20), account));
        assertFalse(burier.due(step(F2pRoute.MELEE_30), account));
        assertFalse(burier.due(step(F2pRoute.questId(Quest.DEMON_SLAYER)), account));
    }

    @Test
    public void nothingIsClickedBehindABankOrDialogue() {
        bones = 1;
        bank.when(Rs2Bank::isOpen).thenReturn(true);
        assertFalse(burier.due(step(F2pRoute.MAKE_YELLOW_DYE), account));

        bank.when(Rs2Bank::isOpen).thenReturn(false);
        dialogue.when(Rs2Dialogue::isInDialogue).thenReturn(true);
        assertFalse(burier.due(step(F2pRoute.MAKE_YELLOW_DYE), account));
    }

    @Test
    public void bonesThatCannotBeBuriedDoNotHoldUpTheRoute() {
        bones = 2;
        xpPerBone = 0;

        assertEquals(BoneBurier.MAX_FAILED_ATTEMPTS, buryAll(step(F2pRoute.MAKE_YELLOW_DYE)));
        assertTrue(burier.missed());

        xpPerBone = 4;
        assertEquals("tried again at the next step", 2, buryAll(step(F2pRoute.MAKE_RED_DYE)));
        assertFalse(burier.missed());
    }
}
