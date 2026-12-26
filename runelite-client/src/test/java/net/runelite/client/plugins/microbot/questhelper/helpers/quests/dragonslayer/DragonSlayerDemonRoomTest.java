package net.runelite.client.plugins.microbot.questhelper.helpers.quests.dragonslayer;

import static org.junit.Assert.assertTrue;

import net.runelite.api.coords.WorldPoint;
import org.junit.Test;

/** Fork-owned: guards the fork's patch of the demon room's east part in {@link DragonSlayer}. */
public class DragonSlayerDemonRoomTest {
    /** Run 2026-12-26T17-59-34: beside the demon the helper thought the player had left Melzar's Maze. */
    @Test
    public void theEastPartOfTheDemonRoomIsInTheDemonRoom() {
        DragonSlayer helper = new DragonSlayer();
        helper.setupZones();

        for (int x = 2934; x <= 2938; x++) {
            assertTrue("x=" + x, helper.demonRoom2.getMinX() <= x && x <= helper.demonRoom2.getMaxX());
        }
    }
}
