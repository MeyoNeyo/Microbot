package net.runelite.client.plugins.microbot.f2pascent;

import static org.junit.Assert.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;

import java.util.List;
import java.util.function.BooleanSupplier;
import net.runelite.client.plugins.microbot.util.Global;
import net.runelite.client.plugins.microbot.util.bank.Rs2Bank;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

public class BankSnapshotExecutorTest {
    private final Step step = F2pRoute.build().get(0);
    private final BankSnapshotExecutor executor = new BankSnapshotExecutor();
    private MockedStatic<Rs2Bank> bank;
    private MockedStatic<Global> global;

    @Before
    public void setUp() {
        bank = Mockito.mockStatic(Rs2Bank.class);
        bank.when(Rs2Bank::closeBank).thenReturn(true);
        global = Mockito.mockStatic(Global.class);
        // One look at the condition stands in for waiting it out.
        global.when(() -> Global.sleepUntil(any(BooleanSupplier.class), anyInt()))
                .thenAnswer(invocation -> invocation.<BooleanSupplier>getArgument(0).getAsBoolean());
    }

    @After
    public void tearDown() {
        global.close();
        bank.close();
    }

    @Test
    public void walksToTheNearestBankWhileTheBankIsClosed() {
        bank.when(Rs2Bank::walkToBankAndUseBank).thenReturn(true);

        assertEquals(StepExecutor.Result.WORKING, executor.execute(step));
        bank.verify(Rs2Bank::walkToBankAndUseBank, times(1));
    }

    @Test
    public void openBankWithoutSnapshotIsNotDone() {
        bank.when(Rs2Bank::isOpen).thenReturn(true);

        assertEquals(StepExecutor.Result.WORKING, executor.execute(step));
        bank.verify(Rs2Bank::closeBank, never());
    }

    @Test
    public void doneOnceTheSnapshotIsObservedAndTheBankIsClosed() {
        bank.when(Rs2Bank::isOpen).thenReturn(true);
        bank.when(Rs2Bank::hasBankMirrorSnapshot).thenReturn(false, true);

        assertEquals(StepExecutor.Result.DONE, executor.execute(step));
        bank.verify(Rs2Bank::closeBank, times(1));
    }

    @Test
    public void existingSnapshotIsDoneWithoutWalking() {
        bank.when(Rs2Bank::hasBankMirrorSnapshot).thenReturn(true);

        assertEquals(StepExecutor.Result.DONE, executor.execute(step));
        bank.verify(Rs2Bank::walkToBankAndUseBank, never());
    }

    @Test
    public void failsAfterThreeFailedAttemptsInARow() {
        bank.when(Rs2Bank::walkToBankAndUseBank).thenReturn(false);

        List<StepExecutor.Result> results = List.of(executor.execute(step), executor.execute(step), executor.execute(step));

        assertEquals(List.of(StepExecutor.Result.WORKING, StepExecutor.Result.WORKING, StepExecutor.Result.FAILED), results);
        assertEquals("Could not reach or open the nearest bank (3/3)", executor.status());
    }

    @Test
    public void givingUpWithTheBankOpenClosesTheBank() {
        bank.when(Rs2Bank::isOpen).thenReturn(true);

        executor.execute(step);
        executor.execute(step);
        bank.verify(Rs2Bank::closeBank, never());

        assertEquals(StepExecutor.Result.FAILED, executor.execute(step));
        bank.verify(Rs2Bank::closeBank, times(1));
    }

    @Test
    public void anAttemptThatWorksResetsTheFailureCount() {
        bank.when(Rs2Bank::walkToBankAndUseBank).thenReturn(false, false, true, false, false);

        for (int call = 0; call < 5; call++) {
            assertEquals("call " + call, StepExecutor.Result.WORKING, executor.execute(step));
        }
    }
}
