package net.runelite.client.plugins.microbot.f2pascent;

import java.util.ArrayList;
import java.util.List;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.plugins.microbot.util.walker.Rs2PathApi;

/**
 * Keeps the walker away from spots where a passer-by dies, once per runner start and before anything walks.
 * The tree south-east of Draynor Manor is not in the walker's own list of undead trees: the player stood
 * beside it for 45 seconds, every click of the walker without effect, and died (run of 2026-12-24).
 */
class NoGoZones implements Prep {
    /** Tiles kept free around each spot: the walker clicks ahead, and the game picks the way to there. */
    static final int RADIUS = 2;
    static final List<WorldPoint> SPOTS = List.of(new WorldPoint(3138, 3352, 0));

    private boolean told;

    @Override
    public boolean due(Step step, AccountState account) {
        // The walker's map loads with its own plugin; until then there is nothing to tell.
        return !told && Rs2PathApi.getPathfinderConfig() != null;
    }

    @Override
    public String make(Step step, AccountState account) {
        for (OneWayDoors.Edge edge : edges()) {
            Rs2PathApi.learnBlockedEdge(edge.getFrom(), edge.getTo(), "f2pascent: something there kills passers-by");
        }
        told = true;
        return "Told the walker where not to go";
    }

    /** Every step into a zone. The way out stays open, for a player who is in one. */
    static List<OneWayDoors.Edge> edges() {
        List<OneWayDoors.Edge> edges = new ArrayList<>();
        for (WorldPoint spot : SPOTS) {
            for (int x = -RADIUS - 1; x <= RADIUS + 1; x++) {
                for (int y = -RADIUS - 1; y <= RADIUS + 1; y++) {
                    if (inside(x, y)) {
                        continue;
                    }
                    for (int dx = -1; dx <= 1; dx++) {
                        for (int dy = -1; dy <= 1; dy++) {
                            if (inside(x + dx, y + dy)) {
                                edges.add(new OneWayDoors.Edge(spot.dx(x).dy(y), spot.dx(x + dx).dy(y + dy)));
                            }
                        }
                    }
                }
            }
        }
        return edges;
    }

    private static boolean inside(int x, int y) {
        return Math.max(Math.abs(x), Math.abs(y)) <= RADIUS;
    }
}
