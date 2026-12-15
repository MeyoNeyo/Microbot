package net.runelite.client.plugins.microbot.f2pascent;

import java.util.Map;

/** Which executor carries out which route step, by step id. A step without one is shown, not run. */
public final class StepExecutors {
    private StepExecutors() {
    }

    /** New executors each time, so a restarted runner starts with clean attempt counts. */
    public static Map<String, StepExecutor> create() {
        return Map.of(
                F2pRoute.BANK_SNAPSHOT, new BankSnapshotExecutor(),
                F2pRoute.STARTER_KIT, new LoadoutExecutor(F2pRoute.STARTER_LOADOUT));
    }
}
