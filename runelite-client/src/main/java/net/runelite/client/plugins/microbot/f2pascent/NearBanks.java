package net.runelite.client.plugins.microbot.f2pascent;

import java.util.List;
import java.util.function.Supplier;
import net.runelite.api.coords.WorldArea;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.plugins.microbot.util.player.Rs2Player;

/**
 * Holds back a prep that goes to a bank while the player is where none can be walked to: Melzar's Maze, whose
 * doors only open towards the chest, and Crandor. A client started there would otherwise try to fetch what the
 * quest used up. Nothing is settled meanwhile: the prep gets its turn once the player is out.
 */
final class NearBanks implements Prep {
    static final List<WorldArea> NO_BANK = List.of(
            new WorldArea(2922, 3237, 21, 21, 0),
            new WorldArea(2922, 3237, 21, 21, 1),
            new WorldArea(2922, 3237, 21, 21, 2),
            new WorldArea(2920, 9639, 23, 20, 0),
            // Crandor, and the dungeon below it up to Elvarg.
            new WorldArea(2810, 3228, 58, 85, 0),
            new WorldArea(2821, 9600, 52, 64, 0));

    private final Prep prep;
    private final Supplier<WorldPoint> here;

    NearBanks(Prep prep) {
        this(prep, Rs2Player::getWorldLocation);
    }

    NearBanks(Prep prep, Supplier<WorldPoint> here) {
        this.prep = prep;
        this.here = here;
    }

    @Override
    public boolean due(Step step, AccountState account) {
        WorldPoint at = here.get();
        return (at == null || NO_BANK.stream().noneMatch(area -> area.contains(at))) && prep.due(step, account);
    }

    @Override
    public String make(Step step, AccountState account) {
        return prep.make(step, account);
    }

    @Override
    public boolean interruptsStep() {
        return prep.interruptsStep();
    }

    @Override
    public boolean beforeRequirements() {
        return prep.beforeRequirements();
    }

    @Override
    public boolean afterFailure() {
        return prep.afterFailure();
    }

    @Override
    public boolean missed() {
        return prep.missed();
    }
}
