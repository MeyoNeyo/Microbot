package net.runelite.client.plugins.microbot.f2pascent;

import java.util.Optional;

/** The part of the built-in Quest Helper that F2P Ascent drives; an interface so tests can fake it. */
interface QuestHelperControl {
    /** Name of the quest the helper has selected, empty when none is. */
    Optional<String> selectedQuest();

    /**
     * Selects the quest and turns the helper's automation on. False when the helper plugin is not
     * active or has no helper by that name.
     */
    boolean run(String questName);

    /** Deselects the quest, which stops the helper's automation. */
    void stop();

    /** Text of the helper's active step, for the overlay; empty when there is none. */
    String activeStepText();

    /** What the helper's script last reported (it writes {@code Microbot.status}). */
    String scriptStatus();
}
