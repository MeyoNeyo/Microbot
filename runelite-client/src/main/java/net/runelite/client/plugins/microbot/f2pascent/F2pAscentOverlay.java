package net.runelite.client.plugins.microbot.f2pascent;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import javax.inject.Inject;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.overlay.OverlayPanel;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.components.LineComponent;
import net.runelite.client.ui.overlay.components.TitleComponent;

/** Draws {@link StatusLines} in the small font, so the panel covers little of the game. */
public class F2pAscentOverlay extends OverlayPanel {
    private static final int WIDTH = 190;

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
        graphics.setFont(FontManager.getRunescapeSmallFont());
        panelComponent.setPreferredSize(new Dimension(WIDTH, 0));
        panelComponent.getChildren().add(TitleComponent.builder().text("F2P Ascent").color(Color.GREEN).build());
        for (StatusLines.Line line : StatusLines.build(script.getSnapshot(), config.dryRun(), runner.getStatus())) {
            panelComponent.getChildren().add(LineComponent.builder()
                    .left(line.getLabel()).leftColor(Color.WHITE)
                    .right(line.getValue()).rightColor(line.getColor())
                    .build());
        }
        return super.render(graphics);
    }
}
