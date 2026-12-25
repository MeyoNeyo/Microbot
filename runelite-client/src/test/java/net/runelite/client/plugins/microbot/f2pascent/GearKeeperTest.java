package net.runelite.client.plugins.microbot.f2pascent;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;

import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import net.runelite.api.EquipmentInventorySlot;
import net.runelite.api.Skill;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.plugins.microbot.util.Global;
import net.runelite.client.plugins.microbot.util.bank.Rs2Bank;
import net.runelite.client.plugins.microbot.util.equipment.Rs2Equipment;
import net.runelite.client.plugins.microbot.util.grandexchange.Rs2GrandExchange;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

public class GearKeeperTest {
    private final Step step = new Step(F2pRoute.MELEE_20, "Melee", Step.Kind.TRAIN, Requirements.bankKnown(), List.of());
    private final AccountState account = AccountState.builder().build();
    private final GearKeeper keeper = new GearKeeper(F2pRoute.STARTER_LOADOUT);
    private boolean swordCarried = true;
    private boolean weaponWorn;
    private boolean wieldWorks = true;
    private MockedStatic<Rs2Inventory> inventory;
    private MockedStatic<Rs2Equipment> equipment;
    private MockedStatic<Rs2Bank> bank;
    private MockedStatic<Rs2GrandExchange> exchange;
    private MockedStatic<Global> global;

    @Before
    public void setUp() {
        inventory = Mockito.mockStatic(Rs2Inventory.class);
        inventory.when(() -> Rs2Inventory.hasItem(new int[] {ItemID.BRONZE_SWORD})).thenAnswer(i -> swordCarried);
        inventory.when(() -> Rs2Inventory.wield(new int[] {ItemID.BRONZE_SWORD})).thenAnswer(i -> {
            if (wieldWorks) {
                weaponWorn = true;
                swordCarried = false;
            }
            return true;
        });
        equipment = Mockito.mockStatic(Rs2Equipment.class);
        equipment.when(() -> Rs2Equipment.isWearing(EquipmentInventorySlot.WEAPON)).thenAnswer(i -> weaponWorn);
        equipment.when(() -> Rs2Equipment.isWearing(EquipmentInventorySlot.SHIELD)).thenReturn(true);
        bank = Mockito.mockStatic(Rs2Bank.class);
        exchange = Mockito.mockStatic(Rs2GrandExchange.class);
        global = Mockito.mockStatic(Global.class);
        global.when(() -> Global.sleepUntil(any(BooleanSupplier.class), anyInt()))
                .thenAnswer(i -> i.<BooleanSupplier>getArgument(0).getAsBoolean());
    }

    @After
    public void tearDown() {
        global.close();
        exchange.close();
        bank.close();
        equipment.close();
        inventory.close();
    }

    /** Run 2026-12-22: 115 chickens were fought with bare hands, the sword in the inventory. */
    @Test
    public void aCarriedSwordGoesBackInAnEmptyHand() {
        assertTrue(keeper.due(step, account));
        assertEquals("Put the bronze sword back on", keeper.make(step, account));
        assertTrue(weaponWorn);
        assertFalse(keeper.due(step, account));
    }

    /** The scimitar bought on the Grand Exchange takes the bronze sword's place, once. */
    @Test
    public void aBetterSwordReplacesTheLesserOne() {
        GearKeeper upgrading = new GearKeeper(F2pRoute.GEAR);
        weaponWorn = true;
        int[] better = {ItemID.MITHRIL_SCIMITAR, ItemID.SILVERLIGHT};
        boolean[] scimitarWorn = new boolean[1];
        equipment.when(() -> Rs2Equipment.isWearing(ItemID.BRONZE_SWORD)).thenAnswer(i -> !scimitarWorn[0]);
        equipment.when(() -> Rs2Equipment.isWearing(ItemID.MITHRIL_SCIMITAR)).thenAnswer(i -> scimitarWorn[0]);
        inventory.when(() -> Rs2Inventory.hasItem(better)).thenAnswer(i -> !scimitarWorn[0]);
        inventory.when(() -> Rs2Inventory.wield(better)).thenAnswer(i -> scimitarWorn[0] = true);
        boolean[] dropped = new boolean[1];
        inventory.when(() -> Rs2Inventory.count(ItemID.BRONZE_SWORD)).thenAnswer(i -> scimitarWorn[0] && !dropped[0] ? 1 : 0);
        inventory.when(() -> Rs2Inventory.drop(ItemID.BRONZE_SWORD)).thenAnswer(i -> dropped[0] = true);

        assertTrue(upgrading.due(step, account));
        upgrading.make(step, account);
        assertTrue(scimitarWorn[0]);
        assertTrue(upgrading.due(step, account));
        assertEquals("Dropped the gear that was replaced", upgrading.make(step, account));
        assertFalse(upgrading.due(step, account));
    }

    /** Seen by the user on 2026-12-25: Silverlight lay in the inventory while the bronze sword did the fighting. */
    @Test
    public void silverlightIsWornUntilThereIsBetterAndNeverDropped() {
        GearKeeper upgrading = new GearKeeper(F2pRoute.GEAR);
        weaponWorn = true;
        equipment.when(() -> Rs2Equipment.isWearing(ItemID.BRONZE_SWORD)).thenReturn(true);
        inventory.when(() -> Rs2Inventory.hasItem(new int[] {ItemID.MITHRIL_SCIMITAR, ItemID.SILVERLIGHT})).thenReturn(true);
        assertTrue(upgrading.due(step, account));

        equipment.when(() -> Rs2Equipment.isWearing(ItemID.BRONZE_SWORD)).thenReturn(false);
        equipment.when(() -> Rs2Equipment.isWearing(ItemID.MITHRIL_SCIMITAR)).thenReturn(true);
        inventory.when(() -> Rs2Inventory.count(ItemID.SILVERLIGHT)).thenReturn(1);
        assertFalse(upgrading.due(step, account));
    }

    /** The iron chainbody of the Black Knights' Fortress must not keep the adamant platebody off. */
    @Test
    public void adamantReplacesADisguisesArmourOnceTheLevelIsThere() {
        GearKeeper upgrading = new GearKeeper(F2pRoute.GEAR);
        weaponWorn = true;
        equipment.when(() -> Rs2Equipment.isWearing(EquipmentInventorySlot.BODY)).thenReturn(true);
        inventory.when(() -> Rs2Inventory.hasItem(new int[] {ItemID.ADAMANT_PLATEBODY})).thenReturn(true);

        assertFalse(upgrading.due(step, AccountState.builder().levels(Map.of(Skill.DEFENCE, 29)).build()));
        assertTrue(upgrading.due(step, AccountState.builder().levels(Map.of(Skill.DEFENCE, 30)).build()));
    }

    @Test
    public void anotherWeaponInHandIsLeftAlone() {
        weaponWorn = true;

        assertFalse(keeper.due(step, account));
    }

    @Test
    public void aSwordThatWillNotGoOnIsGivenUpForTheStep() {
        wieldWorks = false;
        for (int attempt = 0; attempt < GearKeeper.MAX_FAILED_ATTEMPTS; attempt++) {
            assertTrue(keeper.due(step, account));
            keeper.make(step, account);
            assertTrue(keeper.missed());
        }

        assertFalse(keeper.due(step, account));
    }
}
