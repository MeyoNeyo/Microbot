package net.runelite.client.plugins.microbot.f2pascent;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Walks the route from the top: the first step whose done-check is not MET is the current step.
 * UNKNOWN counts as not done, so an unread state never skips a step.
 */
public final class Planner {
    static final int NEXT_STEPS = 3;

    private Planner() {
    }

    public static Plan plan(List<Step> route, AccountState state) {
        List<Step> done = new ArrayList<>();
        List<Step> pending = new ArrayList<>();
        Outcome currentProgress = null;
        Step previous = null;
        for (Step step : route) {
            Outcome outcome = step.getDone().check(state);
            if (outcome.getCheck() == Check.MET) {
                done.add(step);
                if (pending.isEmpty()) {
                    previous = step;
                }
            } else {
                if (pending.isEmpty()) {
                    currentProgress = outcome;
                }
                pending.add(step);
            }
        }
        if (pending.isEmpty()) {
            return new Plan(List.copyOf(done), Optional.ofNullable(previous), Optional.empty(), List.of(), route.size());
        }
        Step step = pending.get(0);
        List<Outcome> requirements = step.getRequires().stream()
                .map(r -> r.check(state))
                .collect(Collectors.toUnmodifiableList());
        List<Step> next = List.copyOf(pending.subList(1, Math.min(pending.size(), NEXT_STEPS + 1)));
        return new Plan(List.copyOf(done), Optional.ofNullable(previous),
                Optional.of(new Plan.Current(step, currentProgress, requirements)), next, route.size());
    }
}
