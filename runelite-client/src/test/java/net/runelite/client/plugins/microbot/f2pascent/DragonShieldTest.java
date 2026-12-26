package net.runelite.client.plugins.microbot.f2pascent;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.function.BooleanSupplier;
import net.runelite.api.EquipmentInventorySlot;
import net.runelite.api.Quest;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.plugins.microbot.util.Global;
import net.runelite.client.plugins.microbot.util.equipment.Rs2Equipment;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import net.runelite.client.plugins.microbot.util.player.Rs2Player;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

public class DragonShieldTest {
    private static final int SHIELD = ItemID.ANTIDRAGONBREATHSHIELD;

    private final Step quest = F2pRoute.build().stream()
            .filter(s -> s.getId().equals(F2pRoute.questId(Quest.DRAGON_SLAYER_I))).findFirst().orElseThrow();
    private final AccountState account = AccountState.builder().build();
    private final DragonShield shield = new DragonShield();
    private WorldPoint here = new WorldPoint(2850, 3238, 0);
    private boolean worn;
    private boolean clicksLand = true;
    private MockedStatic<Rs2Player> player;
    private MockedStatic<Rs2Inventory> inventory;
    private MockedStatic<Rs2Equipment> equipment;
    private MockedStatic<Global> global;

    @Before
    public void setUp() {
        global = Mockito.mockStatic(Global.class);
        global.when(() -> Global.sleepUntil(Mockito.any(BooleanSupplier.class), Mockito.anyInt()))
                .thenAnswer(i -> i.<BooleanSupplier>getArgument(0).getAsBoolean());
        player = Mockito.mockStatic(Rs2Player.class);
        player.when(Rs2Player::getWorldLocation).thenAnswer(i -> here);
        inventory = Mockito.mockStatic(Rs2Inventory.class);
        inventory.when(() -> Rs2Inventory.hasItem(SHIELD)).thenAnswer(i -> !worn);
        inventory.when(() -> Rs2Inventory.wear(SHIELD)).thenAnswer(i -> {
            worn = clicksLand;
            return true;
        });
        equipment = Mockito.mockStatic(Rs2Equipment.class);
        equipment.when(() -> Rs2Equipment.isWearing(SHIELD)).thenAnswer(i -> worn);
        equipment.when(() -> Rs2Equipment.isWearing(EquipmentInventorySlot.SHIELD)).thenReturn(true);
    }

    @After
    public void tearDown() {
        global.close();
        player.close();
        inventory.close();
        equipment.close();
    }

    @Test
    public void itIsPutOnAsSoonAsThePlayerIsOnCrandor() {
        assertTrue(shield.due(quest, account));
        assertTrue("the running Quest Helper is stopped for it", shield.interruptsStep());
        shield.make(quest, account);
        assertTrue(worn);
        assertFalse(shield.missed());
        assertFalse(shield.due(quest, account));
    }

    @Test
    public void itGoesBackOnBesideElvarg() {
        here = new WorldPoint(2855, 9637, 0);
        assertTrue(shield.due(quest, account));
    }

    @Test
    public void elsewhereTheOwnShieldStaysOn() {
        here = new WorldPoint(3047, 3204, 0);
        assertFalse(shield.due(quest, account));
    }

    @Test
    public void aWearThatDoesNotLandIsTriedAgain() {
        clicksLand = false;
        shield.make(quest, account);
        assertTrue(shield.missed());
        assertTrue(shield.due(quest, account));
    }

    /** Or the two would swap shields for ever. */
    @Test
    public void theGearKeeperLeavesItOn() {
        Loadout.Wear own = F2pRoute.GEAR.getWear().stream()
                .filter(wear -> wear.getSlot() == EquipmentInventorySlot.SHIELD).findFirst().orElseThrow();
        assertEquals(0, GearKeeper.better(own, account).length);
    }

    @Test
    public void thePluginUsesIt() {
        assertTrue(Arrays.stream(F2pAscentPlugin.preps(null, null)).anyMatch(DragonShield.class::isInstance));
    }
}
