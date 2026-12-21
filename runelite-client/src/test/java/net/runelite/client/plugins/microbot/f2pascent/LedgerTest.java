package net.runelite.client.plugins.microbot.f2pascent;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import net.runelite.api.gameval.ItemID;
import org.junit.Test;

public class LedgerTest {
    private final List<Step> route = F2pRoute.build();

    @Test
    public void everyLedgerEntryIsARouteStep() {
        Set<String> ids = route.stream().map(Step::getId).collect(Collectors.toSet());

        for (String id : Ledger.CARRY.keySet()) {
            assertTrue("not on the route: " + id, ids.contains(id));
        }
    }

    @Test
    public void everyGatherStepThatFillsTheInventorySaysHowMuch() {
        for (Step step : route) {
            if (step.getKind() == Step.Kind.GATHER && !Set.of(F2pRoute.DROP_SHEARS, F2pRoute.BANK_FOR_CLAY)
                    .contains(step.getId())) {
                assertTrue("no ledger entry: " + step.getId(), Ledger.CARRY.containsKey(step.getId()));
            }
        }
    }

    @Test
    public void slotsNeededShrinkAsTheStepCollects() {
        Map<Integer, Integer> carried = Map.of(ItemID.BEER, 2);

        assertEquals(1, Ledger.slotsNeeded(F2pRoute.BUY_BEERS, id -> carried.getOrDefault(id, 0)));
        assertEquals(0, Ledger.slotsNeeded(F2pRoute.BANK_FOR_CLAY, id -> 0));
    }

    @Test
    public void shearingKeepsCooksItemsForTheHandInRightAfter() {
        Set<Integer> keep = Ledger.keep(route, "quest-sheep-shearer-wool");

        assertTrue(keep.containsAll(Set.of(ItemID.EGG, ItemID.BUCKET_MILK, ItemID.POT_FLOUR)));
    }

    @Test
    public void miningClayKeepsThePickaxeAndBucketsButNotTheBeers() {
        Set<Integer> keep = Ledger.keep(route, F2pRoute.GATHER_CLAY);

        assertTrue(keep.containsAll(Set.of(ItemID.BRONZE_PICKAXE, ItemID.BUCKET_WATER, ItemID.REDBERRIES)));
        assertFalse(keep.contains(ItemID.BEER));
    }

    @Test
    public void theDyesKeepWhatPrinceAliTakesRightAfter() {
        Set<Integer> keep = Ledger.keep(route, F2pRoute.MAKE_YELLOW_DYE);

        assertTrue(keep.containsAll(Set.of(ItemID.BEER, ItemID.PINK_SKIRT, ItemID.SOFTCLAY, ItemID.BALL_OF_WOOL)));
    }

    @Test
    public void coinsAreNeverBankedForRoom() {
        assertFalse(Ledger.ITEMS.contains(ItemID.COINS));
    }
}
