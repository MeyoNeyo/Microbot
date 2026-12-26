package net.runelite.client.plugins.microbot.f2pascent;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.Test;

public class StepExecutorsTest {
    @Test
    public void everyListedStepIdIsOnTheRouteAndHasAnExecutor() {
        Set<String> routeIds = F2pRoute.build().stream().map(Step::getId).collect(Collectors.toSet());

        for (Map.Entry<String, StepExecutor> entry : StepExecutors.create().entrySet()) {
            assertTrue("not a route step: " + entry.getKey(), routeIds.contains(entry.getKey()));
            assertNotNull(entry.getKey(), entry.getValue());
        }
    }

    @Test
    public void theBankSnapshotStepHasAnExecutor() {
        assertTrue(StepExecutors.create().get(F2pRoute.BANK_SNAPSHOT) instanceof BankSnapshotExecutor);
    }

    @Test
    public void everyQuestOfBlockAAndEachOfItsPartsRunsThroughTheQuestHelper() {
        Map<String, StepExecutor> executors = StepExecutors.create();
        for (Step step : F2pRoute.build()) {
            boolean blockA = StepExecutors.questOf(step).filter(F2pRoute.BLOCK_A::contains).isPresent();
            if (blockA) {
                assertTrue(step.getId(), executors.get(step.getId()) instanceof QuestHelperExecutor);
            }
        }
    }

    @Test
    public void everyGatherStepHasAnExecutor() {
        Map<String, StepExecutor> executors = StepExecutors.create();
        for (Step step : F2pRoute.build()) {
            if (step.getKind() == Step.Kind.GATHER) {
                assertNotNull(step.getId(), executors.get(step.getId()));
            }
        }
    }

    @Test
    public void theShearsAreDroppedNotGathered() {
        assertTrue(StepExecutors.create().get(F2pRoute.DROP_SHEARS) instanceof DropExecutor);
    }

    @Test
    public void theSpadeIsBoughtAtTheShop() {
        assertTrue(StepExecutors.create().get(F2pRoute.BUY_SPADE) instanceof ShopBuyExecutor);
    }

    @Test
    public void trainingStepsRunOnTheirTrainers() {
        Map<String, StepExecutor> executors = StepExecutors.create();
        Map<String, Class<?>> trainers = Map.of(F2pRoute.MELEE_20, TrainMeleeExecutor.class,
                F2pRoute.MELEE_30, TrainMeleeExecutor.class, F2pRoute.MELEE_40, TrainMeleeExecutor.class,
                F2pRoute.HITPOINTS_40, TrainMeleeExecutor.class,
                F2pRoute.SAVE_BONES, TrainMeleeExecutor.class,
                F2pRoute.TRAIN_COOKING, CookingTrainer.class,
                F2pRoute.COOK_FOOD, CookingTrainer.class, F2pRoute.COOK_BRUTUS_FOOD, CookingTrainer.class,
                F2pRoute.TRAIN_MINING, MiningTrainer.class);
        for (Step step : F2pRoute.build()) {
            if (step.getKind() == Step.Kind.TRAIN) {
                assertTrue(step.getId(), trainers.containsKey(step.getId()));
                assertTrue(step.getId(), trainers.get(step.getId()).isInstance(executors.get(step.getId())));
            }
        }
    }

    /**
     * Past Prince Ali every step runs by itself up to the Dragon Slayer readiness gate, and Dragon Slayer
     * too. Only Mudfoot's Big Adventure, after it, has no Quest Helper.
     */
    @Test
    public void everyStepAfterPrinceAliHasAnExecutor() {
        Map<String, StepExecutor> executors = StepExecutors.create();
        List<Step> route = F2pRoute.build();
        List<String> ids = route.stream().map(Step::getId).collect(java.util.stream.Collectors.toList());
        for (Step step : route.subList(ids.indexOf("quest-prince-ali-rescue"), ids.indexOf("ds1-readiness"))) {
            assertTrue(step.getId(), executors.containsKey(step.getId()));
        }
        assertTrue(executors.containsKey("quest-dragon-slayer-i"));
    }
}
