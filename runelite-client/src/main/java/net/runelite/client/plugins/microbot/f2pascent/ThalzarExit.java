package net.runelite.client.plugins.microbot.f2pascent;

import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Quest;
import net.runelite.api.coords.WorldArea;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.ObjectID;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.util.Global;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import net.runelite.client.plugins.microbot.util.player.Rs2Player;
import net.runelite.client.plugins.microbot.util.walker.Rs2Walker;

/**
 * Leaves the chest room in the Dwarven Mine once Thalzar's map piece is taken. The walker does not know the
 * room's magic door: it kept planning a route to the corner nearest the exit and never moved (run of 2026-12-26).
 */
@Slf4j
final class ThalzarExit implements Prep {
    static final int MAX_FAILED_ATTEMPTS = 5;
    private static final String QUEST = F2pRoute.questId(Quest.DRAGON_SLAYER_I);
    private static final int CLICK_MS = 5_000;
    /** The room with its doorway, which the walker's map closes off on both sides. */
    private static final WorldArea ROOM = new WorldArea(3050, 9836, 11, 10, 0);
    private static final WorldPoint DOOR = new WorldPoint(3050, 9840, 0);
    private static final WorldPoint OUTSIDE = new WorldPoint(3049, 9840, 0);

    private final BooleanSupplier openDoor;
    private final Predicate<WorldPoint> walk;
    private final BooleanSupplier hasMapPiece;
    private int failedAttempts;
    private boolean missed;

    ThalzarExit() {
        this(() -> Microbot.getRs2TileObjectCache().query()
                .withIds(ObjectID.DRAGON_SLAYER_QIP_MAGIC_DOOR, ObjectID.DRAGON_SLAYER_QIP_MAGIC_DOOR_LEFT,
                        ObjectID.DRAGON_SLAYER_QIP_MAGIC_DOOR_RIGHT, ObjectID.DRAGON_SLAYER_QIP_MAGIC_DOOR2)
                .where(object -> object.getWorldLocation().distanceTo(DOOR) <= 1).interact(),
                Rs2Walker::walkFastCanvas, () -> Rs2Inventory.hasItem(ItemID.MAPPART3) || Rs2Inventory.hasItem(ItemID.DRAGONMAP));
    }

    ThalzarExit(BooleanSupplier openDoor, Predicate<WorldPoint> walk, BooleanSupplier hasMapPiece) {
        this.openDoor = openDoor;
        this.walk = walk;
        this.hasMapPiece = hasMapPiece;
    }

    @Override
    public boolean due(Step step, AccountState account) {
        if (!inside()) {
            failedAttempts = 0;
            return false;
        }
        return failedAttempts < MAX_FAILED_ATTEMPTS && (!step.getId().equals(QUEST) || hasMapPiece.getAsBoolean());
    }

    @Override
    public String make(Step step, AccountState account) {
        // The door may only open, or also take the player through.
        boolean opened = openDoor.getAsBoolean();
        boolean out = opened && Global.sleepUntil(() -> !inside(), CLICK_MS);
        if (!out) {
            out = walk.test(OUTSIDE) && Global.sleepUntil(() -> !inside(), CLICK_MS);
        }
        missed = !out;
        failedAttempts = out ? 0 : failedAttempts + 1;
        log.info(F2paLog.format("thalzar", "opened", opened, "out", out, "at", Rs2Player.getWorldLocation()));
        return "Leaving Thalzar's chest room";
    }

    /** The Quest Helper leaves the way out to the walker, which does not know it. */
    @Override
    public boolean interruptsStep() {
        return true;
    }

    @Override
    public boolean missed() {
        return missed;
    }

    private static boolean inside() {
        WorldPoint here = Rs2Player.getWorldLocation();
        return here != null && ROOM.contains(here);
    }
}
