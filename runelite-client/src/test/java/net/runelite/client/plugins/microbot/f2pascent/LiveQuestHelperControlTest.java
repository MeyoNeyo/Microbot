package net.runelite.client.plugins.microbot.f2pascent;

import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.plugins.PluginManager;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.questhelper.QuestHelperPlugin;
import net.runelite.client.plugins.microbot.questhelper.managers.QuestManager;
import net.runelite.client.plugins.microbot.questhelper.questhelpers.QuestHelper;
import net.runelite.client.plugins.microbot.questhelper.questinfo.QuestHelperQuest;
import net.runelite.client.plugins.microbot.util.walker.Rs2Walker;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.InOrder;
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
        // Run what is queued for the client thread at once.
        Mockito.doAnswer(i -> {
            i.<Runnable>getArgument(0).run();
            return null;
        }).when(clientThread).invoke(Mockito.any(Runnable.class));
        walker = Mockito.mockStatic(Rs2Walker.class);
    }

    @After
    public void tearDown() {
        walker.close();
        microbot.close();
    }

    private void selected(String questName) {
        QuestHelper helper = mock(QuestHelper.class);
        QuestHelperQuest quest = mock(QuestHelperQuest.class);
        when(quest.getName()).thenReturn(questName);
        when(helper.getQuest()).thenReturn(quest);
        when(plugin.getSelectedQuest()).thenReturn(helper);
    }

    @Test
    public void stopTurnsTheHelperOffClearsTheWalkThenDeselects() {
        control.stop();

        InOrder order = inOrder(config, questManager);
        order.verify(config).setConfiguration("questhelper", "TurnOn", "false");
        order.verify(questManager).shutDownQuest(true);
        walker.verify(() -> Rs2Walker.clearWalkingRoute(anyString()));
    }

    @Test
    public void startingAQuestSelectsItThenTurnsTheHelperOnWithoutBuying() {
        when(plugin.startQuestHelper("Cook's Assistant")).thenReturn(true);

        assertTrue(control.run("Cook's Assistant"));

        verify(config).setConfiguration("questhelper", "obtainMissingItems", "NO");
        verify(config).setConfiguration("questhelper", "TurnOn", "true");
    }

    @Test
    public void questAlreadyRunningLeavesTheOnSwitchAlone() {
        selected("Cook's Assistant");

        assertTrue(control.run("Cook's Assistant"));

        verify(config, never()).setConfiguration(eq("questhelper"), eq("TurnOn"), anyString());
        verify(plugin, never()).startQuestHelper(anyString());
    }
}
