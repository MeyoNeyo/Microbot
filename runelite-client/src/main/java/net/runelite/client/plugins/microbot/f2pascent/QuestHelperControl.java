package net.runelite.client.plugins.microbot.f2pascent;

import java.util.List;
import java.util.Optional;
import net.runelite.api.coords.WorldPoint;

/** The part of the built-in Quest Helper that F2P Ascent drives; an interface so tests can fake it. */
interface QuestHelperControl {
    /** Name of the quest the helper has selected, empty when none is. */
    Optional<String> selectedQuest();

    /**
     * Queues, on the client thread behind any {@link #stop()} before it, one task that selects the
     * quest and then turns the helper's automation on, so the helper never runs with "on" while the
     * previous quest is still selected. False when the helper plugin is not active or has no
     * helper by that name.
     */
    boolean start(String questName);

    /** Whether the helper's automation ("Enable QuestHelper") is on. */
    boolean isOn();

    /**
     * Turns the automation off (which interrupts the iteration in flight), clears the walk it may
     * be on, and deselects the quest, so the helper does not carry on into the next part.
     */
    void stop();

    /** Text of the helper's active step, for the overlay; empty when there is none. */
    String activeStepText();

    /** What the helper's script last reported (it writes {@code Microbot.status}). */
    String scriptStatus();

    /**
     * When the active step is an object step whose object stands within reach of the player but
     * cannot be used from where the player can walk (a wall or shut door between, as at Wydin's
     * back room), a walkable tile beside the object on its own side; likewise the tile of an item step's
     * item (the bucket above the Varrock palace kitchen). Empty otherwise.
     */
    Optional<WorldPoint> walledOffEntry();

    /**
     * When the helper is walking up to the NPC its active step talks to and that NPC can already be
     * reached and seen, ends the walk and clicks "Talk-to"; true when it ended the walk.
     */
    boolean talkToStepNpc();

    /**
     * When the active step is a fight in an area of its own (an instance) and the player is inside, ends
     * the walk that got them there and attacks the step's NPC; what it did, empty when there was nothing to do.
     */
    Optional<String> fightInInstance();

    /**
     * When the active step is to pick an item up from the ground, the player lacks it and it lies within
     * reach, clicks "Take" on it; the item's name when it was clicked.
     */
    Optional<String> takeStepItem();

    /**
     * Teaches the active step the options the game reworded, takes misleading words out of its text and
     * names the drop it forgot to ask for.
     */
    void correctActiveStep();

    /**
     * Searches a quest chest that stands open, for what is in it; its piece's name when it was clicked. The helper
     * only opens it, and looks again when it has shut (run of 2026-12-26: Thalzar's took seven tries, Melzar's was
     * searched by the user).
     */
    Optional<String> searchOpenChest();

    /** The options of the dialogue menu on screen; empty when none is open. */
    List<String> menuOptions();

    /** The question above the dialogue menu on screen; empty when none is open. */
    String menuQuestion();

    /** Picks a menu option by its text; false when it is not there or cannot be pressed. */
    boolean pickOption(String option);

    /** Walks with the full walker, which opens doors and gates; true once the player is on the tile. */
    boolean walkTo(WorldPoint tile);
}
