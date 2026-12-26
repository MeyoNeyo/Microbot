package net.runelite.client.plugins.microbot.f2pascent;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;

import java.util.HashMap;
import java.util.Map;
import java.util.function.BooleanSupplier;
import net.runelite.api.Skill;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.plugins.microbot.util.Global;
import net.runelite.client.plugins.microbot.util.dialogues.Rs2Dialogue;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import net.runelite.client.plugins.microbot.util.player.Rs2Player;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

public class FoodEaterTest {
    private final Map<Integer, Integer> inventory = new HashMap<>();
    private int hitpoints = 20;
    private int eatenId = -1;
    private MockedStatic<Rs2Inventory> rs2Inventory;
    private MockedStatic<Rs2Player> player;
    private MockedStatic<Global> global;
    private MockedStatic<Rs2Dialogue> dialogue;
    private final FoodEater eater = new FoodEater();

    @Before
    public void setUp() {
        rs2Inventory = Mockito.mockStatic(Rs2Inventory.class);
        rs2Inventory.when(() -> Rs2Inventory.count(anyInt())).thenAnswer(i -> inventory.getOrDefault(i.getArgument(0, Integer.class), 0));
        rs2Inventory.when(() -> Rs2Inventory.interact(anyInt(), anyString())).thenAnswer(i -> {
            int id = i.getArgument(0, Integer.class);
            eatenId = id;
            inventory.merge(id, -1, Integer::sum);
            return true;
        });
        player = Mockito.mockStatic(Rs2Player.class);
        player.when(() -> Rs2Player.getRealSkillLevel(Skill.HITPOINTS)).thenReturn(20);
        player.when(() -> Rs2Player.getBoostedSkillLevel(Skill.HITPOINTS)).thenAnswer(i -> hitpoints);
        dialogue = Mockito.mockStatic(Rs2Dialogue.class);
        global = Mockito.mockStatic(Global.class);
        global.when(() -> Global.sleepUntil(any(BooleanSupplier.class), anyInt()))
                .thenAnswer(i -> i.getArgument(0, BooleanSupplier.class).getAsBoolean());
    }

    @After
    public void tearDown() {
        global.close();
        dialogue.close();
        player.close();
        rs2Inventory.close();
    }

    /** Each level costs a visit to the client thread, every tick. */
    @Test
    public void withoutFoodTheHealthIsNotEvenRead() {
        hitpoints = 1;

        assertFalse(eater.due());

        player.verifyNoInteractions();
    }

    @Test
    public void healthAboveHalfIsLeftAlone() {
        inventory.put(ItemID.COOKED_MEAT, 5);
        hitpoints = 11;

        assertFalse(eater.due());
    }

    /** Run 2026-12-24T21-53-16: 45 tries to eat while Delrith was being summoned. */
    @Test
    public void nothingIsEatenDuringACutscene() {
        inventory.put(ItemID.COOKED_MEAT, 5);
        hitpoints = 8;
        dialogue.when(Rs2Dialogue::isInCutScene).thenReturn(true);

        assertFalse(eater.due());
    }

    @Test
    public void lowHealthEatsCookedMeatAndSeesItGo() {
        inventory.put(ItemID.COOKED_MEAT, 5);
        hitpoints = 10;

        assertTrue(eater.due());
        assertEquals("Ate at 10 hitpoints", eater.eat());
        assertEquals(ItemID.COOKED_MEAT, eatenId);
        assertEquals(4, (int) inventory.get(ItemID.COOKED_MEAT));
    }

    @Test
    public void theLastCookedMeatIsKeptForTheSandwich() {
        inventory.put(ItemID.COOKED_MEAT, FoodEater.MEAT_RESERVE);
        hitpoints = 3;

        assertFalse(eater.due());
    }

    @Test
    public void questFoodIsNeverEaten() {
        inventory.put(ItemID.CABBAGE, 1);
        inventory.put(ItemID.BREAD, 1);
        inventory.put(ItemID.REDBERRY_PIE, 1);
        hitpoints = 3;

        assertFalse(eater.due());
        assertEquals("Nothing to eat", eater.eat());
        assertEquals(-1, eatenId);
    }

    @Test
    public void anEatNotSeenInTheInventoryIsNotReportedAsEaten() {
        inventory.put(ItemID.COOKED_MEAT, 5);
        rs2Inventory.when(() -> Rs2Inventory.interact(anyInt(), anyString())).thenReturn(false);
        hitpoints = 3;

        assertEquals("Could not eat at 3 hitpoints", eater.eat());
        assertEquals(5, (int) inventory.get(ItemID.COOKED_MEAT));
    }

    /** Bought for Elvarg; before 2026-12-26 a player with only lobsters starved next to them. */
    @Test
    public void lobstersAreEatenDownToTheLast() {
        inventory.put(ItemID.LOBSTER, 1);
        hitpoints = 3;

        assertTrue(eater.due());
        eater.eat();

        assertEquals(ItemID.LOBSTER, eatenId);
        assertEquals(0, (int) inventory.get(ItemID.LOBSTER));
    }
}
