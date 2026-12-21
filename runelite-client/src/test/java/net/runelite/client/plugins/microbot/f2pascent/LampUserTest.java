package net.runelite.client.plugins.microbot.f2pascent;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import net.runelite.api.Client;
import net.runelite.api.Skill;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.globval.WidgetIndices;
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
    private static final int WINDOW = WidgetIndices.GenieLampWindow.GROUP_INDEX;

    private final List<Rs2ItemModel> inventory = new ArrayList<>();
    private Skill chosen = Skill.PRAYER;
    private final LampUser lamps = new LampUser(() -> chosen);
    private boolean windowOpen;
    private Integer clickedChild;
    private boolean confirms = true;
    private int prayerXp = 1_125;
    private int attackXp;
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
        widget = Mockito.mockStatic(Rs2Widget.class);
        widget.when(() -> Rs2Widget.isWidgetVisible(WINDOW, 0)).thenAnswer(i -> windowOpen);
        widget.when(() -> Rs2Widget.clickWidget(Mockito.eq(WINDOW), anyInt())).thenAnswer(i -> {
            clickedChild = i.getArgument(1);
            return windowOpen;
        });
        widget.when(() -> Rs2Widget.clickWidget("Confirm", Optional.of(WINDOW), 0, false)).thenAnswer(i -> {
            if (!confirms || clickedChild == null) {
                return false;
            }
            if (clickedChild == WidgetIndices.GenieLampWindow.PRAYER_DYNAMIC_CONTAINER) {
                prayerXp += 300;
            } else if (clickedChild == WidgetIndices.GenieLampWindow.ATTACK_DYNAMIC_CONTAINER) {
                attackXp += 300;
            }
            inventory.removeIf(item -> item.getId() == ItemID.VEOS_LAMP);
            windowOpen = false;
            return true;
        });
        Client client = mock(Client.class);
        when(client.getSkillExperience(Skill.PRAYER)).thenAnswer(i -> prayerXp);
        when(client.getSkillExperience(Skill.ATTACK)).thenAnswer(i -> attackXp);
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

        assertEquals(Integer.valueOf(WidgetIndices.GenieLampWindow.PRAYER_DYNAMIC_CONTAINER), clickedChild);
        assertEquals(1_425, prayerXp);
        assertFalse(lamps.due());
    }

    @Test
    public void theSkillChosenInTheSettingsIsUsed() {
        chosen = Skill.ATTACK;
        inventory.add(item(ItemID.VEOS_LAMP, "Antique lamp"));

        lamps.use();

        assertEquals(300, attackXp);
        assertEquals(1_125, prayerXp);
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
