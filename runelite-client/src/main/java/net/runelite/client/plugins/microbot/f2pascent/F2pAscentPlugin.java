package net.runelite.client.plugins.microbot.f2pascent;

import com.google.inject.Provides;
import javax.inject.Inject;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.overlay.OverlayManager;

@PluginDescriptor(
        name = PluginDescriptor.Default + "F2P Ascent",
        description = "Shows where a free-to-play account stands on the Lumbridge-to-max route. Read-only: performs no game actions yet.",
        tags = {"f2p", "quest", "route", "planner", "microbot"},
        enabledByDefault = false
)
public class F2pAscentPlugin extends Plugin {

    @Inject
    private F2pAscentConfig config;

    @Inject
    private F2pAscentScript script;

    @Inject
    private F2pAscentOverlay overlay;

    @Inject
    private OverlayManager overlayManager;

    @Provides
    F2pAscentConfig provideConfig(ConfigManager configManager) {
        return configManager.getConfig(F2pAscentConfig.class);
    }

    @Override
    protected void startUp() {
        overlayManager.add(overlay);
        script.run(config);
    }

    @Override
    protected void shutDown() {
        script.shutdown();
        overlayManager.remove(overlay);
    }
}
