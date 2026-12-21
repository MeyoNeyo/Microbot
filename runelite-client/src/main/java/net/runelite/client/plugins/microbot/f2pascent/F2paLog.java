package net.runelite.client.plugins.microbot.f2pascent;

import java.util.stream.Collectors;

/**
 * Builds F2P Ascent's log lines: {@code [F2PA] event=<name> key=value ...}, one per event that
 * matters, so a test run can grep them (scripts/fork/f2pa-events.mjs parses this format).
 * A value with a space, quote or equals sign is quoted, with inner quotes and backslashes escaped;
 * an empty value is written as {@code ""}.
 */
final class F2paLog {
    static final String PREFIX = "[F2PA]";

    private F2paLog() {
    }

    /** {@code keyValues} alternates keys and values; a null value is written as {@code -}. */
    static String format(String event, Object... keyValues) {
        if (keyValues.length % 2 != 0) {
            throw new IllegalArgumentException("keyValues must come in pairs");
        }
        StringBuilder line = new StringBuilder(PREFIX).append(" event=").append(event);
        for (int i = 0; i < keyValues.length; i += 2) {
            line.append(' ').append(keyValues[i]).append('=').append(value(keyValues[i + 1]));
        }
        return line.toString();
    }

    /** The plan line: done count, then the previous, current and next step ids ({@code -} when none). */
    static String plan(Plan plan) {
        return format("plan",
                "done", plan.getDone().size() + "/" + plan.getTotalSteps(),
                "prev", plan.getPrevious().map(Step::getId).orElse(null),
                "now", plan.getCurrent().map(current -> current.getStep().getId()).orElse(null),
                "next", plan.getNext().isEmpty() ? null
                        : plan.getNext().stream().map(Step::getId).collect(Collectors.joining(",")));
    }

    /** Every step the account has done, in route order, so a run shows where it picked up. */
    static String doneSteps(Plan plan) {
        return format("done", "steps", plan.getDone().isEmpty() ? null
                : plan.getDone().stream().map(Step::getId).collect(Collectors.joining(",")));
    }

    private static String value(Object value) {
        // One event, one line: a line break inside a value would split it.
        String text = value == null ? "-" : value.toString().replaceAll("[\\r\\n]+", " ");
        if (!text.isEmpty() && text.chars().noneMatch(c -> Character.isWhitespace(c) || c == '"' || c == '=')) {
            return text;
        }
        return '"' + text.replace("\\", "\\\\").replace("\"", "\\\"") + '"';
    }
}
