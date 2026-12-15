package net.runelite.client.plugins.microbot.f2pascent;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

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

    /** Training has no executor yet, so an unattended run stops there instead of skipping it. */
    @Test
    public void trainingStepsHaveNoExecutorYet() {
        Map<String, StepExecutor> executors = StepExecutors.create();
        for (Step step : F2pRoute.build()) {
            if (step.getKind() == Step.Kind.TRAIN) {
                assertFalse(step.getId(), executors.containsKey(step.getId()));
            }
        }
    }
}
