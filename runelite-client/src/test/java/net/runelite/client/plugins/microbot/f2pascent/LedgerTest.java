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

        assertEquals(F2pRoute.BEERS - 2, Ledger.slotsNeeded(F2pRoute.BUY_BEERS, id -> carried.getOrDefault(id, 0)));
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

    @Test
    public void everyKitBelongsToARouteStep() {
        Set<String> ids = route.stream().map(Step::getId).collect(Collectors.toSet());

        for (String id : Ledger.KITS.keySet()) {
            assertTrue("not on the route: " + id, ids.contains(id));
        }
    }

    @Test
    public void princeAlisKitHoldsEverythingItsQuestHelperAsksFor() {
        Map<Integer, Integer> kit = Ledger.KITS.get("quest-prince-ali-rescue");

        assertTrue(kit.keySet().containsAll(Set.of(ItemID.SOFTCLAY, ItemID.BALL_OF_WOOL, ItemID.YELLOWDYE,
                ItemID.REDBERRIES, ItemID.ASHES, ItemID.BUCKET_WATER, ItemID.POT_FLOUR, ItemID.BRONZE_BAR,
                ItemID.PINK_SKIRT, ItemID.BEER, ItemID.ROPE)));
        assertEquals(3, (int) kit.get(ItemID.BEER));
    }

    @Test
    public void kitItemsAreKeptWhileTheirStepIsNear() {
        assertTrue(Ledger.keep(route, F2pRoute.SMELT_BRONZE_BAR).containsAll(Set.of(ItemID.BEER, ItemID.ROPE)));
    }

    /** Verifier finding 2026-12-21: Goblin Diplomacy's gold bar took a slot the bones needed, forever. */
    @Test
    public void unusedQuestRewardsMayBeBankedForRoom() {
        for (int reward : List.of(ItemID.GOLD_BAR, ItemID.GOLD_RING, ItemID.EMERALD, ItemID.AIR_TALISMAN)) {
            org.junit.Assert.assertTrue(String.valueOf(reward), Ledger.ITEMS.contains(reward));
        }
    }

    @Test
    public void piratesTreasureKeepsRoomForTheCasketAndItsReward() {
        // A real run reached the Falador Park dig with 28 of 28 slots full.
        String step = F2pRoute.questId(net.runelite.api.Quest.PIRATES_TREASURE);

        assertEquals(2, Ledger.slotsNeeded(step, id -> 0));
        assertEquals(0, Ledger.slotsNeeded(step, id -> id == ItemID.GOLD_RING || id == ItemID.EMERALD ? 1 : 0));
    }

    @Test
    public void junkIsNothingTheRouteUses() {
        for (int junk : Ledger.JUNK) {
            assertFalse(String.valueOf(junk), Ledger.ITEMS.contains(junk));
        }
    }

    @Test
    public void leftoversDroppedAfterTheirQuestAreNothingTheRouteUses() {
        for (int leftover : Ledger.DROP_AFTER.keySet()) {
            assertFalse(String.valueOf(leftover), Ledger.ITEMS.contains(leftover));
        }
    }

    @Test
    public void misthalinMysteryReservesRoomForTheIsland() {
        assertEquals(Ledger.MISTHALIN_ROOM, Ledger.slotsNeeded(
                F2pRoute.questId(net.runelite.api.Quest.MISTHALIN_MYSTERY), id -> 0));
    }

    /** Run 2026-12-22: with a full inventory no bone was picked up, so Prayer got nothing out of 115 kills. */
    @Test
    public void meleeTrainingHasRoomForBonesAndFeathers() {
        assertEquals(7, Ledger.slotsNeeded(F2pRoute.MELEE_20, id -> 0));
        // At the giant frogs two big bones a round are buried before the next fight.
        assertEquals(3, Ledger.slotsNeeded(F2pRoute.MELEE_30, id -> 0));
        assertFalse(Ledger.keep(route, F2pRoute.MELEE_20).contains(ItemID.UNCUT_RUBY));
    }

    /** Its Quest Helper: bowl, mind bomb, lobster pot, silk, hammer, 3 planks, 90 nails, 10,000 for the map and 2,000 for the ship. */
    @Test
    public void dragonSlayersKitHoldsEverythingItsQuestHelperAsksForAndFood() {
        Map<Integer, Integer> kit = Ledger.KITS.get("quest-dragon-slayer-i");

        for (int id : new int[] {ItemID.BOWL_UNFIRED, ItemID.WIZARDS_MIND_BOMB, ItemID.LOBSTER_POT, ItemID.SILK, ItemID.HAMMER}) {
            assertEquals(1, (int) kit.get(id));
        }
        assertEquals(3, (int) kit.get(ItemID.WOODPLANK));
        assertEquals(90, (int) kit.get(ItemID.NAILS));
        assertEquals(12_000, (int) kit.get(ItemID.COINS));
        assertTrue(kit.get(ItemID.LOBSTER) > 0);
        int slots = kit.entrySet().stream()
                .mapToInt(e -> e.getKey() == ItemID.COINS || e.getKey() == ItemID.NAILS ? 1 : e.getValue()).sum();
        assertTrue("room for the map pieces, a key and the shield: " + slots, slots <= 28 - 5);
    }

    /** Ice warriors (57) and ice giants (53) attack on the way to the blurite. */
    @Test
    public void theKnightsSwordTakesFoodAlong() {
        assertTrue(Ledger.KITS.get("quest-the-knights-sword").getOrDefault(ItemID.COOKED_MEAT, 0) >= 10);
    }
}
