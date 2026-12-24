package net.runelite.client.plugins.microbot.f2pascent;

import java.util.function.Predicate;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Quest;
import net.runelite.api.coords.WorldArea;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.ObjectID;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.util.Global;
import net.runelite.client.plugins.microbot.util.player.Rs2Player;
import net.runelite.client.plugins.microbot.util.walker.Rs2Walker;

/**
 * Gets the player through the Black Knights' Fortress alive. Out of the storage room with the hole, once the
 * cabbage is in it or when another step is up: through the secret wall, down the ladder and straight to the
 * meeting room's door. The walker knows neither wall nor ladder, and in the meeting room it stood still for
 * 34 seconds until the knights had killed the player; from the door on it finds the way (runs of 2026-12-24).
 * Eats while nothing hits the player: in the storage room and before the fortress, not among the knights.
 */
@Slf4j
final class FortressExit implements Prep {
    static final int MAX_FAILED_ATTEMPTS = 5;
    private static final String QUEST = F2pRoute.questId(Quest.BLACK_KNIGHTS_FORTRESS);
    private static final int CLICK_MS = 10_000;
    /** Cooked meat heals 3 of some 20 hitpoints: eats until about one piece short of full. */
    private static final int HEALTHY_PERCENT = 85;
    /** The road just south of the fortress. */
    private static final WorldArea GATE = new WorldArea(3000, 3470, 50, 32, 0);
    private static final WorldArea MEETING_ROOM = new WorldArea(3020, 3511, 11, 8, 0);
    private static final WorldPoint DOOR = new WorldPoint(3020, 3515, 0);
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
    private final Predicate<WorldPoint> walk;
    private final Food food;
    private int failedAttempts;
    private boolean missed;
    private boolean eats;

    FortressExit() {
        this((id, at) -> Microbot.getRs2TileObjectCache().query().withId(id)
                .where(object -> object.getWorldLocation().distanceTo(at) <= 1).interact(),
                Rs2Walker::walkFastCanvas, new FoodEater(HEALTHY_PERCENT));
    }

    FortressExit(Click click, Predicate<WorldPoint> walk, Food food) {
        this.click = click;
        this.walk = walk;
        this.food = food;
    }

    @Override
    public boolean due(Step step, AccountState account) {
        boolean inside = in(ROOM) || inCorridor() || inMeetingRoom();
        if (!inside) {
            failedAttempts = 0;
        }
        boolean cabbageToUse = step.getId().equals(QUEST)
                && account.getQuestStages().getOrDefault(Quest.BLACK_KNIGHTS_FORTRESS, 0) < F2pRoute.BKF_CABBAGE_USED;
        eats = (cabbageToUse ? in(GATE) : in(ROOM)) && food.due();
        return eats || inside && !cabbageToUse && failedAttempts < MAX_FAILED_ATTEMPTS;
    }

    @Override
    public String make(Step step, AccountState account) {
        missed = false;
        if (eats) {
            return food.eat();
        }
        boolean out;
        String from;
        if (in(ROOM)) {
            from = "storage room";
            out = click.on(ObjectID.BKSECRETDOOR, WALL) && Global.sleepUntil(() -> !in(ROOM), CLICK_MS);
        } else if (inCorridor()) {
            from = "corridor";
            out = click.on(ObjectID.DK_MEETING_LADDERTOP, LADDER) && Global.sleepUntil(() -> !inCorridor(), CLICK_MS);
        } else {
            from = "meeting room";
            out = walk.test(DOOR) && Global.sleepUntil(() -> !inMeetingRoom(), CLICK_MS);
        }
        missed = !out;
        failedAttempts = out ? 0 : failedAttempts + 1;
        log.info(F2paLog.format("fortress", "from", from, "out", out));
        return "Leaving the " + from + " of the fortress";
    }

    /** The Quest Helper does not know the way out either. */
    @Override
    public boolean interruptsStep() {
        return true;
    }

    @Override
    public boolean missed() {
        return missed;
    }

    private static boolean in(WorldArea area) {
        WorldPoint here = Rs2Player.getWorldLocation();
        return here != null && area.contains(here);
    }

    private static boolean inCorridor() {
        return in(CORRIDOR_NORTH) || in(CORRIDOR_EAST);
    }

    /** Not at its door: from there the walker goes on. */
    private static boolean inMeetingRoom() {
        return in(MEETING_ROOM) && !DOOR.equals(Rs2Player.getWorldLocation());
    }
}
