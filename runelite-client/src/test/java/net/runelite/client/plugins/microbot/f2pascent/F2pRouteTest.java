package net.runelite.client.plugins.microbot.f2pascent;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.runelite.api.EquipmentInventorySlot;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import net.runelite.api.Skill;
import net.runelite.api.gameval.ItemID;
import org.junit.Test;

public class F2pRouteTest {
    private final List<Step> route = F2pRoute.build();

    /** What the ledger steps of quest block A collect for later quests. */
    private static final Map<Integer, Integer> LEDGER_A = Map.ofEntries(Map.entry(ItemID.BALL_OF_WOOL, 3),
            Map.entry(ItemID.ONION, 5), Map.entry(ItemID.GARLIC, 1), Map.entry(ItemID.REDBERRIES, 4),
            Map.entry(ItemID.PINK_SKIRT, 1), Map.entry(ItemID.POT_FLOUR, 1), Map.entry(ItemID.CLAY, 6),
            Map.entry(ItemID.SOFTCLAY, 1), Map.entry(ItemID.BUCKET_WATER, 1), Map.entry(ItemID.BUCKET_EMPTY, 1),
            Map.entry(ItemID.BEER, 4), Map.entry(ItemID.COPPER_ORE, 5),
            Map.entry(ItemID.TIN_ORE, 1));

    private static Map<Skill, Integer> allSkills(int level) {
        Map<Skill, Integer> levels = new EnumMap<>(Skill.class);
        for (Skill skill : Skill.values()) {
            levels.put(skill, level);
        }
        return levels;
    }

    private static Map<Quest, QuestState> finished(Quest... quests) {
        Map<Quest, QuestState> states = new HashMap<>();
        for (Quest quest : Quest.values()) {
            states.put(quest, QuestState.NOT_STARTED);
        }
        for (Quest quest : quests) {
            states.put(quest, QuestState.FINISHED);
        }
        return states;
    }

    private String currentId(AccountState state) {
        return Planner.plan(route, state).getCurrent().orElseThrow().getStep().getId();
    }

    @Test
    public void stepIdsAreUnique() {
        Set<String> ids = new HashSet<>();
        for (Step step : route) {
            assertTrue("duplicate id " + step.getId(), ids.add(step.getId()));
        }
    }

    @Test
    public void everyQuestStepIsDoneWhenItsQuestIsDone() {
        for (Step step : route) {
            if (step.getKind() == Step.Kind.QUEST) {
                assertTrue(step.getId(), step.getDone() instanceof Requirements.QuestDone);
                assertEquals(step.getTitle(), ((Requirements.QuestDone) step.getDone()).getQuest().getName());
            }
        }
    }

    @Test
    public void routeStartsByOpeningTheBank() {
        assertEquals(F2pRoute.BANK_SNAPSHOT, route.get(0).getId());
    }

    @Test
    public void accountWhoseBankWasNeverOpenedMustOpenItFirst() {
        AccountState state = AccountState.builder().quests(finished(Quest.COOKS_ASSISTANT)).levels(allSkills(1)).build();

        Plan.Current current = Planner.plan(route, state).getCurrent().orElseThrow();

        assertEquals(F2pRoute.BANK_SNAPSHOT, current.getStep().getId());
        assertEquals(new Outcome(Check.MISSING, "Bank not opened"), current.getProgress());
    }

    @Test
    public void onceTheBankIsKnownThePlanContinuesAtTheFirstUndoneQuest() {
        AccountState state = AccountState.builder().quests(finished(Quest.COOKS_ASSISTANT)).levels(allSkills(1))
                .bankKnown(true).build();

        Plan plan = Planner.plan(route, state);

        assertEquals("quest-rune-mysteries-1", plan.getCurrent().orElseThrow().getStep().getId());
        assertTrue(plan.getDone().stream().anyMatch(s -> s.getId().equals(F2pRoute.BANK_SNAPSHOT)));
    }

    @Test
    public void freshAccountWithKnownBankFirstPutsOnGear() {
        // Even with nothing to bank, an empty weapon and shield slot keep the starter-kit step open.
        AccountState fresh = AccountState.builder().quests(finished()).levels(allSkills(1)).bankKnown(true).build();

        assertEquals(F2pRoute.STARTER_KIT, currentId(fresh));
    }

    @Test
    public void afterQuestBlockAWithItsLedgerItemsAndMeleeTwentyBlockBStartsWithTheAshes() {
        AccountState state = AccountState.builder()
                .quests(finished(Quest.COOKS_ASSISTANT, Quest.SHEEP_SHEARER, Quest.X_MARKS_THE_SPOT,
                        Quest.RUNE_MYSTERIES, Quest.THE_RESTLESS_GHOST, Quest.ROMEO__JULIET,
                        Quest.PIRATES_TREASURE, Quest.MISTHALIN_MYSTERY))
                .levels(allSkills(20))
                .bankKnown(true)
                .bank(LEDGER_A)
                .build();

        assertEquals(F2pRoute.GATHER_ASHES, currentId(state));
    }

    @Test
    public void readinessGatePassesOnceDragonSlayerIsDoneEvenBelowTargets() {
        Quest[] all = route.stream()
                .filter(s -> s.getKind() == Step.Kind.QUEST)
                .map(s -> ((Requirements.QuestDone) s.getDone()).getQuest())
                .toArray(Quest[]::new);
        AccountState state = AccountState.builder().quests(finished(all)).levels(allSkills(30)).questPoints(44)
                .bankKnown(true).build();

        Plan plan = Planner.plan(route, state);

        assertTrue(plan.getCurrent().isEmpty());
        assertEquals(route.size(), plan.getDone().size());
    }

    @Test
    public void readinessGateBlocksDragonSlayerUntilTargetsAreMet() {
        Quest[] beforeDs1 = route.stream()
                .filter(s -> s.getKind() == Step.Kind.QUEST && !s.getId().equals("quest-dragon-slayer-i"))
                .map(s -> ((Requirements.QuestDone) s.getDone()).getQuest())
                .toArray(Quest[]::new);
        Map<Skill, Integer> levels = allSkills(40);
        levels.put(Skill.SMITHING, 30);
        AccountState state = AccountState.builder().quests(finished(beforeDs1)).levels(levels).questPoints(43)
                .bankKnown(true).build();

        Plan.Current current = Planner.plan(route, state).getCurrent().orElseThrow();

        assertEquals("ds1-readiness", current.getStep().getId());
        assertEquals(Check.MISSING, current.getProgress().getCheck());
        assertTrue(current.getProgress().getDetail(), current.getProgress().getDetail().contains("Smithing 30/34"));
    }

    @Test
    public void readinessGateAsksNoShieldAndTakesBoughtNailsAndBowlForTheirSkills() {
        Quest[] beforeDs1 = route.stream()
                .filter(s -> s.getKind() == Step.Kind.QUEST && !s.getId().equals("quest-dragon-slayer-i"))
                .map(s -> ((Requirements.QuestDone) s.getDone()).getQuest())
                .toArray(Quest[]::new);
        Map<Skill, Integer> levels = allSkills(40);
        levels.put(Skill.SMITHING, 29);
        levels.put(Skill.CRAFTING, 5);
        AccountState.AccountStateBuilder account = AccountState.builder().quests(finished(beforeDs1)).levels(levels)
                .questPoints(43).bankKnown(true);

        // Duke Horacio only gives the anti-dragon shield once the quest has begun.
        assertEquals(Check.MET, step("ds1-readiness").getDone()
                .check(account.bank(Map.of(ItemID.NAILS, 90, ItemID.BOWL_UNFIRED, 1)).build()).getCheck());
        assertEquals("too few nails", Check.MISSING, step("ds1-readiness").getDone()
                .check(account.bank(Map.of(ItemID.NAILS, 89, ItemID.BOWL_UNFIRED, 1)).build()).getCheck());
        assertEquals("no bowl", Check.MISSING, step("ds1-readiness").getDone()
                .check(account.bank(Map.of(ItemID.NAILS, 90)).build()).getCheck());
    }

    private static AccountState.AccountStateBuilder freshFromTutorial() {
        return AccountState.builder().quests(finished()).levels(allSkills(1)).bankKnown(true)
                .inventory(Map.of(ItemID.BRONZE_SWORD, 1, ItemID.WOODEN_SHIELD, 1, ItemID.POT_EMPTY, 1,
                        ItemID.BUCKET_EMPTY, 1, ItemID.BRONZE_AXE, 1, ItemID.TINDERBOX, 1));
    }

    @Test
    public void freshAccountGearsUpAndBanksBeforeTheFirstQuest() {
        Plan.Current current = Planner.plan(route, freshFromTutorial().build()).getCurrent().orElseThrow();

        assertEquals(F2pRoute.STARTER_KIT, current.getStep().getId());
        assertEquals(Check.MISSING, current.getProgress().getCheck());
        assertTrue(current.getProgress().getDetail(),
                current.getProgress().getDetail().contains("wear bronze sword, wear wooden shield, bank 4 items"));
    }

    @Test
    public void gearWornAndOnlyCarryItemsLeftMovesOnToTheFirstQuestPart() {
        AccountState state = freshFromTutorial()
                .equipment(Map.of(EquipmentInventorySlot.WEAPON, ItemID.BRONZE_SWORD,
                        EquipmentInventorySlot.SHIELD, ItemID.WOODEN_SHIELD))
                .inventory(Map.of(ItemID.POT_EMPTY, 1, ItemID.BUCKET_EMPTY, 1, ItemID.COINS, 25))
                .build();

        assertEquals("quest-rune-mysteries-1", currentId(state));
    }

    @Test
    public void wornButStillCarryingStarterItemsIsNotDone() {
        AccountState state = freshFromTutorial()
                .equipment(Map.of(EquipmentInventorySlot.WEAPON, ItemID.BRONZE_SWORD,
                        EquipmentInventorySlot.SHIELD, ItemID.WOODEN_SHIELD))
                .build();

        assertEquals(F2pRoute.STARTER_KIT, currentId(state));
    }

    @Test
    public void onceABlockAQuestIsStartedTheStarterKitStaysPassed() {
        // Inventory still holds the whole starter kit, but a started quest means the route is past it.
        Map<Quest, QuestState> quests = finished();
        quests.put(Quest.COOKS_ASSISTANT, QuestState.IN_PROGRESS);

        assertEquals("quest-rune-mysteries-1", currentId(freshFromTutorial().quests(quests).build()));
    }

    @Test
    public void questPartIsDoneAtItsStageAndWhenTheQuestIsFinished() {
        Requirement part = Requirements.questStage(Quest.RUNE_MYSTERIES, 3, "Sedridor package");
        Map<Quest, QuestState> started = finished();
        started.put(Quest.RUNE_MYSTERIES, QuestState.IN_PROGRESS);

        assertEquals(Check.UNKNOWN, part.check(AccountState.builder().quests(started).build()).getCheck());
        assertEquals(new Outcome(Check.MISSING, "Rune Mysteries: Sedridor package (stage 2/3)"),
                part.check(AccountState.builder().quests(started).questStages(Map.of(Quest.RUNE_MYSTERIES, 2)).build()));
        assertEquals(Check.MET,
                part.check(AccountState.builder().quests(started).questStages(Map.of(Quest.RUNE_MYSTERIES, 3)).build()).getCheck());
        assertEquals(Check.MET, part.check(AccountState.builder().quests(finished(Quest.RUNE_MYSTERIES)).build()).getCheck());
    }

    @Test
    public void questPartsAreSkippedOnceReachedSoTheRouteInterleavesQuests() {
        Map<Quest, QuestState> quests = finished();
        quests.put(Quest.RUNE_MYSTERIES, QuestState.IN_PROGRESS);
        quests.put(Quest.THE_RESTLESS_GHOST, QuestState.IN_PROGRESS);
        AccountState state = freshFromTutorial().quests(quests)
                .questStages(Map.of(Quest.RUNE_MYSTERIES, 1, Quest.THE_RESTLESS_GHOST, 1, Quest.X_MARKS_THE_SPOT, 0,
                        Quest.PIRATES_TREASURE, 0))
                .build();

        assertEquals("quest-cooks-assistant-items", currentId(state));
    }

    /** Lumbridge trip in progress: Rune Mysteries and The Restless Ghost at their first stage. */
    private static AccountState.AccountStateBuilder handingIn(Map<Quest, QuestState> quests, Map<Quest, Integer> stages,
            Map<Integer, Integer> inventory) {
        Map<Quest, Integer> allStages = new HashMap<>(stages);
        allStages.put(Quest.RUNE_MYSTERIES, 1);
        allStages.put(Quest.THE_RESTLESS_GHOST, 1);
        quests.put(Quest.RUNE_MYSTERIES, QuestState.IN_PROGRESS);
        quests.put(Quest.THE_RESTLESS_GHOST, QuestState.IN_PROGRESS);
        return AccountState.builder().quests(quests).levels(allSkills(1)).bankKnown(true)
                .questStages(allStages).inventory(inventory);
    }

    @Test
    public void cooksHandInUsingTheItemsUpDoesNotSendTheRouteBackToGatherThem() {
        Map<Quest, QuestState> quests = finished();
        quests.put(Quest.COOKS_ASSISTANT, QuestState.IN_PROGRESS);
        quests.put(Quest.SHEEP_SHEARER, QuestState.IN_PROGRESS);
        AccountState state = handingIn(quests, Map.of(Quest.SHEEP_SHEARER, 1),
                Map.of(ItemID.POT_FLOUR, 3, ItemID.WOOL, 20, ItemID.COINS, 20)).build();

        assertEquals("quest-cooks-assistant", currentId(state));
    }

    @Test
    public void spinningHalfTheWoolDoesNotSendTheRouteBackToShear() {
        Map<Quest, QuestState> quests = finished(Quest.COOKS_ASSISTANT);
        quests.put(Quest.SHEEP_SHEARER, QuestState.IN_PROGRESS);
        AccountState state = handingIn(quests, Map.of(Quest.SHEEP_SHEARER, 1),
                Map.of(ItemID.POT_FLOUR, 3, ItemID.WOOL, 12, ItemID.BALL_OF_WOOL, 8)).build();

        assertEquals("quest-sheep-shearer", currentId(state));
    }

    @Test
    public void fredTakingTheBallsDoesNotSendTheRouteBackToShear() {
        Map<Quest, QuestState> quests = finished(Quest.COOKS_ASSISTANT);
        quests.put(Quest.SHEEP_SHEARER, QuestState.IN_PROGRESS);
        AccountState state = handingIn(quests, Map.of(Quest.SHEEP_SHEARER, 9),
                Map.of(ItemID.POT_FLOUR, 3, ItemID.BALL_OF_WOOL, 12)).build();

        assertEquals("quest-sheep-shearer", currentId(state));
    }

    @Test
    public void millingThePotDoesNotSendTheRouteBackToBuyIt() {
        Map<Quest, QuestState> quests = finished(Quest.COOKS_ASSISTANT, Quest.SHEEP_SHEARER);
        AccountState empty = handingIn(quests, Map.of(),
                Map.of(ItemID.POT_EMPTY, 1, ItemID.WOOL, 3, ItemID.ONION, 5)).build();
        AccountState state = handingIn(quests, Map.of(),
                Map.of(ItemID.POT_FLOUR, 1, ItemID.WOOL, 3, ItemID.ONION, 5)).build();

        assertEquals(F2pRoute.MILL_FLOUR, currentId(empty));
        assertEquals(Check.MET, step(F2pRoute.BUY_POTS).getDone().check(state).getCheck());
        assertEquals(Check.MET, step(F2pRoute.MILL_FLOUR).getDone().check(state).getCheck());
    }

    @Test
    public void sheepShearerStageIsReadBecauseTheWoolPartUsesIt() {
        assertTrue(route.stream().flatMap(s -> AccountStateReader.questStages(s.getDone()))
                .anyMatch(stage -> stage.getQuest() == Quest.SHEEP_SHEARER));
    }

    @Test
    public void spadeIsBoughtBeforeTheXMarksDigs() {
        List<String> ids = route.stream().map(Step::getId).collect(java.util.stream.Collectors.toList());

        assertTrue(ids.indexOf(F2pRoute.BUY_SPADE) < ids.indexOf("quest-x-marks-the-spot-6"));
        assertTrue(ids.indexOf("quest-x-marks-the-spot-6") < ids.indexOf("quest-x-marks-the-spot"));
    }

    @Test
    public void blockAWithoutTheLedgerItemsSendsTheRouteToGatherThem() {
        AccountState state = AccountState.builder()
                .quests(finished(Quest.COOKS_ASSISTANT, Quest.SHEEP_SHEARER, Quest.X_MARKS_THE_SPOT,
                        Quest.RUNE_MYSTERIES, Quest.THE_RESTLESS_GHOST, Quest.ROMEO__JULIET,
                        Quest.PIRATES_TREASURE, Quest.MISTHALIN_MYSTERY))
                .levels(allSkills(20))
                .bankKnown(true)
                .build();

        // The first ledger item missing is the pots for the flour, bought after Cook's hand-in.
        assertEquals(F2pRoute.BUY_POTS, currentId(state));
    }

    @Test
    public void ledgerStepsStayDoneOnceTheQuestUsingThemIsStarted() {
        // Prince Ali started: its wool, onions, redberries and skirt may be used up already. Doric's
        // copper and plain clay are still banked: Prince Ali does not use them.
        Map<Quest, QuestState> quests = finished(Quest.COOKS_ASSISTANT, Quest.SHEEP_SHEARER, Quest.X_MARKS_THE_SPOT,
                Quest.RUNE_MYSTERIES, Quest.THE_RESTLESS_GHOST, Quest.ROMEO__JULIET,
                Quest.PIRATES_TREASURE, Quest.MISTHALIN_MYSTERY);
        quests.put(Quest.PRINCE_ALI_RESCUE, QuestState.IN_PROGRESS);
        AccountState state = AccountState.builder().quests(quests).levels(allSkills(20)).bankKnown(true)
                .bank(Map.of(ItemID.GARLIC, 1, ItemID.CLAY, 6, ItemID.COPPER_ORE, 4, ItemID.REDDYE, 1,
                        ItemID.HAMMER, 1)).build();

        assertEquals("quest-prince-ali-rescue", currentId(state));
    }

    @Test
    public void cooksItemsAndWoolAreGatheredInOneTripNorthBeforeHandingIn() {
        List<String> ids = route.stream().map(Step::getId).collect(java.util.stream.Collectors.toList());

        assertTrue(ids.indexOf("quest-cooks-assistant-items") < ids.indexOf("quest-sheep-shearer-wool"));
        assertTrue(ids.indexOf("quest-sheep-shearer-wool") < ids.indexOf("quest-cooks-assistant"));
        // Pots are bought beside the castle after Cook's hand-in, so the trip north has room.
        assertTrue(ids.indexOf("quest-cooks-assistant") < ids.indexOf(F2pRoute.BUY_POTS));
        assertTrue(ids.indexOf(F2pRoute.BUY_POTS) < ids.indexOf("quest-sheep-shearer"));
        assertTrue(ids.indexOf("quest-sheep-shearer") < ids.indexOf(F2pRoute.GATHER_WOOL));
        assertTrue(ids.indexOf(F2pRoute.GATHER_ONIONS) < ids.indexOf(F2pRoute.MILL_FLOUR));
        assertTrue(ids.indexOf(F2pRoute.MILL_FLOUR) < ids.indexOf(F2pRoute.DROP_SHEARS));
        assertTrue(ids.indexOf(F2pRoute.DROP_SHEARS) < ids.indexOf(F2pRoute.SPIN_WOOL));
        assertTrue(ids.indexOf(F2pRoute.SPIN_WOOL) < ids.indexOf("quest-the-restless-ghost-3"));
    }

    @Test
    public void varrockBanksTheLedgerItemsBeforeMiningClay() {
        List<String> ids = route.stream().map(Step::getId).collect(java.util.stream.Collectors.toList());

        assertTrue(ids.indexOf("quest-pirates-treasure-3") < ids.indexOf(F2pRoute.BANK_FOR_CLAY));
        assertTrue(ids.indexOf(F2pRoute.BANK_FOR_CLAY) < ids.indexOf(F2pRoute.GATHER_CLAY));
    }

    @Test
    public void varrockBankStepIsDoneWithThePickaxeAndNoLedgerItemsCarried() {
        Step bank = route.stream().filter(s -> s.getId().equals(F2pRoute.BANK_FOR_CLAY)).findFirst().orElseThrow();
        AccountState ready = AccountState.builder().quests(finished()).bankKnown(true)
                .inventory(Map.of(ItemID.BRONZE_PICKAXE, 1, ItemID.SPADE, 1)).build();
        AccountState stillCarrying = AccountState.builder().quests(finished()).bankKnown(true)
                .inventory(Map.of(ItemID.BRONZE_PICKAXE, 1, ItemID.ONION, 5)).build();

        assertEquals(Check.MET, bank.getDone().check(ready).getCheck());
        assertEquals(Check.MISSING, bank.getDone().check(stillCarrying).getCheck());
    }

    @Test
    public void cooksItemsPartIsDoneWithTheItemsCarriedOrTheQuestFinished() {
        Step items = route.stream().filter(s -> s.getId().equals("quest-cooks-assistant-items")).findFirst().orElseThrow();
        AccountState carrying = AccountState.builder().quests(finished())
                .inventory(Map.of(ItemID.EGG, 1, ItemID.BUCKET_MILK, 1, ItemID.POT_FLOUR, 1)).build();
        AccountState eggOnly = AccountState.builder().quests(finished()).inventory(Map.of(ItemID.EGG, 1)).build();

        assertEquals(Check.MET, items.getDone().check(carrying).getCheck());
        assertEquals(Check.MISSING, items.getDone().check(eggOnly).getCheck());
        assertEquals(Check.MET, items.getDone().check(AccountState.builder()
                .quests(finished(Quest.COOKS_ASSISTANT)).build()).getCheck());
    }

    private List<String> ids() {
        return route.stream().map(Step::getId).collect(java.util.stream.Collectors.toList());
    }

    private Step step(String id) {
        return route.stream().filter(s -> s.getId().equals(id)).findFirst().orElseThrow();
    }

    @Test
    public void beersAndBucketsAreTakenInVarrockBeforeTheBankBeforeTheClay() {
        List<String> ids = ids();

        assertTrue(ids.indexOf("quest-pirates-treasure-3") < ids.indexOf(F2pRoute.BUY_BEERS));
        assertTrue(ids.indexOf(F2pRoute.BUY_BEERS) < ids.indexOf(F2pRoute.GATHER_BUCKETS));
        assertTrue(ids.indexOf(F2pRoute.GATHER_BUCKETS) < ids.indexOf(F2pRoute.FILL_BUCKETS));
        assertTrue(ids.indexOf(F2pRoute.FILL_BUCKETS) < ids.indexOf(F2pRoute.BANK_FOR_CLAY));
        assertTrue(ids.indexOf(F2pRoute.GATHER_CLAY) < ids.indexOf(F2pRoute.MAKE_SOFT_CLAY));
    }

    @Test
    public void makingSoftClayDoesNotSendTheRouteBackToTheMineOrTheSink() {
        Map<Integer, Integer> afterSoftClay = new HashMap<>(LEDGER_A);
        AccountState state = AccountState.builder().quests(finished()).bankKnown(true).inventory(afterSoftClay).build();

        assertEquals(Check.MET, step(F2pRoute.GATHER_CLAY).getDone().check(state).getCheck());
        assertEquals(Check.MET, step(F2pRoute.FILL_BUCKETS).getDone().check(state).getCheck());
        assertEquals(Check.MET, step(F2pRoute.GATHER_BUCKETS).getDone().check(state).getCheck());
        assertEquals(Check.MET, step(F2pRoute.MAKE_SOFT_CLAY).getDone().check(state).getCheck());
    }

    @Test
    public void afterTheTreasureMapTheBeersAreNext() {
        Map<Quest, QuestState> quests = finished(Quest.COOKS_ASSISTANT, Quest.SHEEP_SHEARER, Quest.X_MARKS_THE_SPOT,
                Quest.ROMEO__JULIET);
        quests.put(Quest.RUNE_MYSTERIES, QuestState.IN_PROGRESS);
        quests.put(Quest.THE_RESTLESS_GHOST, QuestState.IN_PROGRESS);
        quests.put(Quest.PIRATES_TREASURE, QuestState.IN_PROGRESS);
        AccountState state = AccountState.builder().quests(quests).levels(allSkills(5)).bankKnown(true)
                .questStages(Map.of(Quest.RUNE_MYSTERIES, 5, Quest.THE_RESTLESS_GHOST, 4, Quest.PIRATES_TREASURE, 3))
                .inventory(Map.of(ItemID.SPADE, 1, ItemID.GARLIC, 1))
                .bank(Map.of(ItemID.POT_FLOUR, 3, ItemID.BALL_OF_WOOL, 3, ItemID.ONION, 5))
                .build();

        assertEquals(F2pRoute.BUY_BEERS, currentId(state));
    }

    @Test
    public void dyesAndRopeComeFromDraynorBeforePrinceAli() {
        List<String> ids = ids();

        assertTrue(ids.indexOf(F2pRoute.MELEE_20) < ids.indexOf(F2pRoute.MAKE_YELLOW_DYE));
        assertTrue(ids.indexOf(F2pRoute.MAKE_YELLOW_DYE) < ids.indexOf(F2pRoute.MAKE_RED_DYE));
        assertTrue(ids.indexOf(F2pRoute.MAKE_RED_DYE) < ids.indexOf(F2pRoute.BUY_ROPE));
        assertTrue(ids.indexOf(F2pRoute.BUY_ROPE) < ids.indexOf("quest-prince-ali-rescue"));
    }

    @Test
    public void mixingTheRedDyeIntoOrangeKeepsTheRedDyeStepDone() {
        AccountState orange = AccountState.builder().quests(finished()).bankKnown(true)
                .inventory(Map.of(ItemID.ORANGEDYE, 1)).build();

        assertEquals(Check.MET, step(F2pRoute.MAKE_RED_DYE).getDone().check(orange).getCheck());
    }

    @Test
    public void impCatchersBeadsArePaidWithBigBones() {
        List<String> ids = ids();

        assertTrue(ids.indexOf(F2pRoute.FARM_BIG_BONES) < ids.indexOf(F2pRoute.SELL_BONES));
        assertTrue(ids.indexOf(F2pRoute.SELL_BONES) < ids.indexOf(F2pRoute.BUY_BEADS));
        assertTrue(ids.indexOf(F2pRoute.BUY_BEADS) < ids.indexOf("quest-imp-catcher"));
        assertTrue(ids.indexOf("quest-imp-catcher") < ids.indexOf("ds1-readiness"));
    }

    @Test
    public void theBeadsWaitForTheirCoinsAndAnOpenOfferCountsAsPaid() {
        Requirement coins = step(F2pRoute.BUY_BEADS).getRequires().get(0);
        AccountState.AccountStateBuilder poor = AccountState.builder().bankKnown(true).inventory(Map.of(ItemID.COINS, 1300));

        assertEquals(Check.MISSING, coins.check(poor.build()).getCheck());
        assertEquals(Check.MET, coins.check(poor.buyOffers(Set.of(ItemID.RED_BEAD)).build()).getCheck());
        assertEquals(Check.MET, coins.check(poor.buyOffers(Set.of()).bank(Map.of(ItemID.RED_BEAD, 1, ItemID.YELLOW_BEAD, 1,
                ItemID.BLACK_BEAD, 1)).build()).getCheck());
    }

    @Test
    public void theBonesAreSoldOnceTheirCoinsAreCollected() {
        Requirement sold = step(F2pRoute.SELL_BONES).getDone();
        AccountState.AccountStateBuilder state = AccountState.builder().bankKnown(true).quests(finished())
                .inventory(Map.of(ItemID.COINS, 6000));

        assertEquals(Check.MISSING, sold.check(state.bank(Map.of(ItemID.BIG_BONES, 1)).build()).getCheck());
        assertEquals(Check.MISSING, sold.check(state.bank(Map.of()).sellOffers(Set.of(ItemID.BIG_BONES)).build()).getCheck());
        assertEquals(Check.MET, sold.check(state.sellOffers(Set.of()).build()).getCheck());
        assertEquals("nothing was farmed yet", Check.MISSING, sold.check(state.inventory(Map.of()).build()).getCheck());
    }

    @Test
    public void theBeadsStepIsDoneWithAllFourBeadsOrImpCatcherFinished() {
        Step beads = step(F2pRoute.BUY_BEADS);
        AccountState three = AccountState.builder().quests(finished()).bankKnown(true)
                .inventory(Map.of(ItemID.RED_BEAD, 1, ItemID.YELLOW_BEAD, 1, ItemID.BLACK_BEAD, 1)).build();
        AccountState four = AccountState.builder().quests(finished()).bankKnown(true)
                .inventory(Map.of(ItemID.RED_BEAD, 1, ItemID.YELLOW_BEAD, 1, ItemID.BLACK_BEAD, 1,
                        ItemID.WHITE_BEAD, 1)).build();

        assertEquals(Check.MISSING, beads.getDone().check(three).getCheck());
        assertEquals(Check.MET, beads.getDone().check(four).getCheck());
        assertEquals(Check.MET, beads.getDone().check(AccountState.builder()
                .quests(finished(Quest.IMP_CATCHER)).build()).getCheck());
    }

    @Test
    public void copperAndTinAreMinedBesideTheRedberriesBeforeLeavingVarrock() {
        List<String> ids = ids();

        assertTrue(ids.indexOf(F2pRoute.GATHER_REDBERRIES) < ids.indexOf(F2pRoute.GATHER_COPPER));
        assertTrue(ids.indexOf(F2pRoute.GATHER_COPPER) < ids.indexOf(F2pRoute.GATHER_TIN));
        assertTrue(ids.indexOf(F2pRoute.GATHER_TIN) < ids.indexOf("quest-pirates-treasure"));
    }

    @Test
    public void smeltingTheBarKeepsDoricsCopperGathered() {
        AccountState state = AccountState.builder().quests(finished()).bankKnown(true)
                .bank(Map.of(ItemID.COPPER_ORE, 4, ItemID.BRONZE_BAR, 1)).build();

        assertEquals(Check.MET, step(F2pRoute.GATHER_COPPER).getDone().check(state).getCheck());
        assertEquals(Check.MET, step(F2pRoute.GATHER_TIN).getDone().check(state).getCheck());
        assertEquals(Check.MET, step(F2pRoute.SMELT_BRONZE_BAR).getDone().check(state).getCheck());
    }

    @Test
    public void princeAliIsPreparedInDraynorLumbridgeAndAlKharidRightBeforeIt() {
        List<String> ids = ids();
        int princeAli = ids.indexOf("quest-prince-ali-rescue");

        assertTrue(ids.indexOf(F2pRoute.MELEE_20) < ids.indexOf(F2pRoute.GATHER_ASHES));
        assertTrue(ids.indexOf(F2pRoute.GATHER_ASHES) < ids.indexOf(F2pRoute.MAKE_YELLOW_DYE));
        assertTrue(ids.indexOf(F2pRoute.BUY_ROPE) < ids.indexOf(F2pRoute.BUY_HAMMER));
        assertTrue(ids.indexOf(F2pRoute.BUY_HAMMER) < ids.indexOf(F2pRoute.SMELT_BRONZE_BAR));
        assertEquals(princeAli - 1, ids.indexOf(F2pRoute.SMELT_BRONZE_BAR));
    }

    /** The user's choice: an account that told the Gielinor Guide it is experienced cannot do Mudfoot's Big Adventure. */
    @Test
    public void theRouteEndsWithDragonSlayerAndLeavesMudfootOut() {
        List<String> ids = ids();

        assertEquals(-1, ids.indexOf("quest-mudfoots-big-adventure"));
        assertEquals(ids.size() - 1, ids.indexOf("quest-dragon-slayer-i"));
    }

    /** Run 2026-12-26: Hitpoints was 39 after Melee 40/40/40, and nothing trained the last level the gate asks for. */
    @Test
    public void hitpointsAreTrainedToWhatTheReadinessGateAsks() {
        List<String> ids = ids();
        Map<Skill, Integer> levels = allSkills(40);
        levels.put(Skill.HITPOINTS, 39);
        Requirement done = step(F2pRoute.HITPOINTS_40).getDone();

        assertEquals(ids.indexOf("ds1-readiness") - 1, ids.indexOf(F2pRoute.HITPOINTS_40));
        assertEquals(Check.MISSING, done.check(AccountState.builder().quests(finished()).levels(levels).build()).getCheck());
        assertEquals(Check.MET, done.check(AccountState.builder().quests(finished()).levels(allSkills(40)).build()).getCheck());
    }

    /** Nails, bowl and lobsters are used up along the way: that must not call the player out of Melzar's Maze. */
    @Test
    public void dragonSlayerUnderWayIsNotLeftForTheSuppliesItUsesUp() {
        Quest[] others = route.stream()
                .filter(s -> s.getKind() == Step.Kind.QUEST && !s.getId().equals("quest-dragon-slayer-i"))
                .map(s -> ((Requirements.QuestDone) s.getDone()).getQuest())
                .toArray(Quest[]::new);
        Map<Quest, QuestState> quests = finished(others);
        quests.put(Quest.DRAGON_SLAYER_I, QuestState.IN_PROGRESS);
        Map<Skill, Integer> levels = allSkills(40);
        levels.put(Skill.SMITHING, 29);
        AccountState state = AccountState.builder().quests(quests).levels(levels).questPoints(43).bankKnown(true)
                .inventory(Map.of(ItemID.COINS, 12_000)).build();

        assertEquals(Check.MET, step(F2pRoute.BUY_FIGHT_GEAR).getDone().check(state).getCheck());
        assertEquals(Check.MET, step("ds1-readiness").getDone().check(state).getCheck());
    }

    @Test
    public void blockBRunsAsTripsAfterPrinceAli() {
        List<String> ids = ids();
        List<String> trips = List.of("quest-prince-ali-rescue", F2pRoute.TRAIN_COOKING, "quest-ernest-the-chicken",
                "quest-vampyre-slayer", F2pRoute.TRAIN_MINING, F2pRoute.GATHER_IRON, F2pRoute.BUY_MED_HELM,
                "quest-dorics-quest", F2pRoute.BUY_WOAD, F2pRoute.BUY_CHAINBODY, F2pRoute.GATHER_CABBAGE,
                F2pRoute.WEAR_BKF_DISGUISE, "quest-black-knights-fortress", F2pRoute.MAKE_BLUE_DYE,
                F2pRoute.MAKE_ORANGE_DYE, "quest-goblin-diplomacy", "quest-demon-slayer", F2pRoute.BUY_EYE_OF_NEWT, "quest-witchs-potion",
                F2pRoute.COOK_BRUTUS_FOOD, "quest-the-ides-of-milk", F2pRoute.FARM_BIG_BONES, F2pRoute.SELL_BONES, F2pRoute.BUY_BEADS,
                F2pRoute.BUY_SANDWICH_ITEMS, F2pRoute.BUY_KNIGHTS_SWORD_ITEMS,
                F2pRoute.BUY_MEAT, F2pRoute.BUY_DRAGON_SLAYER_ITEMS, "quest-imp-catcher",
                F2pRoute.SAVE_BONES, F2pRoute.SELL_TRAINING_BONES, F2pRoute.BUY_FIGHT_GEAR, F2pRoute.MELEE_30, F2pRoute.COOK_FOOD, "quest-the-corsair-curse",
                "quest-below-ice-mountain",
                "quest-the-knights-sword", F2pRoute.MELEE_40);

        for (int i = 1; i < trips.size(); i++) {
            assertTrue(trips.get(i - 1) + " before " + trips.get(i),
                    ids.indexOf(trips.get(i - 1)) >= 0 && ids.indexOf(trips.get(i - 1)) < ids.indexOf(trips.get(i)));
        }
    }

    /** The user's rule: the gear goes first from the moment the coins and levels are there, and never before. */
    @Test
    public void theMithrilGearIsBoughtAsSoonAsItCanBe() {
        Requirement done = step(F2pRoute.BUY_GEAR).getDone();
        Map<Integer, Integer> rich = Map.of(ItemID.COINS, 4328);
        AccountState.AccountStateBuilder ready = AccountState.builder().bankKnown(true).levels(allSkills(20)).inventory(rich);

        assertEquals(Check.MISSING, done.check(ready.build()).getCheck());
        assertEquals("poor", Check.MET, done.check(ready.inventory(Map.of(ItemID.COINS, 4000)).build()).getCheck());
        assertEquals("too low", Check.MET, done.check(ready.inventory(rich).levels(allSkills(19)).build()).getCheck());
        // After two of the three, for what they cost at the most.
        assertEquals(Check.MISSING, done.check(ready.levels(allSkills(20)).inventory(Map.of(ItemID.COINS, 1428,
                ItemID.AMULET_OF_POWER, 1)).equipment(Map.of(EquipmentInventorySlot.WEAPON, ItemID.MITHRIL_SCIMITAR)).build()).getCheck());
        assertEquals(Check.MET, done.check(ready.inventory(Map.of(ItemID.COINS, 5000, ItemID.AMULET_OF_POWER, 1))
                .bank(Map.of(ItemID.MITHRIL_KITESHIELD, 1)).build()).getCheck());
    }

    /** Run of 2026-12-24T23-03-44: the coins were in the offer, so the route left before the scimitar was collected. */
    @Test
    public void anOpenOfferIsWaitedForAndCollected() {
        AccountState offered = AccountState.builder().bankKnown(true).levels(allSkills(20))
                .inventory(Map.of(ItemID.COINS, 3828)).buyOffers(Set.of(ItemID.MITHRIL_SCIMITAR)).build();

        assertEquals(Check.MISSING, step(F2pRoute.BUY_GEAR).getDone().check(offered).getCheck());
    }

    /** Run of 2026-12-24T22-44-50: Brutus was dead, and the route went for more food instead of telling Gillie. */
    @Test
    public void onceBrutusIsBeatenNoMoreFoodIsCookedForHim() {
        AccountState beaten = AccountState.builder().bankKnown(true)
                .quests(Map.of(Quest.THE_IDES_OF_MILK, QuestState.IN_PROGRESS))
                .questStages(Map.of(Quest.THE_IDES_OF_MILK, F2pRoute.BRUTUS_BEATEN)).build();

        assertEquals(Check.MET, step(F2pRoute.COOK_BRUTUS_FOOD).getDone().check(beaten).getCheck());
    }

    /** Run of 2026-12-24T22-11-10: eight pieces were eaten against Brutus; cooking more must wait until that fight is over. */
    @Test
    public void foodEatenInTheFightIsCookedAgainOnlyAfterALostOne() {
        Step cook = F2pRoute.build().stream().filter(s -> s.getId().equals(F2pRoute.COOK_BRUTUS_FOOD)).findFirst().orElseThrow();
        AccountState.AccountStateBuilder eaten = AccountState.builder().bankKnown(true)
                .inventory(Map.of(ItemID.COOKED_MEAT, F2pRoute.CORSAIR_FOOD - 1))
                .quests(Map.of(Quest.THE_IDES_OF_MILK, QuestState.IN_PROGRESS))
                .questStages(Map.of(Quest.THE_IDES_OF_MILK, F2pRoute.BRUTUS_BEATEN - 2));

        assertEquals(Check.MET, cook.getDone().check(eaten.inInstance(true).build()).getCheck());
        assertEquals(Check.MISSING, cook.getDone().check(eaten.inInstance(false).build()).getCheck());
    }

    /** Run of 2026-12-24: the cabbage was lost in a death during the quest, and never picked again. */
    @Test
    public void aCabbageLostDuringTheQuestIsPickedAgainUntilItIsUsed() {
        Step cabbage = F2pRoute.build().stream().filter(s -> s.getId().equals(F2pRoute.GATHER_CABBAGE)).findFirst().orElseThrow();
        AccountState.AccountStateBuilder started = AccountState.builder().bankKnown(true).inventory(Map.of()).equipment(Map.of()).bank(Map.of())
                .quests(Map.of(Quest.BLACK_KNIGHTS_FORTRESS, QuestState.IN_PROGRESS));

        assertEquals(Check.MISSING, cabbage.getDone().check(
                started.questStages(Map.of(Quest.BLACK_KNIGHTS_FORTRESS, 2)).build()).getCheck());
        assertEquals(Check.MET, cabbage.getDone().check(
                started.questStages(Map.of(Quest.BLACK_KNIGHTS_FORTRESS, 3)).build()).getCheck());
    }

    @Test
    public void whatDragonSlayerNeedsIsBoughtAsSoonAsItCanBePaid() {
        Requirement done = step(F2pRoute.BUY_DRAGON_SLAYER_ITEMS).getDone();
        AccountState.AccountStateBuilder account = AccountState.builder().bankKnown(true).quests(new java.util.HashMap<>(
                Map.of(Quest.DRAGON_SLAYER_I, QuestState.NOT_STARTED))).levels(allSkills(24));
        Map<Integer, Integer> bought = new java.util.HashMap<>(Map.of(ItemID.COINS, 6000, ItemID.BOWL_UNFIRED, 1,
                ItemID.WIZARDS_MIND_BOMB, 1, ItemID.LOBSTER_POT, 1, ItemID.SILK, 1, ItemID.WOODPLANK, 3, ItemID.NAILS, 90));

        assertEquals("poor", Check.MET, done.check(account.inventory(Map.of(ItemID.COINS, 1000)).build()).getCheck());
        assertEquals(Check.MISSING, done.check(account.inventory(Map.of(ItemID.COINS, 6000)).build()).getCheck());
        assertEquals(Check.MET, done.check(account.inventory(bought).build()).getCheck());
        bought.put(ItemID.NAILS, 30);
        assertEquals("too few nails", Check.MISSING, done.check(account.inventory(bought).build()).getCheck());
    }

    /** The training after it carries a few bones to bury: no reason to walk to the exchange again. */
    @Test
    public void theSavedBonesAreSoldOnceAndPayForAllTheGear() {
        Requirement saved = step(F2pRoute.SAVE_BONES).getDone();
        Requirement sold = step(F2pRoute.SELL_TRAINING_BONES).getDone();
        AccountState.AccountStateBuilder at = AccountState.builder().bankKnown(true).levels(allSkills(25)).quests(finished());

        assertEquals(Check.MISSING, saved.check(at.bank(Map.of(ItemID.BIG_BONES, 100, ItemID.COINS, 9000)).build()).getCheck());
        assertEquals(Check.MISSING, sold.check(at.build()).getCheck());
        assertEquals(Check.MET, saved.check(at.bank(Map.of(ItemID.BIG_BONES, 140)).build()).getCheck());
        assertEquals(Check.MISSING, sold.check(at.build()).getCheck());
        AccountState asNotes = at.bank(Map.of()).inventory(Map.of(ItemID.Cert.BIG_BONES, 140)).build();
        assertEquals("on the way to the exchange", Check.MET, saved.check(asNotes).getCheck());
        assertEquals(Check.MISSING, sold.check(asNotes).getCheck());
        AccountState offered = at.inventory(Map.of()).sellOffers(Set.of(ItemID.BIG_BONES)).build();
        assertEquals(Check.MET, saved.check(offered).getCheck());
        assertEquals(Check.MISSING, sold.check(offered).getCheck());
        AccountState paid = at.sellOffers(Set.of()).inventory(Map.of(ItemID.COINS, 45000, ItemID.BIG_BONES, 3)).build();
        assertEquals(Check.MET, saved.check(paid).getCheck());
        assertEquals(Check.MET, sold.check(paid).getCheck());
        assertEquals("before level 30", Check.MISSING, step(F2pRoute.BUY_FIGHT_GEAR).getDone().check(paid).getCheck());

        Map<Integer, Integer> bought = new java.util.HashMap<>();
        F2pRoute.FIGHT_GEAR_PRICES.keySet().forEach(id -> bought.put(id, id == ItemID.LOBSTER ? F2pRoute.LOBSTERS : 1));
        AccountState spent = at.inventory(Map.of(ItemID.COINS, 200)).bank(bought).build();
        for (String id : List.of(F2pRoute.SAVE_BONES, F2pRoute.SELL_TRAINING_BONES, F2pRoute.BUY_FIGHT_GEAR)) {
            assertEquals("the coins are spent: " + id, Check.MET, step(id).getDone().check(spent).getCheck());
        }
    }

    @Test
    public void buyingDoesNotWaitForTheTradeUnlock() {
        for (String id : List.of(F2pRoute.BUY_BEADS, F2pRoute.BUY_KNIGHTS_SWORD_ITEMS, F2pRoute.BUY_SANDWICH_ITEMS)) {
            assertTrue(id, step(id).getRequires().stream().noneMatch(needs -> needs instanceof Requirements.TradeUnlocked));
        }
    }

    @Test
    public void startingTheQuestsKeepsTheirGrandExchangeStepsDone() {
        Map<Quest, QuestState> quests = finished();
        quests.put(Quest.THE_KNIGHTS_SWORD, QuestState.IN_PROGRESS);
        quests.put(Quest.BELOW_ICE_MOUNTAIN, QuestState.IN_PROGRESS);
        AccountState state = AccountState.builder().quests(quests).bankKnown(true).build();

        assertEquals(Check.MET, step(F2pRoute.BUY_KNIGHTS_SWORD_ITEMS).getDone().check(state).getCheck());
        assertEquals(Check.MET, step(F2pRoute.BUY_SANDWICH_ITEMS).getDone().check(state).getCheck());
    }

    @Test
    public void cookingIsDoneWithTheLevelTheFoodAndABurntPiece() {
        Step cooking = step(F2pRoute.TRAIN_COOKING);
        Map<Skill, Integer> levels = allSkills(10);
        AccountState noBurnt = AccountState.builder().quests(finished()).levels(levels).bankKnown(true)
                .inventory(Map.of(ItemID.COOKED_MEAT, F2pRoute.FOOD_STOCK)).build();
        AccountState all = AccountState.builder().quests(finished()).levels(levels).bankKnown(true)
                .inventory(Map.of(ItemID.COOKED_MEAT, F2pRoute.FOOD_STOCK, ItemID.BURNT_MEAT, 1)).build();
        Map<Quest, QuestState> fed = finished();
        fed.put(Quest.VAMPYRE_SLAYER, QuestState.FINISHED);
        fed.put(Quest.WITCHS_POTION, QuestState.FINISHED);
        AccountState eatenAndUsed = AccountState.builder().quests(fed).levels(levels).bankKnown(true).build();

        assertEquals(Check.MISSING, cooking.getDone().check(noBurnt).getCheck());
        assertEquals(Check.MET, cooking.getDone().check(all).getCheck());
        assertEquals("eating the food and using the burnt meat does not undo it", Check.MET,
                cooking.getDone().check(eatenAndUsed).getCheck());
    }

    @Test
    public void dyeingTheGoblinMailKeepsEveryDyeStepDone() {
        AccountState dyed = AccountState.builder().quests(finished(Quest.PRINCE_ALI_RESCUE)).bankKnown(true)
                .inventory(Map.of(ItemID.GOBLIN_ARMOUR_DARKBLUE, 1, ItemID.GOBLIN_ARMOUR_ORANGE, 1)).build();

        for (String id : List.of(F2pRoute.BUY_WOAD, F2pRoute.MAKE_BLUE_DYE, F2pRoute.MAKE_ORANGE_DYE,
                F2pRoute.MAKE_RED_DYE)) {
            assertEquals(id, Check.MET, step(id).getDone().check(dyed).getCheck());
        }
    }

    @Test
    public void wearingTheDisguiseKeepsItsPurchasesDone() {
        AccountState worn = AccountState.builder().quests(finished()).bankKnown(true)
                .equipment(Map.of(EquipmentInventorySlot.HEAD, ItemID.BRONZE_MED_HELM,
                        EquipmentInventorySlot.BODY, ItemID.IRON_CHAINBODY)).build();

        for (String id : List.of(F2pRoute.BUY_MED_HELM, F2pRoute.BUY_CHAINBODY, F2pRoute.WEAR_BKF_DISGUISE)) {
            assertEquals(id, Check.MET, step(id).getDone().check(worn).getCheck());
        }
    }

    /** One step, so handing Traiborn the bones or Prysin the keys never makes an earlier step current. */
    @Test
    public void demonSlayerIsOneStepWithoutPartsToFallBackTo() {
        assertTrue(ids().stream().noneMatch(id -> id.startsWith("quest-demon-slayer-")));
    }

    /** Block A done with its ledger, melee 20 and the ashes: the Draynor dye trip of block B. */
    private static Map<Integer, Integer> draynorTrip(Map<Integer, Integer> changes) {
        Map<Integer, Integer> bank = new HashMap<>(LEDGER_A);
        bank.put(ItemID.ASHES, 1);
        changes.forEach((id, n) -> {
            if (n == 0) {
                bank.remove(id);
            } else {
                bank.put(id, n);
            }
        });
        return bank;
    }

    private AccountState blockADone(Map<Integer, Integer> bank) {
        return AccountState.builder()
                .quests(finished(Quest.COOKS_ASSISTANT, Quest.SHEEP_SHEARER, Quest.X_MARKS_THE_SPOT,
                        Quest.RUNE_MYSTERIES, Quest.THE_RESTLESS_GHOST, Quest.ROMEO__JULIET,
                        Quest.PIRATES_TREASURE, Quest.MISTHALIN_MYSTERY))
                .levels(allSkills(20)).bankKnown(true).bank(bank).build();
    }

    /** Verifier finding 2026-12-21: Aggie taking the onions sent the route back to Fred's farm. */
    @Test
    public void makingTheYellowDyesDoesNotSendTheRouteBackForOnions() {
        AccountState oneDye = blockADone(draynorTrip(Map.of(ItemID.ONION, 3, ItemID.YELLOWDYE, 1)));
        AccountState bothDyes = blockADone(draynorTrip(Map.of(ItemID.ONION, 1, ItemID.YELLOWDYE, 2)));

        assertEquals(F2pRoute.MAKE_YELLOW_DYE, currentId(oneDye));
        assertEquals(F2pRoute.MAKE_RED_DYE, currentId(bothDyes));
    }

    @Test
    public void makingTheRedDyeDoesNotSendTheRouteBackForRedberries() {
        AccountState state = blockADone(draynorTrip(Map.of(ItemID.ONION, 1, ItemID.YELLOWDYE, 2,
                ItemID.REDBERRIES, 2, ItemID.REDDYE, 1)));

        assertEquals(F2pRoute.BUY_ROPE, currentId(state));
    }


    /** Run of 2026-12-22: two soft clay left 5 plain clay, short of Doric's 6, while the step counted 7. */
    @Test
    public void tooMuchSoftClaySendsTheRouteBackForDoricsClay() {
        AccountState state = AccountState.builder().quests(finished()).bankKnown(true)
                .inventory(Map.of(ItemID.CLAY, 5, ItemID.SOFTCLAY, 2)).build();
        AccountState enough = AccountState.builder().quests(finished()).bankKnown(true)
                .inventory(Map.of(ItemID.CLAY, 6, ItemID.SOFTCLAY, 1)).build();

        assertEquals(Check.MISSING, step(F2pRoute.GATHER_CLAY).getDone().check(state).getCheck());
        assertEquals(Check.MET, step(F2pRoute.GATHER_CLAY).getDone().check(enough).getCheck());
    }
}
