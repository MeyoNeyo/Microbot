package net.runelite.client.plugins.microbot.f2pascent;

import java.util.function.BooleanSupplier;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Quest;
import net.runelite.api.coords.WorldArea;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.ObjectID;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.util.Global;
import net.runelite.client.plugins.microbot.util.player.Rs2Player;

/**
 * Leaves the storage room with the hole in the Black Knights' Fortress when another step is up: through
 * the secret wall and down the ladder to the meeting room. The walker knows neither of the two; from the
 * meeting room it finds the way itself. Needed when the cabbage is missing at the hole (run of 2026-12-24).
 */
@Slf4j
final class FortressExit implements Prep {
    static final int MAX_FAILED_ATTEMPTS = 5;
    private static final String QUEST = F2pRoute.questId(Quest.BLACK_KNIGHTS_FORTRESS);
    private static final int CLICK_MS = 10_000;
    /** The Quest Helper's zones: the room with the hole, and the corridor between its wall and the ladder. */
    private static final WorldArea ROOM = new WorldArea(3026, 3504, 7, 6, 1);
    private static final WorldArea CORRIDOR_NORTH = new WorldArea(3022, 3517, 9, 2, 1);
    private static final WorldArea CORRIDOR_EAST = new WorldArea(3030, 3510, 1, 7, 1);
    private static final WorldPoint WALL = new WorldPoint(3030, 3510, 1);
    private static final WorldPoint LADDER = new WorldPoint(3022, 3518, 1);

    /** Clicks the object with this id at this spot. */
    interface Click {
        boolean on(int id, WorldPoint at);
    }

    private final Click click;
    private int failedAttempts;
    private boolean missed;

    FortressExit() {
        this((id, at) -> Microbot.getRs2TileObjectCache().query().withId(id)
                .where(object -> object.getWorldLocation().distanceTo(at) <= 1).interact());
    }

    FortressExit(Click click) {
        this.click = click;
    }

    @Override
    public boolean due(Step step, AccountState account) {
        if (!inRoom() && !inCorridor()) {
            failedAttempts = 0;
            return false;
        }
        return !step.getId().equals(QUEST) && failedAttempts < MAX_FAILED_ATTEMPTS;
    }

    @Override
    public String make(Step step, AccountState account) {
        boolean room = inRoom();
        BooleanSupplier left = room ? () -> !inRoom() : () -> !inCorridor();
        boolean out = click.on(room ? ObjectID.BKSECRETDOOR : ObjectID.DK_MEETING_LADDERTOP, room ? WALL : LADDER)
                && Global.sleepUntil(left, CLICK_MS);
        missed = !out;
        failedAttempts = out ? 0 : failedAttempts + 1;
        log.info(F2paLog.format("fortress", "from", room ? "storage room" : "corridor", "out", out));
        return room ? "Leaving the storage room of the fortress" : "Climbing down to the meeting room";
    }

    @Override
    public boolean missed() {
        return missed;
    }

    private static boolean inRoom() {
        WorldPoint here = Rs2Player.getWorldLocation();
        return here != null && ROOM.contains(here);
    }

    private static boolean inCorridor() {
        WorldPoint here = Rs2Player.getWorldLocation();
        return here != null && (CORRIDOR_NORTH.contains(here) || CORRIDOR_EAST.contains(here));
    }
}
