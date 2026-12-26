package net.runelite.client.plugins.microbot.f2pascent;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Map;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import net.runelite.client.plugins.microbot.util.Global;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

public class SafeStopTest {
    private boolean requested = true;
    private boolean loggedIn = true;
    private boolean inCombat;
    private int meals;
    private int runs;
    private boolean hungry;
    private final SafeStop stop = new SafeStop(() -> requested, () -> loggedIn, () -> inCombat, () -> loggedIn = false);
    private MockedStatic<Global> global;

    @Before
    public void setUp() {
        global = Mockito.mockStatic(Global.class);
        global.when(() -> Global.sleepUntil(Mockito.any(BooleanSupplier.class), Mockito.anyInt()))
                .thenAnswer(i -> i.<BooleanSupplier>getArgument(0).getAsBoolean());
    }

    @After
    public void tearDown() {
        global.close();
    }

    private F2pAscentRunner runner() {
        F2pAscentRunner runner = new F2pAscentRunner(new F2pAscentScript(), () -> Map.of(F2pRoute.BANK_SNAPSHOT, new StepExecutor() {
            @Override
            public Result execute(Step step) {
                runs++;
                return Result.WORKING;
            }

            @Override
            public String status() {
                return "";
            }
        }));
        runner.stopSafelyWith(stop);
        runner.eatWith(new Food() {
            @Override
            public boolean due() {
                return hungry;
            }

            @Override
            public String eat() {
                meals++;
                hungry = false;
                return "Ate";
            }
        });
        return runner;
    }

    private static Optional<F2pAscentScript.Snapshot> atTheBank() {
        AccountState account = AccountState.builder().bankKnown(false).build();
        return Optional.of(new F2pAscentScript.Snapshot(account, Planner.plan(F2pRoute.build(), account), TradeUnlock.evaluate(account)));
    }

    /** Run 2026-12-26T17-59-34: the client was killed beside the lesser demon, and the player died there. */
    @Test
    public void inAFightThePlayerEatsAndStaysLoggedInAndNothingNewIsStarted() {
        F2pAscentRunner runner = runner();
        inCombat = true;
        hungry = true;

        runner.act(atTheBank());
        runner.act(atTheBank());

        assertEquals(1, meals);
        assertEquals(0, runs);
        assertTrue(loggedIn);

        inCombat = false;
        runner.act(atTheBank());
        assertFalse("out of the fight he logs out", loggedIn);
    }

    @Test
    public void withoutARequestTheRouteGoesOn() {
        requested = false;
        runner().act(atTheBank());
        assertEquals(1, runs);
        assertTrue(loggedIn);
    }
}
