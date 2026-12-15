package net.runelite.client.plugins.microbot.f2pascent;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.plugins.PluginManager;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.questhelper.QuestHelperPlugin;
import net.runelite.client.plugins.microbot.questhelper.managers.QuestManager;
import net.runelite.client.plugins.microbot.util.walker.Rs2Walker;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

public class LiveQuestHelperControlTest {
    private final ConfigManager config = mock(ConfigManager.class);
    private final QuestHelperPlugin plugin = mock(QuestHelperPlugin.class);
    private final QuestManager questManager = mock(QuestManager.class);
    private final ClientThread clientThread = mock(ClientThread.class);
    private final PluginManager pluginManager = mock(PluginManager.class);
    private final LiveQuestHelperControl control = new LiveQuestHelperControl();
    private MockedStatic<Microbot> microbot;
    private MockedStatic<Rs2Walker> walker;

    @Before
    public void setUp() {
        microbot = Mockito.mockStatic(Microbot.class);
        microbot.when(() -> Microbot.getPlugin(QuestHelperPlugin.class)).thenReturn(plugin);
        microbot.when(Microbot::getConfigManager).thenReturn(config);
        microbot.when(Microbot::getClientThread).thenReturn(clientThread);
        microbot.when(Microbot::getPluginManager).thenReturn(pluginManager);
        when(pluginManager.isActive(plugin)).thenReturn(true);
        when(plugin.getQuestManager()).thenReturn(questManager);
        // Run what is queued for the client thread at once, in the order it was queued.
        Mockito.doAnswer(i -> {
            i.<Runnable>getArgument(0).run();
            return null;
        }).when(clientThread).invokeLater(Mockito.any(Runnable.class));
        walker = Mockito.mockStatic(Rs2Walker.class);
    }

    @After
    public void tearDown() {
        walker.close();
        microbot.close();
    }

    @Test
    public void stopTurnsTheHelperOffAtOnceClearsTheWalkThenDeselects() {
        List<String> calls = new ArrayList<>();
        Mockito.doAnswer(i -> calls.add("TurnOn=" + i.getArgument(2))).when(config)
                .setConfiguration(eq("questhelper"), eq("TurnOn"), anyString());
        walker.when(() -> Rs2Walker.clearWalkingRoute(anyString())).thenAnswer(i -> calls.add("clearWalk"));
        Mockito.doAnswer(i -> calls.add("shutDownQuest")).when(questManager).shutDownQuest(true);

        control.stop();

        assertEquals(List.of("TurnOn=false", "clearWalk", "shutDownQuest", "TurnOn=false"), calls);
    }

    @Test
    public void startSelectsTheQuestBeforeTurningTheHelperOnWithoutBuying() {
        List<String> calls = new ArrayList<>();
        when(plugin.startQuestHelper("Cook's Assistant")).thenAnswer(i -> calls.add("select"));
        Mockito.doAnswer(i -> calls.add("TurnOn=" + i.getArgument(2))).when(config)
                .setConfiguration(eq("questhelper"), eq("TurnOn"), anyString());

        assertTrue(control.start("Cook's Assistant"));

        verify(config).setConfiguration("questhelper", "obtainMissingItems", "NO");
        assertEquals(List.of("select", "TurnOn=true"), calls);
    }

    @Test
    public void unknownQuestIsRefusedWithoutTouchingTheHelper() {
        assertFalse(control.start("Not A Quest"));

        verify(clientThread, never()).invokeLater(Mockito.any(Runnable.class));
        verify(config, never()).setConfiguration(eq("questhelper"), eq("TurnOn"), anyString());
    }
}
