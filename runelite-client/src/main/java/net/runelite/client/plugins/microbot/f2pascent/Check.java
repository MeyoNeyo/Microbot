package net.runelite.client.plugins.microbot.f2pascent;

/**
 * Result of checking one condition against an {@link AccountState}. UNKNOWN means the client has
 * not shown the data yet (bank never opened, quest states not loaded, play time hidden).
 */
public enum Check {
    MET,
    MISSING,
    UNKNOWN;

    static Check of(boolean met) {
        return met ? MET : MISSING;
    }

    /** All of: any MISSING decides, then any UNKNOWN, otherwise MET. */
    static Check all(Iterable<Check> checks) {
        Check result = MET;
        for (Check check : checks) {
            if (check == MISSING) {
                return MISSING;
            }
            if (check == UNKNOWN) {
                result = UNKNOWN;
            }
        }
        return result;
    }

    /** Any of: any MET decides, then any UNKNOWN, otherwise MISSING. */
    static Check any(Iterable<Check> checks) {
        Check result = MISSING;
        for (Check check : checks) {
            if (check == MET) {
                return MET;
            }
            if (check == UNKNOWN) {
                result = UNKNOWN;
            }
        }
        return result;
    }
}
