package net.runelite.client.plugins.microbot.f2pascent;

import java.util.List;
import java.util.function.BooleanSupplier;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Quest;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.plugins.microbot.util.Global;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;

/**
 * Joins the three map pieces of Dragon Slayer I into the map of Crandor. The Quest Helper has no way to use its
 * step's items on each other, and pauses there for the player to do it (run 2026-12-26T18-42-31).
 */
@Slf4j
final class CrandorMap implements Prep {
    static final int MAX_FAILED_ATTEMPTS = 5;
    private static final String QUEST = F2pRoute.questId(Quest.DRAGON_SLAYER_I);
    private static final List<Integer> PIECES = List.of(ItemID.MAPPART1, ItemID.MAPPART2, ItemID.MAPPART3);
    private static final int JOIN_MS = 3_000;

    private final BooleanSupplier join;
    private int failedAttempts;
    private boolean missed;

    CrandorMap() {
        this(() -> Rs2Inventory.combine(ItemID.MAPPART1, ItemID.MAPPART2));
    }

    CrandorMap(BooleanSupplier join) {
        this.join = join;
    }

    @Override
    public boolean due(Step step, AccountState account) {
        return step.getId().equals(QUEST) && failedAttempts < MAX_FAILED_ATTEMPTS
                && PIECES.stream().allMatch(Rs2Inventory::hasItem);
    }

    @Override
    public String make(Step step, AccountState account) {
        boolean joined = join.getAsBoolean() && Global.sleepUntil(() -> Rs2Inventory.hasItem(ItemID.DRAGONMAP), JOIN_MS);
        missed = !joined;
        failedAttempts = joined ? 0 : failedAttempts + 1;
        log.info(F2paLog.format("crandormap", "joined", joined));
        return joined ? "Joined the map of Crandor" : "Could not join the map of Crandor";
    }

    /** The Quest Helper waits at this step for good. */
    @Override
    public boolean interruptsStep() {
        return true;
    }

    @Override
    public boolean missed() {
        return missed;
    }
}
