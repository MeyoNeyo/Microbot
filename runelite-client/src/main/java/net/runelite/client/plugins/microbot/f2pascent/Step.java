package net.runelite.client.plugins.microbot.f2pascent;

import java.util.List;
import lombok.Value;

/** One route step: done when {@link #done} is MET; {@link #requires} must hold before starting it. */
@Value
public class Step {
    public enum Kind {
        QUEST,
        TRAIN,
        GATE
    }

    String id;
    String title;
    Kind kind;
    Requirement done;
    List<Requirement> requires;
}
