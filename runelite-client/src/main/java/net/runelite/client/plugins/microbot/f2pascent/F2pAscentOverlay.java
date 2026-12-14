package net.runelite.client.plugins.microbot.f2pascent;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import javax.inject.Inject;
import net.runelite.client.ui.overlay.OverlayPanel;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.components.LineComponent;
import net.runelite.client.ui.overlay.components.TitleComponent;

/** Renders the runner's status and the reader's last published snapshot; does no reading or planning itself. */
public class F2pAscentOverlay extends OverlayPanel {
    private static final int WIDTH = 260;

    private final F2pAscentScript script;
    private final F2pAscentRunner runner;
    private final F2pAscentConfig config;

    @Inject
    F2pAscentOverlay(F2pAscentPlugin plugin, F2pAscentScript script, F2pAscentRunner runner, F2pAscentConfig config) {
        super(plugin);
        this.script = script;
        this.runner = runner;
        this.config = config;
        setPosition(OverlayPosition.TOP_LEFT);
    }

    @Override
    public Dimension render(Graphics2D graphics) {
        if (!config.showOverlay()) {
            return null;
        }
        panelComponent.setPreferredSize(new Dimension(WIDTH, 0));
        panelComponent.getChildren().add(TitleComponent.builder().text("F2P Ascent").color(Color.GREEN).build());
        addRunnerLines();
        script.getSnapshot().ifPresentOrElse(this::addLines, () -> line("Waiting for login", "", Color.GRAY));
        return super.render(graphics);
    }

    private void addLines(F2pAscentScript.Snapshot snapshot) {
        TradeUnlock.Result trade = snapshot.getTrade();
        line("Trading", tradeLabel(trade), color(trade.getCheck()));
        for (Outcome rule : trade.getRules()) {
            line("  " + rule.getDetail(), "", color(rule.getCheck()));
        }
        line("QP", String.valueOf(snapshot.getAccount().getQuestPoints()), Color.WHITE);
        line("Total level", String.valueOf(snapshot.getAccount().getTotalLevel()), Color.WHITE);

        Plan plan = snapshot.getPlan();
        line("Done", plan.getDone().size() + "/" + plan.getTotalSteps(), Color.WHITE);
        if (plan.getCurrent().isEmpty()) {
            line("Now", "route complete", Color.GREEN);
            return;
        }
        Plan.Current current = plan.getCurrent().get();
        line("Now", current.getStep().getTitle(), Color.YELLOW);
        // A quest's progress line only repeats its title, unless its state is not loaded yet.
        if (current.getStep().getKind() != Step.Kind.QUEST || current.getProgress().getCheck() == Check.UNKNOWN) {
            line("  " + current.getProgress().getDetail(), "", color(current.getProgress().getCheck()));
        }
        List<Outcome> blockers = current.getRequirements().stream()
                .filter(o -> o.getCheck() != Check.MET)
                .collect(Collectors.toList());
        line("Blocked by", blockers.isEmpty() ? "nothing" : "", blockers.isEmpty() ? Color.GREEN : Color.WHITE);
        for (Outcome blocker : blockers) {
            line("  " + blocker.getDetail(), blocker.getCheck() == Check.UNKNOWN ? "?" : "", color(blocker.getCheck()));
        }
        for (Step next : plan.getNext()) {
            line("Next", next.getTitle(), Color.LIGHT_GRAY);
        }
    }

    private void addRunnerLines() {
        if (config.dryRun()) {
            line("Runner:", "off (only showing the plan)", Color.GRAY);
            return;
        }
        F2pAscentRunner.Status status = runner.getStatus();
        Color color = runnerColor(status.getState());
        line("Runner:", status.getState().name().toLowerCase(Locale.ROOT).replace('_', ' '), color);
        line("  " + status.getMessage(), "", color);
    }

    private static Color runnerColor(F2pAscentRunner.State state) {
        switch (state) {
            case WORKING:
                return Color.YELLOW;
            case WAITING_FOR_EXECUTOR:
                return Color.ORANGE;
            case FAILED:
                return Color.RED;
            default:
                return Color.LIGHT_GRAY;
        }
    }

    private static String tradeLabel(TradeUnlock.Result trade) {
        switch (trade.getCheck()) {
            case MET:
                return trade.isManual() ? "unlocked (ticked)" : "unlocked";
            case MISSING:
                return "locked";
            default:
                return "unknown";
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

    private void line(String left, String right, Color color) {
        panelComponent.getChildren().add(LineComponent.builder()
                .left(left).leftColor(color)
                .right(right).rightColor(color)
                .build());
    }
}
