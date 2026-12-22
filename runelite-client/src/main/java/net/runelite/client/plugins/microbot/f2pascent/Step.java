package net.runelite.client.plugins.microbot.f2pascent;

import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Value;
import net.runelite.api.Quest;

/** One route step: done when {@link #done} is MET; the runner waits with starting it until {@link #requires} hold. */
@Value
@AllArgsConstructor
public class Step {
    public enum Kind {
        QUEST,
        /** One part of a quest, run through its Quest Helper until {@link #done}; the rest is a later step. */
        QUEST_PART,
        /** Collect an item a later quest uses (the item ledger of docs/fork/f2p-ascent-steps.md). */
        GATHER,
        TRAIN,
        GATE
    }

    String id;
    String title;
    Kind kind;
    Requirement done;
    List<Requirement> requires;
    /** The quest a QUEST or QUEST_PART step runs through the Quest Helper; null for other steps. */
    Quest quest;

    public Step(String id, String title, Kind kind, Requirement done, List<Requirement> requires) {
        this(id, title, kind, done, requires, null);
    }
}
