package net.runelite.client.plugins.microbot.f2pascent;

import static org.junit.Assert.assertTrue;

import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.plugins.microbot.AlwaysOnPlugins;
import org.junit.Test;

public class F2pAscentAlwaysOnTest {
    /**
     * PluginManager.isPluginEnabled answers true for a locked always-on plugin before it reads the
     * stored on/off value, so startPlugins() starts F2P Ascent at client start even when an older
     * session stored "off", and the plugin list shows "Always on" without a switch.
     */
    @Test
    public void pluginIsLockedAlwaysOnSoTheClientStartsIt() {
        assertTrue(AlwaysOnPlugins.isLocked(F2pAscentPlugin.class.getAnnotation(PluginDescriptor.class)));
    }
}
