package net.runelite.client.plugins.microbot.f2pascent;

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
}
