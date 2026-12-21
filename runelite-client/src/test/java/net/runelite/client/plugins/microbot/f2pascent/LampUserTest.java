package net.runelite.client.plugins.microbot.f2pascent;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import net.runelite.api.Client;
import net.runelite.api.Skill;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.util.Global;
import net.runelite.client.plugins.microbot.util.dialogues.Rs2Dialogue;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import net.runelite.client.plugins.microbot.util.inventory.Rs2ItemModel;
import net.runelite.client.plugins.microbot.util.player.Rs2Player;
import net.runelite.client.plugins.microbot.util.widget.Rs2Widget;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

public class LampUserTest {
    private final List<Rs2ItemModel> inventory = new ArrayList<>();
    private Skill chosen = Skill.PRAYER;
    private final LampUser lamps = new LampUser(() -> chosen);
    private static final java.util.Map<Integer, Skill> SKILL_AT = java.util.Map.of(
            InterfaceID.Xpreward.ATTACK, Skill.ATTACK,
            InterfaceID.Xpreward.HITPOINTS, Skill.HITPOINTS,
            InterfaceID.Xpreward.PRAYER, Skill.PRAYER);

    private boolean windowOpen;
    private Skill selected;
    private boolean confirms = true;
    /** The window names another skill than the one clicked (the layout moved again). */
    private boolean titleLies;
    private final java.util.Map<Skill, Integer> xp = new java.util.EnumMap<>(Skill.class);
    private boolean inDialogue;
    private MockedStatic<Rs2Inventory> rs2Inventory;
    private MockedStatic<Rs2Widget> widget;
    private MockedStatic<Microbot> microbot;
    private MockedStatic<Rs2Dialogue> dialogue;
    private MockedStatic<Rs2Player> player;
    private MockedStatic<Global> global;

    private static Rs2ItemModel item(int id, String name) {
        Rs2ItemModel item = mock(Rs2ItemModel.class);
        when(item.getId()).thenReturn(id);
        when(item.getName()).thenReturn(name);
        return item;
    }

    @Before
    public void setUp() {
        rs2Inventory = Mockito.mockStatic(Rs2Inventory.class);
        rs2Inventory.when(Rs2Inventory::items).thenAnswer(i -> inventory.stream());
        rs2Inventory.when(() -> Rs2Inventory.interact(ItemID.VEOS_LAMP, "Rub")).thenAnswer(i -> {
            windowOpen = true;
            return true;
        });
        // The window as the game draws it today (gameval InterfaceID.Xpreward): Sailing sits at
        // child 7, so Hitpoints is 8 and Prayer 9, one past the old WidgetIndices numbers.
        widget = Mockito.mockStatic(Rs2Widget.class);
        widget.when(() -> Rs2Widget.isWidgetVisible(InterfaceID.Xpreward.UNIVERSE)).thenAnswer(i -> windowOpen);
        widget.when(() -> Rs2Widget.clickWidget(anyInt())).thenAnswer(i -> {
            int id = i.getArgument(0);
            if (!windowOpen) {
                return false;
            }
            if (id == InterfaceID.Xpreward.CONFIRM) {
                if (!confirms || selected == null) {
                    return false;
                }
                xp.merge(selected, 300, Integer::sum);
                inventory.removeIf(item -> item.getId() == ItemID.VEOS_LAMP);
                windowOpen = false;
                return true;
            }
            selected = SKILL_AT.get(id);
            return true;
        });
        widget.when(() -> Rs2Widget.hasWidgetText(anyString(), Mockito.eq(InterfaceID.Xpreward.CONFIRM), Mockito.eq(false)))
                .thenAnswer(i -> selected != null && !titleLies && selected.getName().equals(i.getArgument(0)));
        Client client = mock(Client.class);
        when(client.getSkillExperience(any(Skill.class))).thenAnswer(i -> xp.getOrDefault(i.<Skill>getArgument(0), 0));
        microbot = Mockito.mockStatic(Microbot.class);
        microbot.when(Microbot::getClient).thenReturn(client);
        dialogue = Mockito.mockStatic(Rs2Dialogue.class);
        dialogue.when(Rs2Dialogue::isInDialogue).thenAnswer(i -> inDialogue);
        player = Mockito.mockStatic(Rs2Player.class);
        global = Mockito.mockStatic(Global.class);
        // One look at the condition stands in for waiting it out.
        global.when(() -> Global.sleepUntil(any(BooleanSupplier.class), anyInt()))
                .thenAnswer(i -> i.<BooleanSupplier>getArgument(0).getAsBoolean());
    }

    @After
    public void tearDown() {
        global.close();
        player.close();
        dialogue.close();
        microbot.close();
        widget.close();
        rs2Inventory.close();
    }

    @Test
    public void noLampMeansNothingToDo() {
        inventory.add(item(ItemID.COINS, "Coins"));

        assertFalse(lamps.due());
    }

    /** The account carried X Marks the Spot's lamp (Veos's antique lamp) for a whole trip. */
    @Test
    public void aLampIsRubbedOnPrayerByDefaultAndTheXpIsSeen() {
        inventory.add(item(ItemID.VEOS_LAMP, "Antique lamp"));

        assertTrue(lamps.due());
        assertEquals("Used an Antique lamp on Prayer", lamps.use());

        assertEquals(Skill.PRAYER, selected);
        assertEquals(Integer.valueOf(300), xp.get(Skill.PRAYER));
        assertEquals("run 2026-12-21 put the lamp on Hitpoints", null, xp.get(Skill.HITPOINTS));
        assertFalse(lamps.due());
    }

    @Test
    public void theSkillChosenInTheSettingsIsUsed() {
        chosen = Skill.ATTACK;
        inventory.add(item(ItemID.VEOS_LAMP, "Antique lamp"));

        lamps.use();

        assertEquals(Integer.valueOf(300), xp.get(Skill.ATTACK));
        assertEquals(null, xp.get(Skill.PRAYER));
    }

    @Test
    public void aWindowThatDoesNotNameTheChosenSkillIsNotConfirmedSoTheLampIsKept() {
        inventory.add(item(ItemID.VEOS_LAMP, "Antique lamp"));
        titleLies = true;

        lamps.use();

        assertTrue(xp.isEmpty());
        assertTrue("the lamp is still carried", inventory.stream().anyMatch(i -> i.getId() == ItemID.VEOS_LAMP));
        widget.verify(() -> Rs2Widget.clickWidget(InterfaceID.Xpreward.CONFIRM), never());
    }

    @Test
    public void aLampIsLeftAloneDuringADialogue() {
        inventory.add(item(ItemID.VEOS_LAMP, "Antique lamp"));
        inDialogue = true;

        assertFalse(lamps.due());
    }

    @Test
    public void aLampThatWillNotTakeIsLeftAfterThreeTriesSoTheRouteGoesOn() {
        inventory.add(item(ItemID.VEOS_LAMP, "Antique lamp"));
        confirms = false;

        for (int attempt = 1; attempt <= LampUser.MAX_FAILED_ATTEMPTS; attempt++) {
            assertTrue("attempt " + attempt, lamps.due());
            lamps.use();
        }

        assertFalse(lamps.due());
        rs2Inventory.verify(() -> Rs2Inventory.interact(ItemID.COINS, "Rub"), never());
    }
}
