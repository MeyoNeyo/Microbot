package net.runelite.client.plugins.microbot.f2pascent;

import java.util.function.BooleanSupplier;
import java.util.function.IntSupplier;
import java.util.function.LongSupplier;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Quest;
import net.runelite.api.coords.WorldArea;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.ObjectID;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.util.Global;
import net.runelite.client.plugins.microbot.util.player.Rs2Player;

/**
 * Leaves Crandor's dungeon once Elvarg is dead: over the wall of her lair, then through the secret door to the
 * Karamja volcano, from where the walker knows the way. It knows neither, and the Quest Helper leaves the way to
 * Oziach to it (run 2026-12-26T18-58-09: stood in the lair until it was stopped). While the home teleport can be
 * cast the walker gets {@value #TELEPORT_MS} ms to use it in the lair: that saves the walk past the demons. Outside
 * the lair skeletons and demons break off the cast, so there it goes on at once. A login puts the player there.
 */
@Slf4j
final class ElvargExit implements Prep {
    static final int MAX_FAILED_ATTEMPTS = 30;
    static final long TELEPORT_MS = 60_000;
    /** From here on Elvarg is dead. */
    static final int ELVARG_KILLED = 9;
    private static final String QUEST = F2pRoute.questId(Quest.DRAGON_SLAYER_I);
    private static final int HOME_TELEPORT_MINUTES = 30;
    /** Short, so that the food gets its turn between two clicks on the way to the door. */
    private static final int CLICK_MS = 3_000;
    /** As in the Quest Helper's zones; the lair lies within the dungeon's bounds. */
    private static final WorldArea LAIR = new WorldArea(2846, 9625, 22, 27, 0);
    private static final WorldArea DUNGEON = new WorldArea(2821, 9600, 52, 64, 0);

    private final BooleanSupplier climbWall;
    private final BooleanSupplier openSecretDoor;
    private final BooleanSupplier teleportReady;
    private final IntSupplier questStage;
    private final LongSupplier clock;
    private long insideSince = -1;
    private int failedAttempts;
    private boolean missed;

    ElvargExit() {
        this(() -> interact(ObjectID.DRAGON_SLAYER_QIP_STALAGTITE_JUMP), () -> interact(ObjectID.DRAGONSECRETDOOR),
                () -> System.currentTimeMillis() / 60_000 - Microbot.getVarbitPlayerValue(VarPlayerID.AIDE_TELE_TIMER)
                        >= HOME_TELEPORT_MINUTES,
                () -> Microbot.getVarbitPlayerValue(VarPlayerID.DRAGONQUEST), System::currentTimeMillis);
    }

    ElvargExit(BooleanSupplier climbWall, BooleanSupplier openSecretDoor, BooleanSupplier teleportReady,
            IntSupplier questStage, LongSupplier clock) {
        this.climbWall = climbWall;
        this.openSecretDoor = openSecretDoor;
        this.teleportReady = teleportReady;
        this.questStage = questStage;
        this.clock = clock;
    }

    private static boolean interact(int id) {
        return Microbot.getRs2TileObjectCache().query().withId(id).interact();
    }

    @Override
    public boolean due(Step step, AccountState account) {
        if (!in(DUNGEON) || !step.getId().equals(QUEST) || questStage.getAsInt() < ELVARG_KILLED) {
            insideSince = -1;
            failedAttempts = 0;
            return false;
        }
        if (insideSince < 0) {
            insideSince = clock.getAsLong();
        }
        return failedAttempts < MAX_FAILED_ATTEMPTS
                && (!in(LAIR) || clock.getAsLong() - insideSince >= TELEPORT_MS || !teleportReady.getAsBoolean());
    }

    @Override
    public String make(Step step, AccountState account) {
        boolean inLair = in(LAIR);
        WorldPoint before = Rs2Player.getWorldLocation();
        boolean clicked = (inLair ? climbWall : openSecretDoor).getAsBoolean();
        boolean left = clicked && Global.sleepUntil(() -> !in(inLair ? LAIR : DUNGEON), CLICK_MS);
        WorldPoint now = Rs2Player.getWorldLocation();
        // On the way to the wall or the door counts too.
        missed = !left && (now == null || now.equals(before));
        failedAttempts = missed ? failedAttempts + 1 : 0;
        log.info(F2paLog.format("elvargexit", "from", inLair ? "lair" : "dungeon", "clicked", clicked, "left", left, "at", now));
        return "Leaving Elvarg's lair";
    }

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
}
