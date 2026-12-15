package net.runelite.client.plugins.microbot.f2pascent;

import java.util.List;
import lombok.Value;

/** One route step: done when {@link #done} is MET; {@link #requires} must hold before starting it. */
@Value
public class Step {
    public enum Kind {
        QUEST,
        /** One part of a quest, done at a quest stage; the rest of the quest is a later step. */
        QUEST_PART,
        TRAIN,
        GATE
    }

    String id;
    String title;
    Kind kind;
    Requirement done;
    List<Requirement> requires;
}
