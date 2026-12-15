package net.runelite.client.plugins.microbot.f2pascent;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import javax.inject.Inject;
import javax.swing.SwingUtilities;
import lombok.Value;
import lombok.extern.slf4j.Slf4j;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.config.ConfigProfile;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginInstantiationException;
import net.runelite.client.plugins.PluginManager;
import net.runelite.client.plugins.microbot.accountselector.AutoLoginConfig;
import net.runelite.client.plugins.microbot.accountselector.AutoLoginPlugin;
import net.runelite.client.plugins.microbot.util.security.JagexCredentials;
import net.runelite.client.plugins.microbot.util.world.WorldSelectionMode;

/**
 * Points the upstream AutoLogin plugin at free-to-play worlds and turns it on, so the client logs
 * in by itself. AutoLogin is upstream code, so this changes only its stored settings, and only the
 * three that pick the world. Credentials and profile data are read to report a problem, never written.
 */
@Slf4j
class AutoLoginSetup {
    static final String GROUP = "AutoLoginConfig";
    static final String MEMBERS_ONLY = "Members Only";
    static final String USE_PREFERRED_WORLD = "usePreferredWorld";
    static final String WORLD_SELECTION_MODE = "worldSelectionMode";

    @Value
    static class Change {
        String key;
        String value;
    }

    private final ConfigManager configManager;
    private final PluginManager pluginManager;

    @Inject
    AutoLoginSetup(ConfigManager configManager, PluginManager pluginManager) {
        this.configManager = configManager;
        this.pluginManager = pluginManager;
    }

    /**
     * The settings that differ from an F2P login. "Members Only" off lets the world picker take any
     * world the account can enter, which for a free account is a free world. The preferred world is
     * a fixed number (360 by default) that would bypass the picker, so it is turned off.
     * RANDOM_WORLD picks among the reachable, not over- or under-populated worlds.
     */
    static List<Change> changesFor(AutoLoginConfig current) {
        List<Change> changes = new ArrayList<>();
        if (current.membersOnly()) {
            changes.add(new Change(MEMBERS_ONLY, "false"));
        }
        if (current.usePreferredWorld()) {
            changes.add(new Change(USE_PREFERRED_WORLD, "false"));
        }
        if (current.worldSelectionMode() != WorldSelectionMode.RANDOM_WORLD) {
            changes.add(new Change(WORLD_SELECTION_MODE, WorldSelectionMode.RANDOM_WORLD.name()));
        }
        return changes;
    }

    /**
     * What keeps AutoLogin from logging this profile into a free world; empty when nothing does.
     * A client started with a Jagex Account logs in with that character when the profile has no
     * password or session of its own (LoginManager selects the launch character), so it counts as
     * credentials.
     */
    static List<String> loginProblems(ConfigProfile profile, boolean launchedWithJagexAccount) {
        if (profile == null) {
            return List.of("no-profile");
        }
        List<String> problems = new ArrayList<>();
        boolean hasSecret = !isBlank(profile.getPassword()) || !isBlank(profile.getJagexSessionId());
        boolean profileCanLogIn = !isBlank(profile.getName()) && hasSecret;
        if (!profileCanLogIn && !launchedWithJagexAccount) {
            problems.add("no-credentials");
        }
        if (profile.isMember()) {
            problems.add("profile-marked-member");
        }
        return problems;
    }

    /** Writes the differing settings, reports login problems, then enables and starts AutoLogin. */
    void apply() {
        List<Change> changes = changesFor(configManager.getConfig(AutoLoginConfig.class));
        for (Change change : changes) {
            configManager.setConfiguration(GROUP, change.getKey(), change.getValue());
        }
        log.info(F2paLog.format("autologin", "changed", changes.isEmpty() ? "none"
                : changes.stream().map(c -> c.getKey() + ":" + c.getValue()).collect(Collectors.joining(","))));
        for (String problem : loginProblems(configManager.getProfile(), JagexCredentials.fromLaunch() != null)) {
            log.warn(F2paLog.format("autologin", "problem", problem));
        }
        startAutoLogin();
    }

    private void startAutoLogin() {
        Plugin autoLogin = pluginManager.getPlugins().stream()
                .filter(plugin -> plugin instanceof AutoLoginPlugin)
                .findFirst()
                .orElse(null);
        if (autoLogin == null) {
            log.warn(F2paLog.format("autologin", "plugin", "not-found"));
            return;
        }
        if (pluginManager.isPluginActive(autoLogin)) {
            log.info(F2paLog.format("autologin", "plugin", "already-active"));
            return;
        }
        pluginManager.setPluginEnabled(autoLogin, true);
        // Plugins start on the EDT, and not from inside another plugin's startUp.
        SwingUtilities.invokeLater(() -> {
            try {
                boolean started = pluginManager.startPlugin(autoLogin);
                log.info(F2paLog.format("autologin", "plugin", started ? "started" : "already-active"));
            } catch (PluginInstantiationException ex) {
                log.error(F2paLog.format("error", "where", "autologin", "reason", ex), ex);
            }
        });
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
