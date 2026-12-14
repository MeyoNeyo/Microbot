package net.runelite.client.plugins.microbot.f2pascent;

import static org.junit.Assert.assertEquals;

import java.util.Map;
import net.runelite.api.gameval.ItemID;
import org.junit.Test;

public class ItemOwnedTest {
    private final Requirement sixClay = Requirements.itemOwned(ItemID.CLAY, 6, "Clay");

    private static AccountState state(int inventory, int bank, boolean bankKnown) {
        return AccountState.builder()
                .inventory(Map.of(ItemID.CLAY, inventory))
                .bank(Map.of(ItemID.CLAY, bank))
                .bankKnown(bankKnown)
                .build();
    }

    @Test
    public void countsInventoryPlusBank() {
        assertEquals(Check.MET, sixClay.check(state(2, 4, true)).getCheck());
    }

    @Test
    public void shortfallWithKnownBankIsMissing() {
        Outcome outcome = sixClay.check(state(2, 3, true));

        assertEquals(Check.MISSING, outcome.getCheck());
        assertEquals("Clay 5/6", outcome.getDetail());
    }

    @Test
    public void shortInventoryWithUnknownBankIsUnknown() {
        Outcome outcome = sixClay.check(state(2, 100, false));

        assertEquals(Check.UNKNOWN, outcome.getCheck());
        assertEquals("Clay 2/6 (bank not loaded yet)", outcome.getDetail());
    }

    @Test
    public void enoughInInventoryIsMetEvenWithUnknownBank() {
        assertEquals(Check.MET, sixClay.check(state(6, 0, false)).getCheck());
    }
}
