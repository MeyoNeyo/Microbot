package net.runelite.client.plugins.microbot.f2pascent;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.OptionalInt;
import java.util.function.BooleanSupplier;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.globval.enums.InterfaceTab;
import net.runelite.client.plugins.microbot.util.Global;
import net.runelite.client.plugins.microbot.util.bank.Rs2Bank;
import net.runelite.client.plugins.microbot.util.dialogues.Rs2Dialogue;
import net.runelite.client.plugins.microbot.util.tabs.Rs2Tab;
import net.runelite.client.plugins.microbot.util.widget.Rs2Widget;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

public class PlaytimeReaderTest {
    private static final String HIDDEN = "Time Played: <col=0dc10d>Click to reveal.</col>";
    private static final String SHOWN = "Time Played: <col=0dc10d>5 hours, 0 minutes</col>";

    private final Step step = new Step(F2pRoute.MELEE_20, "Melee", Step.Kind.TRAIN, Requirements.bankKnown(), List.of());
    private final AccountState account = AccountState.builder().build();
    private final Playtime playtime = mock(Playtime.class);
    private final PlaytimeReader reader = new PlaytimeReader(playtime);
    private final Widget contents = mock(Widget.class);
    private final Widget line = mock(Widget.class);
    private String text = HIDDEN;
    private boolean clicksLand = true;
    private boolean asks;
    private boolean asking;
    private MockedStatic<Microbot> microbot;
    private MockedStatic<Rs2Tab> tab;
    private MockedStatic<Rs2Widget> widget;
    private MockedStatic<Rs2Dialogue> dialogue;
    private MockedStatic<Rs2Bank> bank;
    private MockedStatic<Global> global;

    @Before
    public void setUp() {
        when(playtime.needsReading()).thenReturn(true);
        when(line.getText()).thenAnswer(i -> text);
        microbot = Mockito.mockStatic(Microbot.class);
        tab = Mockito.mockStatic(Rs2Tab.class);
        tab.when(() -> Rs2Tab.switchTo(any())).thenReturn(true);
        widget = Mockito.mockStatic(Rs2Widget.class);
        widget.when(() -> Rs2Widget.getWidget(InterfaceID.AccountSummarySidepanel.SUMMARY_CONTENTS)).thenReturn(contents);
        widget.when(() -> Rs2Widget.findWidget(anyString(), any(), anyBoolean())).thenReturn(line);
        widget.when(() -> Rs2Widget.clickWidget(line)).thenAnswer(i -> {
            if (!clicksLand) {
                return false;
            }
            asking = asks;
            text = asks ? HIDDEN : SHOWN;
            return true;
        });
        dialogue = Mockito.mockStatic(Rs2Dialogue.class);
        dialogue.when(Rs2Dialogue::hasSelectAnOption).thenAnswer(i -> asking);
        dialogue.when(() -> Rs2Dialogue.clickOption("Yes")).thenAnswer(i -> {
            asking = false;
            text = SHOWN;
            return true;
        });
        bank = Mockito.mockStatic(Rs2Bank.class);
        global = Mockito.mockStatic(Global.class);
        global.when(() -> Global.sleepUntil(any(BooleanSupplier.class), anyInt()))
                .thenAnswer(i -> i.<BooleanSupplier>getArgument(0).getAsBoolean());
    }

    @After
    public void tearDown() {
        global.close();
        bank.close();
        dialogue.close();
        widget.close();
        tab.close();
        microbot.close();
    }

    @Test
    public void understandsWhatTheGameShows() {
        assertEquals(OptionalInt.of(300), PlaytimeReader.parse(SHOWN));
        assertEquals(OptionalInt.of(24 * 60 + 61), PlaytimeReader.parse("Time Played: 1 day, 1 hour, 1 minute"));
        assertEquals("the digits of the colour are no time", OptionalInt.empty(), PlaytimeReader.parse(HIDDEN));
    }

    @Test
    public void revealsTheTimeAndGoesBackToTheInventory() {
        assertEquals("Time played: 5:00", reader.make(step, account));

        verify(playtime).onRead(300);
        assertFalse(reader.missed());
        tab.verify(() -> Rs2Tab.switchTo(InterfaceTab.INVENTORY));
    }

    @Test
    public void answersYesWhenTheGameAsksFirst() {
        asks = true;

        reader.make(step, account);

        verify(playtime).onRead(300);
        dialogue.verify(() -> Rs2Dialogue.clickOption("Yes"));
    }

    @Test
    public void aTimeAlreadyShownNeedsNoClick() {
        text = SHOWN;

        reader.make(step, account);

        verify(playtime).onRead(300);
        widget.verify(() -> Rs2Widget.clickWidget(any(Widget.class)), never());
    }

    @Test
    public void givesUpAfterAFewTriesInsteadOfHoldingUpTheRoute() {
        clicksLand = false;

        for (int i = 0; i < PlaytimeReader.MAX_FAILED_ATTEMPTS; i++) {
            verify(playtime, never()).giveUpReading();
            assertEquals("Could not read the time played", reader.make(step, account));
            assertTrue(reader.missed());
        }

        verify(playtime, times(1)).giveUpReading();
        verify(playtime, never()).onRead(anyInt());
    }

    @Test
    public void isDueOnlyWhenNeededAndNothingIsOpen() {
        assertTrue(reader.due(step, account));
        assertFalse(reader.due(step, AccountState.builder().tradeConfirmedManually(true).build()));
        dialogue.when(Rs2Dialogue::isInDialogue).thenReturn(true);
        assertFalse(reader.due(step, account));
        dialogue.when(Rs2Dialogue::isInDialogue).thenReturn(false);
        when(playtime.needsReading()).thenReturn(false);
        assertFalse(reader.due(step, account));
    }
}
