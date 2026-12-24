package net.runelite.client.plugins.microbot.f2pascent;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import lombok.Value;

/**
 * The overlay's content as data: one short label and value per line, no sentences, so the panel
 * stays narrow. Pure, so the layout is tested without a client.
 */
final class StatusLines {
    static final int MAX_NEEDS = 4;
    static final int MAX_NEXT = 2;
    static final int MAX_VALUE = 28;

    private static final Color MUTED = Color.LIGHT_GRAY;

    @Value
    static class Line {
        String label;
        String value;
        Color color;
    }

    private static final Map<F2pAscentRunner.State, String> RUN_LABELS = Map.of(
            F2pAscentRunner.State.IDLE, "idle",
            F2pAscentRunner.State.WAITING, "waiting",
            F2pAscentRunner.State.WORKING, "working",
            F2pAscentRunner.State.WAITING_FOR_EXECUTOR, "no executor",
            F2pAscentRunner.State.FAILED, "FAILED");

    private StatusLines() {
    }

    static List<Line> build(Optional<F2pAscentScript.Snapshot> snapshot, boolean dryRun, F2pAscentRunner.Status run) {
        List<Line> lines = new ArrayList<>();
        if (snapshot.isEmpty()) {
            lines.add(new Line("Now:", "waiting for login", Color.GRAY));
            lines.add(runLine(dryRun, run));
            return lines;
        }
        snapshot.get().getAccount().getGraveSeconds().ifPresent(left ->
                lines.add(new Line("Grave:", String.format("%d:%02d left", left / 60, left % 60), Color.RED)));
        Plan plan = snapshot.get().getPlan();
        lines.add(new Line("Prev:", plan.getPrevious().map(step -> shorten(step.getTitle())).orElse("-"), MUTED));
        if (plan.getCurrent().isEmpty()) {
            lines.add(new Line("Now:", "route done", Color.GREEN));
        } else {
            Plan.Current current = plan.getCurrent().get();
            lines.add(new Line("Now:", shorten(current.getStep().getTitle()), Color.YELLOW));
            addNeeds(lines, needs(current));
        }
        List<Step> next = plan.getNext();
        for (int i = 0; i < Math.min(MAX_NEXT, next.size()); i++) {
            lines.add(new Line(i == 0 ? "Next:" : "", shorten(next.get(i).getTitle()), MUTED));
        }
        lines.add(runLine(dryRun, run));
        lines.add(tradeLine(snapshot.get()));
        return lines;
    }

    /**
     * What stands between the account and the current step: its own progress where that is more
     * than the quest title, then every requirement that is not met.
     */
    private static List<Outcome> needs(Plan.Current current) {
        List<Outcome> needs = new ArrayList<>();
        Outcome progress = current.getProgress();
        if (current.getStep().getKind() != Step.Kind.QUEST && progress.getCheck() != Check.MET) {
            // An all-of progress lists its unmet parts joined by ", "; one line each reads better.
            for (String part : progress.getDetail().split(", ")) {
                needs.add(new Outcome(progress.getCheck(), part));
            }
        } else if (progress.getCheck() == Check.UNKNOWN) {
            needs.add(new Outcome(Check.UNKNOWN, "Quest state"));
        }
        for (Outcome requirement : current.getRequirements()) {
            if (requirement.getCheck() != Check.MET) {
                needs.add(requirement);
            }
        }
        return needs;
    }

    private static void addNeeds(List<Line> lines, List<Outcome> needs) {
        if (needs.isEmpty()) {
            lines.add(new Line("Need:", "none", Color.GREEN));
            return;
        }
        int shown = needs.size() > MAX_NEEDS ? MAX_NEEDS - 1 : needs.size();
        for (int i = 0; i < shown; i++) {
            Outcome need = needs.get(i);
            lines.add(new Line(i == 0 ? "Need:" : "", needText(need), color(need.getCheck())));
        }
        if (shown < needs.size()) {
            lines.add(new Line("", "+" + (needs.size() - shown) + " more", MUTED));
        }
    }

    /** "Clay 2/6 (bank not loaded yet)" becomes "Clay 2/6 ?": the reason is the question mark. */
    static String needText(Outcome need) {
        String text = need.getDetail().replaceAll("\\s*\\([^)]*\\)", "").trim();
        if (need.getCheck() == Check.UNKNOWN && !text.contains("?")) {
            text = text + " ?";
        }
        return shorten(text);
    }

    private static Line runLine(boolean dryRun, F2pAscentRunner.Status run) {
        if (dryRun) {
            return new Line("Run:", "off (plan only)", Color.GRAY);
        }
        String label = RUN_LABELS.get(run.getState());
        String value = run.getDetail().isEmpty() ? label : label + ": " + run.getDetail();
        return new Line("Run:", shorten(value), runColor(run.getState()));
    }

    private static Line tradeLine(F2pAscentScript.Snapshot snapshot) {
        TradeUnlock.Result trade = snapshot.getTrade();
        Color color = color(trade.getCheck());
        if (trade.isManual()) {
            return new Line("Trade:", "ticked", color);
        }
        if (trade.getCheck() == Check.MET) {
            return new Line("Trade:", "unlocked", color);
        }
        AccountState account = snapshot.getAccount();
        OptionalInt played = account.getPlaytimeMinutes();
        String h = played.isPresent() ? TradeUnlock.hoursAndMinutes(played.getAsInt()) + "/" + TradeUnlock.HOURS_PLAYED : "?";
        return new Line("Trade:", "QP " + account.getQuestPoints() + "/" + TradeUnlock.QUEST_POINTS
                + " \u00b7 Lvl " + account.getTotalLevel() + "/" + TradeUnlock.TOTAL_LEVEL
                + " \u00b7 h " + h, color);
    }

    private static String shorten(String text) {
        return text.length() <= MAX_VALUE ? text : text.substring(0, MAX_VALUE - 2) + "..";
    }

    private static Color runColor(F2pAscentRunner.State state) {
        switch (state) {
            case WORKING:
                return Color.YELLOW;
            case WAITING:
            case WAITING_FOR_EXECUTOR:
                return Color.ORANGE;
            case FAILED:
                return Color.RED;
            default:
                return MUTED;
        }
    }

    private static Color color(Check check) {
        switch (check) {
            case MET:
                return Color.GREEN;
            case MISSING:
                return Color.RED;
            default:
                return Color.ORANGE;
        }
    }
}
