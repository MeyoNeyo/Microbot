package net.runelite.client.plugins.microbot.f2pascent;

import net.runelite.api.Skill;
import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;

@ConfigGroup(F2pAscentConfig.GROUP)
public interface F2pAscentConfig extends Config {
    String GROUP = "f2pascent";
    String DRY_RUN = "dryRun";
    String AUTO_LOGIN = "autoLogin";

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

    @ConfigItem(
            keyName = AUTO_LOGIN,
            name = "Log in automatically on an F2P world",
            description = "Turn on AutoLogin and set it to pick a random free world (it uses the active profile's account)",
            position = 3
    )
    default boolean autoLogin() {
        return true;
    }

    @ConfigItem(
            keyName = "lampSkill",
            name = "Use XP lamps on",
            description = "Skill that XP lamps (quest rewards, the genie) are used on as soon as one is carried",
            position = 4
    )
    default Skill lampSkill() {
        return Skill.PRAYER;
    }
}
