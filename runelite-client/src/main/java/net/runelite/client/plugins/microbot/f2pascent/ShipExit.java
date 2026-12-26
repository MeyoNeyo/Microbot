package net.runelite.client.plugins.microbot.f2pascent;

import java.util.function.BooleanSupplier;
import java.util.function.IntSupplier;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Quest;
import net.runelite.api.coords.WorldArea;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.ObjectID;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.util.Global;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import net.runelite.client.plugins.microbot.util.player.Rs2Player;

/**
 * Leaves the Lady Lumbridge once her hull is repaired and the map is joined: up the ladder, then over the
 * gangplank. The walker's map has neither, and Ned is in Draynor Village. Once Ned is the captain the player
 * boards her to sail, and stays aboard.
 */
@Slf4j
final class ShipExit implements Prep {
    static final int MAX_FAILED_ATTEMPTS = 5;
    private static final String QUEST = F2pRoute.questId(Quest.DRAGON_SLAYER_I);
    /** From here on Ned is the captain. */
    static final int READY_TO_SAIL = 7;
    private static final int CLICK_MS = 8_000;
    /** As in the Quest Helper's zones. */
    private static final WorldArea HULL = new WorldArea(3041, 9639, 10, 3, 1);
    private static final WorldArea DECK = new WorldArea(3041, 3207, 10, 3, 1);

    private final BooleanSupplier climbUp;
    private final BooleanSupplier crossGangplank;
    private final BooleanSupplier hasMap;
    private final IntSupplier questStage;
    private int failedAttempts;
    private boolean missed;

    ShipExit() {
        this(() -> interact(ObjectID.DRAGONSHIPLADDER), () -> interact(ObjectID.DRAGONSHIPGANGPLANK_OFF),
                () -> Rs2Inventory.hasItem(ItemID.DRAGONMAP),
                () -> Microbot.getVarbitPlayerValue(VarPlayerID.DRAGONQUEST));
    }

    ShipExit(BooleanSupplier climbUp, BooleanSupplier crossGangplank, BooleanSupplier hasMap, IntSupplier questStage) {
        this.climbUp = climbUp;
        this.crossGangplank = crossGangplank;
        this.hasMap = hasMap;
        this.questStage = questStage;
    }

    private static boolean interact(int id) {
        return Microbot.getRs2TileObjectCache().query().withId(id).interact();
    }

    @Override
    public boolean due(Step step, AccountState account) {
        if (!in(HULL) && !in(DECK)) {
            failedAttempts = 0;
            return false;
        }
        return step.getId().equals(QUEST) && failedAttempts < MAX_FAILED_ATTEMPTS
                && hasMap.getAsBoolean() && questStage.getAsInt() < READY_TO_SAIL;
    }

    @Override
    public String make(Step step, AccountState account) {
        WorldArea from = in(HULL) ? HULL : DECK;
        boolean clicked = (from == HULL ? climbUp : crossGangplank).getAsBoolean();
        boolean left = clicked && Global.sleepUntil(() -> !in(from), CLICK_MS);
        missed = !left;
        failedAttempts = left ? 0 : failedAttempts + 1;
        log.info(F2paLog.format("ship", "from", from == HULL ? "hull" : "deck", "clicked", clicked, "left", left,
                "at", Rs2Player.getWorldLocation()));
        return "Leaving the ship";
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

    private static boolean in(WorldArea area) {
        WorldPoint here = Rs2Player.getWorldLocation();
        return here != null && area.contains(here);
    }
}
