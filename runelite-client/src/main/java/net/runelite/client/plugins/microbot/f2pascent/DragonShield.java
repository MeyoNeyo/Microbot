package net.runelite.client.plugins.microbot.f2pascent;

import java.util.List;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Quest;
import net.runelite.api.coords.WorldArea;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.plugins.microbot.util.Global;
import net.runelite.client.plugins.microbot.util.equipment.Rs2Equipment;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import net.runelite.client.plugins.microbot.util.player.Rs2Player;

/**
 * Has the player wear the anti-dragon shield everywhere on Crandor. The Quest Helper only puts it on at the jump
 * into Elvarg's lair and does not look again in the fight, where her fire kills without it.
 */
@Slf4j
final class DragonShield implements Prep {
    static final int MAX_FAILED_ATTEMPTS = 10;
    private static final String QUEST = F2pRoute.questId(Quest.DRAGON_SLAYER_I);
    /** The island, and the dungeon below it with Elvarg's lair. */
    static final List<WorldArea> CRANDOR = List.of(
            new WorldArea(2810, 3228, 58, 85, 0), new WorldArea(2821, 9600, 52, 64, 0));
    private static final int WEAR_MS = 2_000;

    private int failedAttempts;
    private boolean missed;

    @Override
    public boolean due(Step step, AccountState account) {
        WorldPoint here = Rs2Player.getWorldLocation();
        if (here == null || CRANDOR.stream().noneMatch(area -> area.contains(here))) {
            failedAttempts = 0;
            return false;
        }
        return step.getId().equals(QUEST) && failedAttempts < MAX_FAILED_ATTEMPTS
                && !Rs2Equipment.isWearing(ItemID.ANTIDRAGONBREATHSHIELD)
                && Rs2Inventory.hasItem(ItemID.ANTIDRAGONBREATHSHIELD);
    }

    @Override
    public String make(Step step, AccountState account) {
        boolean worn = Rs2Inventory.wear(ItemID.ANTIDRAGONBREATHSHIELD)
                && Global.sleepUntil(() -> Rs2Equipment.isWearing(ItemID.ANTIDRAGONBREATHSHIELD), WEAR_MS);
        missed = !worn;
        failedAttempts = worn ? 0 : failedAttempts + 1;
        log.info(F2paLog.format("dragonshield", "worn", worn));
        return worn ? "Put the anti-dragon shield on" : "Could not put the anti-dragon shield on";
    }

    /** Nothing on Crandor is worth meeting Elvarg without it. */
    @Override
    public boolean interruptsStep() {
        return true;
    }

    @Override
    public boolean missed() {
        return missed;
    }
}
