package net.runelite.client.plugins.microbot.f2pascent;

import java.util.List;
import lombok.Value;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.plugins.microbot.util.walker.Rs2PathApi;

/**
 * Tells the walker about doors that open from one side only, once per runner start and before the
 * first step acts. Draynor Manor's front doors shut behind whoever enters and never open from the
 * inside; the way out is the back door in the east room. The walker only knows them as doors, so
 * it kept trying them (run of 2026-12-24: over 80 seconds and still inside after Ernest the
 * Chicken). Only the way out is blocked: the quests still enter through them.
 */
class OneWayDoors implements Prep {
    @Value
    static class Edge {
        WorldPoint from;
        WorldPoint to;
    }

    /** Draynor Manor's front doors, from the hall to the doorstep. */
    static final List<Edge> SHUT = List.of(
            new Edge(new WorldPoint(3108, 3354, 0), new WorldPoint(3108, 3353, 0)),
            new Edge(new WorldPoint(3109, 3354, 0), new WorldPoint(3109, 3353, 0)));

    private boolean told;

    @Override
    public boolean due(Step step, AccountState account) {
        // The walker's map loads with its own plugin; until then there is nothing to tell.
        return !told && Rs2PathApi.getPathfinderConfig() != null;
    }

    @Override
    public String make(Step step, AccountState account) {
        for (Edge edge : SHUT) {
            Rs2PathApi.learnBlockedEdge(edge.getFrom(), edge.getTo(), "f2pascent: opens from the other side only");
        }
        told = true;
        return "Told the walker about one-way doors";
    }
}
