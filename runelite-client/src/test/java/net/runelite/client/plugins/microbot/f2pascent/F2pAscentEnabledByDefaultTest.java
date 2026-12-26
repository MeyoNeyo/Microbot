package net.runelite.client.plugins.microbot.f2pascent;

import static org.junit.Assert.assertFalse;

import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.plugins.microbot.AlwaysOnPlugins;
import org.junit.Test;

public class F2pAscentEnabledByDefaultTest {
    private static final PluginDescriptor DESCRIPTOR = F2pAscentPlugin.class.getAnnotation(PluginDescriptor.class);

    /** With no stored on/off value, PluginManager.isPluginEnabled falls back to enabledByDefault. */
    @Test
    public void pluginStaysOffUntilTheUserSwitchesItOn() {
        assertFalse(DESCRIPTOR.enabledByDefault());
    }

    /** Not locked, so the plugin list shows an on/off switch and a stored choice is honoured. */
    @Test
    public void pluginCanBeSwitchedOn() {
        assertFalse(AlwaysOnPlugins.isLocked(DESCRIPTOR));
    }
}
