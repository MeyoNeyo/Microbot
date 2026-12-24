package net.runelite.client.plugins.microbot.f2pascent;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.List;
import net.runelite.api.Point;
import org.junit.Test;

public class BrutusDodgerTest {
    @Test
    public void onlyTheTwoAnnouncementsMakeItMove() {
        assertTrue(BrutusDodger.announcesAttack("*growls*"));
        assertTrue(BrutusDodger.announcesAttack("*Snorts*"));
        assertFalse(BrutusDodger.announcesAttack("Moo"));
        assertFalse(BrutusDodger.announcesAttack(null));
    }

    @Test
    public void itStepsAcrossTheLineToTheBullAndAwayFromItsMiddle() {
        assertEquals(List.of(new Point(0, 1), new Point(0, -1)), BrutusDodger.sideSteps(384, 0));
        assertEquals(List.of(new Point(0, -1), new Point(0, 1)), BrutusDodger.sideSteps(-384, -128));
        assertEquals(List.of(new Point(-1, 0), new Point(1, 0)), BrutusDodger.sideSteps(-128, 384));
    }
}
