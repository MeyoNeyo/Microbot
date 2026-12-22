package net.runelite.client.plugins.microbot.f2pascent;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.OptionalInt;
import org.junit.Test;

public class TradeUnlockTest {
    private static final int TWENTY_HOURS = 20 * 60;

    private static AccountState.AccountStateBuilder ready() {
        return AccountState.builder().questPoints(10).totalLevel(100).playtimeMinutes(OptionalInt.of(TWENTY_HOURS));
    }

    @Test
    public void metWhenAllThreeRulesHold() {
        TradeUnlock.Result result = TradeUnlock.evaluate(ready().build());

        assertEquals(Check.MET, result.getCheck());
        assertFalse(result.isManual());
    }

    @Test
    public void missingWhenAnyRuleFails() {
        assertEquals(Check.MISSING, TradeUnlock.evaluate(ready().questPoints(9).build()).getCheck());
        assertEquals(Check.MISSING, TradeUnlock.evaluate(ready().totalLevel(99).build()).getCheck());
        assertEquals(Check.MISSING, TradeUnlock.evaluate(ready().playtimeMinutes(OptionalInt.of(TWENTY_HOURS - 1)).build()).getCheck());
    }

    @Test
    public void unknownWhenPlaytimeUnknownAndOtherRulesHold() {
        TradeUnlock.Result result = TradeUnlock.evaluate(ready().playtimeMinutes(OptionalInt.empty()).build());

        assertEquals(Check.UNKNOWN, result.getCheck());
        assertEquals("Hours played not read yet", result.getRules().get(2).getDetail());
    }

    @Test
    public void missingRuleBeatsUnknownPlaytime() {
        AccountState state = ready().questPoints(3).playtimeMinutes(OptionalInt.empty()).build();

        assertEquals(Check.MISSING, TradeUnlock.evaluate(state).getCheck());
    }

    @Test
    public void manualConfirmationWins() {
        AccountState fresh = AccountState.builder().tradeConfirmedManually(true).build();

        TradeUnlock.Result result = TradeUnlock.evaluate(fresh);

        assertEquals(Check.MET, result.getCheck());
        assertTrue(result.isManual());
        assertEquals(Check.MET, Requirements.tradeUnlocked().check(fresh).getCheck());
    }

    @Test
    public void onceMetItStaysMetWithoutAReading() {
        AccountState state = AccountState.builder().tradeUnlockedBefore(true).build();

        assertEquals(Check.MET, TradeUnlock.evaluate(state).getCheck());
        assertFalse(TradeUnlock.evaluate(state).isManual());
    }

    @Test
    public void rulesReportProgress() {
        AccountState state = AccountState.builder().questPoints(7).totalLevel(85).playtimeMinutes(OptionalInt.of(750)).build();

        TradeUnlock.Result result = TradeUnlock.evaluate(state);

        assertEquals("QP 7/10", result.getRules().get(0).getDetail());
        assertEquals("Total level 85/100", result.getRules().get(1).getDetail());
        assertEquals("Hours 12:30/20", result.getRules().get(2).getDetail());
    }
}
