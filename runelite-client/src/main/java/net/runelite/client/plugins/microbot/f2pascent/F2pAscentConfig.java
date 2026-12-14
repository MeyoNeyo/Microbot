package net.runelite.client.plugins.microbot.f2pascent;

import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;

@ConfigGroup(F2pAscentConfig.GROUP)
public interface F2pAscentConfig extends Config {
    String GROUP = "f2pascent";
    String DRY_RUN = "dryRun";

    @ConfigItem(
            keyName = "tradingUnlockedManual",
            name = "Trading unlocked",
            description = "Tick when you have checked in game that you can trade freely",
            position = 0
    )
    default boolean tradingUnlockedManual() {
        return false;
    }

    @ConfigItem(
            keyName = "showOverlay",
            name = "Show overlay",
            description = "Show the route status overlay",
            position = 1
    )
    default boolean showOverlay() {
        return true;
    }

    @ConfigItem(
            keyName = DRY_RUN,
            name = "Only show the plan",
            description = "Show the plan but perform no actions",
            position = 2
    )
    default boolean dryRun() {
        return false;
    }
}
