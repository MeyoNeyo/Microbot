package net.runelite.client.plugins.microbot.f2pascent;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import net.runelite.api.Quest;

/**
 * Dialogue options the Quest Helper does not know, because the game reworded them since its steps
 * were written. Without these it pauses at the menu (run of 2026-12-24: Dr. Harlow, for good).
 * The texts are from the OSRS Wiki's quest transcripts (read 2026-12-24); only menus in which the
 * helper knows no option at all are listed, so an answer here never competes with the helper's.
 */
final class QuestAnswers {
    private static final Map<Quest, List<String>> ANSWERS = Map.of(
            Quest.VAMPYRE_SLAYER, List.of(
                    "I'll see about paying him a visit",
                    "I need your help dealing with a vampyre",
                    "Yes, here you go",
                    "I'd best get going"),
            Quest.DORICS_QUEST, List.of("Certainly, I'll be right back", "Yes."),
            Quest.GOBLIN_DIPLOMACY, List.of("Yes, he looks fat", "Okay, I'll be back soon"),
            // Sir Prysin's key menu: the drain opens the menu that has the way out.
            Quest.DEMON_SLAYER, List.of(
                    "I'd better go key hunting",
                    "So what does the drain lead to",
                    "I'd better press on with it"),
            Quest.THE_CORSAIR_CURSE, List.of(
                    "I've spoken to some of your crew",
                    "You said it began after they'd all eaten",
                    "So you say Ithoi prepared that meal",
                    "Ithoi admits poisoning you all and faking the curse",
                    "Ithoi admits he poisoned the crew",
                    "I saw you running around! You're not sick",
                    "Ithoi's faked the curse",
                    "Ithoi faked the curse, and I've killed him"),
            Quest.BELOW_ICE_MOUNTAIN, List.of("I'm looking for a man named Marley"),
            Quest.DRAGON_SLAYER_I, List.of("I've heard that one of your number has got hold of part of a map"));

    /**
     * Answers to menus that the helper knows at one step and not at another, so they are given only once
     * it has paused. Demon Slayer's helper climbs up to Captain Rovin by itself, but not down again from
     * the middle floor (run of 2026-12-24T20-52-54).
     */
    private static final Map<Quest, List<String>> PAUSED_ANSWERS = Map.of(
            Quest.DEMON_SLAYER, List.of("Climb down"));

    private QuestAnswers() {
    }

    /**
     * The yes to the game's own question to start a quest: "Start the ... quest?", or with the quest's
     * name alone ("Start ...?"). Not every helper knows it; Doric's paused there (run of 2026-12-24).
     */
    static Optional<String> accept(Quest quest, String question, List<String> shown) {
        String asked = question.toLowerCase(Locale.ROOT).trim();
        boolean start = asked.startsWith("start ") || asked.startsWith("would you like to start ");
        if (!start || !asked.contains("quest") && !asked.contains(quest.getName().toLowerCase(Locale.ROOT))) {
            return Optional.empty();
        }
        return shown.stream().filter(option -> option.startsWith("Yes")).findFirst();
    }

    /** The first shown option that moves the quest on; empty when none is known. */
    static Optional<String> pick(Quest quest, List<String> shown) {
        return first(ANSWERS.getOrDefault(quest, List.of()), shown);
    }

    /** The answer to a menu at which the helper has paused; empty when none is known. */
    static Optional<String> pickPaused(Quest quest, List<String> shown) {
        return first(PAUSED_ANSWERS.getOrDefault(quest, List.of()), shown);
    }

    private static Optional<String> first(List<String> answers, List<String> shown) {
        return answers.stream()
                .flatMap(answer -> shown.stream().filter(option -> option.contains(answer)))
                .findFirst();
    }
}
