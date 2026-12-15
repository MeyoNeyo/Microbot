package net.runelite.client.plugins.microbot.f2pascent;

import java.util.List;
import java.util.Set;
import lombok.Value;
import net.runelite.api.EquipmentInventorySlot;

/**
 * What the account wears and carries for a stretch of the route. Everything in the inventory that
 * is not worn and not in {@link #carry} belongs in the bank. One definition feeds both the step's
 * done check ({@link Requirements#loadoutReady}) and its executor ({@link LoadoutExecutor}).
 */
@Value
public class Loadout {
    /** A slot that must not be empty, and the items to fill it with when it is, best first. */
    @Value
    public static class Wear {
        EquipmentInventorySlot slot;
        List<Integer> itemIds;
        String name;
    }

    /** Filled in this order; a filled slot is left alone, so a later upgrade still counts. */
    List<Wear> wear;
    /** Item ids that stay in the inventory. */
    Set<Integer> carry;
    /** Shown to the user, for example "pot, bucket, coins". */
    String carryName;
}
