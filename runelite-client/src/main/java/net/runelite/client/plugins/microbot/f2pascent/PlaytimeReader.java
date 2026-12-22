package net.runelite.client.plugins.microbot.f2pascent;

import static net.runelite.client.plugins.microbot.util.Global.sleepUntil;

import java.util.List;
import java.util.OptionalInt;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.globval.enums.InterfaceTab;
import net.runelite.client.plugins.microbot.util.bank.Rs2Bank;
import net.runelite.client.plugins.microbot.util.dialogues.Rs2Dialogue;
import net.runelite.client.plugins.microbot.util.tabs.Rs2Tab;
import net.runelite.client.plugins.microbot.util.widget.Rs2Widget;

/**
 * Reads the time played from the Character Summary once per login ({@link Playtime} counts on from
 * there). The game hides it behind "Click to reveal", which may ask "Yes", "Yes and don't ask again"
 * or "No": the first is chosen, so no setting of the account is changed. Left alone after
 * {@value #MAX_FAILED_ATTEMPTS} tries until the next login.
 */
@Slf4j
final class PlaytimeReader implements Prep {
    static final int MAX_FAILED_ATTEMPTS = 3;
    private static final int TIMEOUT_MS = 3000;
    private static final String LABEL = "Time Played";
    private static final Pattern PART = Pattern.compile("(\\d+)\\s*(day|hour|minute)");
    private static final int SUMMARY_TAB = 0;

    private final Playtime playtime;
    private int failedAttempts;
    private boolean missed;

    PlaytimeReader(Playtime playtime) {
        this.playtime = playtime;
    }

    @Override
    public boolean due(Step step, AccountState account) {
        return !account.isTradeConfirmedManually() && playtime.needsReading()
                && !Rs2Bank.isOpen() && !Rs2Dialogue.isInDialogue();
    }

    /** A step may be waiting for exactly this. */
    @Override
    public boolean beforeRequirements() {
        return true;
    }

    @Override
    public boolean missed() {
        return missed;
    }

    @Override
    public String make(Step step, AccountState account) {
        OptionalInt minutes = openSummary() ? reveal() : OptionalInt.empty();
        Rs2Tab.switchTo(InterfaceTab.INVENTORY);
        missed = minutes.isEmpty();
        log.info(F2paLog.format("playtime", "minutes", minutes.isPresent() ? minutes.getAsInt() : null));
        if (minutes.isPresent()) {
            failedAttempts = 0;
            playtime.onRead(minutes.getAsInt());
            return "Time played: " + TradeUnlock.hoursAndMinutes(minutes.getAsInt());
        }
        if (++failedAttempts >= MAX_FAILED_ATTEMPTS) {
            failedAttempts = 0;
            playtime.giveUpReading();
        }
        return "Could not read the time played";
    }

    private static boolean openSummary() {
        if (!Rs2Tab.switchTo(InterfaceTab.QUESTS)) {
            return false;
        }
        if (Microbot.getVarbitValue(VarbitID.SIDE_JOURNAL_TAB) != SUMMARY_TAB
                && !Rs2Widget.clickWidget(InterfaceID.SideJournal.TAB_1_1)) {
            return false;
        }
        return sleepUntil(() -> !shown().isEmpty(), TIMEOUT_MS);
    }

    private static OptionalInt reveal() {
        OptionalInt shown = parse(shown());
        if (shown.isPresent()) {
            return shown;
        }
        if (!Rs2Widget.clickWidget(label())
                || !sleepUntil(() -> parse(shown()).isPresent() || Rs2Dialogue.hasSelectAnOption(), TIMEOUT_MS)) {
            return OptionalInt.empty();
        }
        // Both "yes" answers contain it; the plain one comes first.
        if (Rs2Dialogue.hasSelectAnOption() && Rs2Dialogue.clickOption("Yes")) {
            sleepUntil(() -> parse(shown()).isPresent(), TIMEOUT_MS);
        }
        return parse(shown());
    }

    private static Widget label() {
        Widget contents = Rs2Widget.getWidget(InterfaceID.AccountSummarySidepanel.SUMMARY_CONTENTS);
        return contents == null ? null : Rs2Widget.findWidget(LABEL, List.of(contents), false);
    }

    /** The line as the game shows it; empty when the summary is not open. */
    private static String shown() {
        Widget label = label();
        return label == null || label.getText() == null ? "" : label.getText();
    }

    /** "Time Played: 1 day, 5 hours, 0 minutes" in minutes; empty while it is still hidden. */
    static OptionalInt parse(String text) {
        // Colour tags hold digits of their own.
        Matcher part = PART.matcher(text.replaceAll("<[^>]*>", "").toLowerCase());
        int minutes = 0;
        boolean found = false;
        while (part.find()) {
            found = true;
            int unit = part.group(2).equals("day") ? 24 * 60 : part.group(2).equals("hour") ? 60 : 1;
            minutes += Integer.parseInt(part.group(1)) * unit;
        }
        return found ? OptionalInt.of(minutes) : OptionalInt.empty();
    }
}
