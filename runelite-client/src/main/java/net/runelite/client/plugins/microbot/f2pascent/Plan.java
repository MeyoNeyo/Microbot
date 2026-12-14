package net.runelite.client.plugins.microbot.f2pascent;

import java.util.List;
import java.util.Optional;
import lombok.Value;

/** Where the account stands on a route. */
@Value
public class Plan {
    /** The current step, how far its done-check is, and each of its requirements. */
    @Value
    public static class Current {
        Step step;
        Outcome progress;
        List<Outcome> requirements;
    }

    /** Every step whose done-check is MET, in route order (also those done out of order). */
    List<Step> done;
    /** The last done step before the current one in route order (the last done step once the route is complete). */
    Optional<Step> previous;
    /** Empty when every step is done. */
    Optional<Current> current;
    /** Up to three not-done steps after the current one. */
    List<Step> next;
    int totalSteps;
}
