package net.runelite.client.plugins.microbot.f2pascent;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;

import java.time.Instant;
import java.util.List;
import net.runelite.client.plugins.microbot.util.death.Rs2Death;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

public class GraveCollectorTest {
    private final Step step = new Step(F2pRoute.MELEE_20, "Melee", Step.Kind.TRAIN, Requirements.bankKnown(), List.of());
    private final AccountState account = AccountState.builder().build();
    private final GraveCollector collector = new GraveCollector();
    private Instant died;
    private boolean grave;
    private boolean collectable = true;
    private boolean inDeathsOffice;
    private int wilderness;
    private MockedStatic<Rs2Death> death;
    private MockedStatic<Rs2Inventory> inventory;

    @Before
    public void setUp() {
        inventory = Mockito.mockStatic(Rs2Inventory.class);
        death = Mockito.mockStatic(Rs2Death.class);
        death.when(Rs2Death::getLastDeathTime).thenAnswer(i -> died);
        death.when(Rs2Death::hasGrave).thenAnswer(i -> grave);
        death.when(Rs2Death::isInDeathsOffice).thenAnswer(i -> inDeathsOffice);
        death.when(Rs2Death::getDeathWildernessLevel).thenAnswer(i -> wilderness);
        death.when(Rs2Death::clearDeathState).thenAnswer(i -> died = null);
        // As the real one: with no fee it answers false even though the grave was emptied.
        death.when(() -> Rs2Death.recoverItems(anyInt())).thenAnswer(i -> {
            grave = !collectable;
            return false;
        });
    }

    @After
    public void tearDown() {
        death.close();
        inventory.close();
    }

    private void die(int second) {
        died = Instant.ofEpochSecond(second);
        grave = true;
    }

    @Test
    public void withoutADeathNothingIsDue() {
        assertFalse(collector.due(step, account));
    }

    @Test
    public void theGraveIsEmptiedOnceAndOnlyFreeItemsAreTaken() {
        die(1);

        assertTrue(collector.due(step, account));
        assertEquals("Emptied the grave", collector.make(step, account));

        assertFalse(collector.due(step, account));
        death.verify(() -> Rs2Death.recoverItems(0));
    }

    @Test
    public void aGraveThatCannotBeEmptiedIsLeftAfterThreeTries() {
        collectable = false;
        die(1);

        for (int attempt = 0; attempt < GraveCollector.MAX_FAILED_ATTEMPTS; attempt++) {
            assertTrue(collector.due(step, account));
            collector.make(step, account);
            assertTrue(collector.missed());
        }

        assertFalse(collector.due(step, account));
    }

    @Test
    public void dyingAgainOnTheWayLeavesTheGraveSoItDoesNotLoop() {
        collectable = false;
        die(1);
        assertTrue(collector.due(step, account));
        collector.make(step, account);

        die(2);

        assertFalse(collector.due(step, account));
        assertFalse(collector.due(step, account));
    }

    @Test
    public void aLaterDeathAfterACollectedGraveIsCollectedToo() {
        die(1);
        collector.due(step, account);
        collector.make(step, account);
        die(2);

        assertTrue(collector.due(step, account));
        assertEquals("Emptied the grave", collector.make(step, account));
    }

    @Test
    public void inDeathsDomainItWaitsInsteadOfUsingUpItsTries() {
        die(1);
        inDeathsOffice = true;

        for (int tick = 0; tick < 10; tick++) {
            assertTrue(collector.due(step, account));
            collector.make(step, account);
        }

        inDeathsOffice = false;
        assertTrue(collector.due(step, account));
        assertEquals("Emptied the grave", collector.make(step, account));
    }

    @Test
    public void aStayInDeathsDomainThatNeverEndsIsGivenUp() {
        die(1);
        inDeathsOffice = true;

        for (int tick = 0; tick < GraveCollector.MAX_DOMAIN_TICKS; tick++) {
            assertTrue(collector.due(step, account));
            collector.make(step, account);
        }

        assertFalse(collector.due(step, account));
    }

    /** The varbit is briefly zero during the second death; that is no emptied grave. */
    @Test
    public void aSecondDeathDuringTheWalkIsNotForgotten() {
        die(1);
        assertTrue(collector.due(step, account));
        death.when(() -> Rs2Death.recoverItems(anyInt())).thenAnswer(i -> {
            die(2);
            grave = false;
            return false;
        });

        assertEquals("Died again on the way to the grave", collector.make(step, account));

        death.verify(Rs2Death::clearDeathState, Mockito.never());
        grave = true;
        assertFalse(collector.due(step, account));
    }

    @Test
    public void aFullInventoryIsNamedAsTheReason() {
        inventory.when(Rs2Inventory::isFull).thenReturn(true);
        collectable = false;
        die(1);
        collector.due(step, account);

        assertEquals("Could not empty the grave, inventory full (1/3)", collector.make(step, account));
    }

    @Test
    public void aWildernessGraveIsLeft() {
        die(1);
        wilderness = 20;

        assertFalse(collector.due(step, account));
    }
}
