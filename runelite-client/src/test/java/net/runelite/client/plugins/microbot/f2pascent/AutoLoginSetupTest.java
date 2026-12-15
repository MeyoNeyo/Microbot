package net.runelite.client.plugins.microbot.f2pascent;

import static org.junit.Assert.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import net.runelite.client.config.ConfigProfile;
import net.runelite.client.plugins.microbot.accountselector.AutoLoginConfig;
import net.runelite.client.plugins.microbot.util.world.WorldSelectionMode;
import org.junit.Test;

public class AutoLoginSetupTest {
    /** AutoLogin as installed: members worlds only, fixed preferred world 360. */
    private static final AutoLoginConfig DEFAULTS = new AutoLoginConfig() {
    };

    private static final AutoLoginConfig F2P_READY = new AutoLoginConfig() {
        @Override
        public boolean membersOnly() {
            return false;
        }

        @Override
        public boolean usePreferredWorld() {
            return false;
        }
    };

    @Test
    public void defaultAutoLoginGetsMembersOnlyAndTheFixedPreferredWorldTurnedOff() {
        assertEquals(List.of(
                        new AutoLoginSetup.Change("Members Only", "false"),
                        new AutoLoginSetup.Change("usePreferredWorld", "false")),
                AutoLoginSetup.changesFor(DEFAULTS));
    }

    @Test
    public void anotherSelectionModeIsSetBackToARandomAccessibleWorld() {
        AutoLoginConfig bestPing = new AutoLoginConfig() {
            @Override
            public boolean membersOnly() {
                return false;
            }

            @Override
            public boolean usePreferredWorld() {
                return false;
            }

            @Override
            public WorldSelectionMode worldSelectionMode() {
                return WorldSelectionMode.BEST_PING;
            }
        };

        assertEquals(List.of(new AutoLoginSetup.Change("worldSelectionMode", "RANDOM_WORLD")),
                AutoLoginSetup.changesFor(bestPing));
    }

    @Test
    public void settingsThatAlreadyPickF2pWorldsAreLeftAlone() {
        assertEquals(List.of(), AutoLoginSetup.changesFor(F2P_READY));
    }

    private static ConfigProfile profile(String name, String password, String jagexSession, boolean member) {
        ConfigProfile profile = mock(ConfigProfile.class);
        when(profile.getName()).thenReturn(name);
        when(profile.getPassword()).thenReturn(password);
        when(profile.getJagexSessionId()).thenReturn(jagexSession);
        when(profile.isMember()).thenReturn(member);
        return profile;
    }

    @Test
    public void profileWithNameAndPasswordHasNoLoginProblem() {
        assertEquals(List.of(), AutoLoginSetup.loginProblems(profile("account", "secret", null, false), false));
    }

    @Test
    public void jagexAccountSessionCountsAsCredentials() {
        assertEquals(List.of(), AutoLoginSetup.loginProblems(profile("account", "", "session", false), false));
    }

    @Test
    public void profileWithoutPasswordOrSessionCannotLogIn() {
        assertEquals(List.of("no-credentials"), AutoLoginSetup.loginProblems(profile("default", null, " ", false), false));
    }

    @Test
    public void memberProfileIsReportedBecauseItMayGetAMembersWorld() {
        assertEquals(List.of("profile-marked-member"), AutoLoginSetup.loginProblems(profile("account", "secret", null, true), false));
    }

    @Test
    public void missingProfileIsReported() {
        assertEquals(List.of("no-profile"), AutoLoginSetup.loginProblems(null, false));
    }

    @Test
    public void jagexAccountTheClientWasStartedWithCountsAsCredentials() {
        // The 2026-12-15 run: an empty profile, logged in with the launch Jagex Account character.
        assertEquals(List.of(), AutoLoginSetup.loginProblems(profile("", null, null, false), true));
    }

    @Test
    public void launchAccountDoesNotHideAMemberProfile() {
        assertEquals(List.of("profile-marked-member"), AutoLoginSetup.loginProblems(profile("", null, null, true), true));
    }
}
