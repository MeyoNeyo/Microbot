package net.runelite.client.plugins.microbot.f2pascent;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;
import net.runelite.api.Quest;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.plugins.microbot.util.Global;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

public class CrandorMapTest {
    private final Step quest = F2pRoute.build().stream()
            .filter(s -> s.getId().equals(F2pRoute.questId(Quest.DRAGON_SLAYER_I))).findFirst().orElseThrow();
    private final AccountState account = AccountState.builder().build();
    private final Set<Integer> carried = new HashSet<>(List.of(ItemID.MAPPART1, ItemID.MAPPART2, ItemID.MAPPART3));
    private boolean joins = true;
    private final CrandorMap map = new CrandorMap(() -> {
        if (joins) {
            carried.clear();
            carried.add(ItemID.DRAGONMAP);
        }
        return true;
    });
    private MockedStatic<Rs2Inventory> inventory;
    private MockedStatic<Global> global;

    @Before
    public void setUp() {
        global = Mockito.mockStatic(Global.class);
        global.when(() -> Global.sleepUntil(Mockito.any(BooleanSupplier.class), Mockito.anyInt()))
                .thenAnswer(i -> i.<BooleanSupplier>getArgument(0).getAsBoolean());
        inventory = Mockito.mockStatic(Rs2Inventory.class);
        List.of(ItemID.MAPPART1, ItemID.MAPPART2, ItemID.MAPPART3, ItemID.DRAGONMAP).forEach(id ->
                inventory.when(() -> Rs2Inventory.hasItem(id)).thenAnswer(i -> carried.contains(id)));
    }

    @After
    public void tearDown() {
        global.close();
        inventory.close();
    }

    /** Run 2026-12-26T18-42-31: the helper paused with the three pieces in the inventory. */
    @Test
    public void theThreePiecesAreJoined() {
        assertTrue(map.due(quest, account));
        assertTrue("the paused Quest Helper is stopped for it", map.interruptsStep());
        map.make(quest, account);
        assertFalse(map.missed());
        assertFalse(map.due(quest, account));
    }

    @Test
    public void twoPiecesAreLeftAlone() {
        carried.remove(ItemID.MAPPART1);
        assertFalse(map.due(quest, account));
    }

    @Test
    public void piecesThatDoNotJoinAreGivenUp() {
        joins = false;
        for (int i = 0; i < CrandorMap.MAX_FAILED_ATTEMPTS; i++) {
            assertTrue(map.due(quest, account));
            map.make(quest, account);
            assertTrue(map.missed());
        }
        assertFalse(map.due(quest, account));
    }
}
