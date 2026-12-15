package net.runelite.client.plugins.microbot.f2pascent;

import java.util.Arrays;
import java.util.Optional;
import net.runelite.api.Quest;
import net.runelite.client.plugins.microbot.questhelper.questinfo.QuestHelperQuest;

/** Finds the built-in Quest Helper entry for a game quest; matched by quest id. */
public final class QuestHelpers {
    private QuestHelpers() {
    }

    public static Optional<QuestHelperQuest> of(Quest quest) {
        return Arrays.stream(QuestHelperQuest.values())
                .filter(helper -> helper.getId() == quest.getId())
                .findFirst();
    }
}
