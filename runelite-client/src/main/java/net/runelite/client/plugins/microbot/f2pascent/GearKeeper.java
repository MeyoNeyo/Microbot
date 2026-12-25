package net.runelite.client.plugins.microbot.f2pascent;

import static net.runelite.client.plugins.microbot.util.Global.sleepUntil;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.EquipmentInventorySlot;
import net.runelite.api.Skill;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.plugins.microbot.util.bank.Rs2Bank;
import net.runelite.client.plugins.microbot.util.equipment.Rs2Equipment;
import net.runelite.client.plugins.microbot.util.grandexchange.Rs2GrandExchange;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;

/**
 * Puts carried gear on when its slot is empty, or holds a lesser piece of the same loadout;
 * the replaced piece is dropped (the user's choice: starter gear is worth nothing). A quest that has the player wield something
 * leaves the own weapon in the inventory: after Misthalin Mystery's knife the melee training was
 * fought with bare hands (run 2026-12-22). A slot filled with anything else is left alone. After
 * {@value #MAX_FAILED_ATTEMPTS} wears in a row that do not land it gives up for that step.
 */
@Slf4j
final class GearKeeper implements Prep {
    static final int MAX_FAILED_ATTEMPTS = 3;
    private static final int TIMEOUT_MS = 3000;
    /** All that is ever dropped; Silverlight goes to the bank ({@link Ledger#BANK_AFTER}). */
    private static final Set<Integer> STARTER = F2pRoute.STARTER_LOADOUT.getWear().stream()
            .flatMap(wear -> wear.getItemIds().stream()).collect(Collectors.toUnmodifiableSet());

    private static final Set<EquipmentInventorySlot> ARMOUR = Set.of(EquipmentInventorySlot.HEAD, EquipmentInventorySlot.BODY,
            EquipmentInventorySlot.LEGS);

    private static final Map<Integer, Integer> ATTACK_NEEDED = Map.of(ItemID.ADAMANT_SCIMITAR, 30, ItemID.RUNE_SWORD, 40);
    private static final Map<Integer, Integer> DEFENCE_NEEDED = Map.of(ItemID.ADAMANT_FULL_HELM, 30,
            ItemID.ADAMANT_PLATEBODY, 30, ItemID.ADAMANT_PLATELEGS, 30);

    private final Loadout gear;
    private int failedAttempts;
    private String failedStepId;
    private boolean missed;

    GearKeeper(Loadout gear) {
        this.gear = gear;
    }

    @Override
    public boolean due(Step step, AccountState account) {
        return !step.getId().equals(failedStepId) && (next(account).isPresent() || surplus().isPresent());
    }

    @Override
    public String make(Step step, AccountState account) {
        missed = false;
        Optional<Loadout.Wear> next = next(account);
        if (Rs2GrandExchange.isOpen()) {
            // Its own inventory only offers items for sale.
            Rs2GrandExchange.closeExchange();
        }
        if (next.isEmpty()) {
            return drop(step);
        }
        Loadout.Wear wear = next.get();
        if (Rs2Bank.isOpen()) {
            Rs2Bank.closeBank();
        }
        int[] better = better(wear, account);
        boolean worn = Rs2Inventory.wield(better)
                && sleepUntil(() -> Rs2Equipment.isWearing(wear.getSlot()) && !Rs2Inventory.hasItem(better(wear, account)), TIMEOUT_MS);
        log.info(F2paLog.format("gear", "step", step.getId(), "item", wear.getName(), "worn", worn));
        if (worn) {
            failedAttempts = 0;
            return "Put the " + wear.getName() + " back on";
        }
        missed = true;
        if (++failedAttempts >= MAX_FAILED_ATTEMPTS) {
            failedAttempts = 0;
            failedStepId = step.getId();
        }
        return "Could not put the " + wear.getName() + " back on";
    }

    private String drop(Step step) {
        Optional<Integer> lesser = surplus();
        if (lesser.isEmpty()) {
            return "Gear is on";
        }
        int id = lesser.get();
        if (Rs2Bank.isOpen()) {
            Rs2Bank.closeBank();
        }
        boolean dropped = Rs2Inventory.drop(id) && sleepUntil(() -> Rs2Inventory.count(id) == 0, TIMEOUT_MS);
        log.info(F2paLog.format("gear", "step", step.getId(), "item", id, "dropped", dropped));
        if (!dropped) {
            missed = true;
            if (++failedAttempts >= MAX_FAILED_ATTEMPTS) {
                failedAttempts = 0;
                failedStepId = step.getId();
            }
            return "Could not drop the gear that was replaced";
        }
        failedAttempts = 0;
        return "Dropped the gear that was replaced";
    }

    /** Carried gear of this loadout that something better took the place of. */
    private Optional<Integer> surplus() {
        return gear.getWear().stream().flatMap(wear -> {
            List<Integer> ids = wear.getItemIds();
            int worn = ids.stream().filter(Rs2Equipment::isWearing).findFirst().map(ids::indexOf).orElse(ids.size());
            return ids.stream().skip(worn + 1L).filter(id -> STARTER.contains(id) && Rs2Inventory.count(id) > 0);
        }).findFirst();
    }

    @Override
    public boolean missed() {
        return missed;
    }

    /** The first empty slot whose gear is carried. */
    private Optional<Loadout.Wear> next(AccountState account) {
        return gear.getWear().stream()
                .filter(wear -> better(wear, account).length > 0 && Rs2Inventory.hasItem(better(wear, account)))
                .findFirst();
    }

    /** What would improve the slot, best first: everything when it is empty, nothing when the loadout does not know what is on. */
    static int[] better(Loadout.Wear wear, AccountState account) {
        List<Integer> ids = wear.getItemIds();
        // Armour this route does not know is a disguise's (Black Knights' Fortress) and worse; a strange weapon is someone's choice.
        int unknown = ARMOUR.contains(wear.getSlot()) ? ids.size() : 0;
        long count = !Rs2Equipment.isWearing(wear.getSlot()) ? ids.size()
                : ids.stream().filter(Rs2Equipment::isWearing).findFirst().map(ids::indexOf).orElse(unknown);
        return ids.stream().limit(count).filter(id -> isWearable(id, account)).mapToInt(Integer::intValue).toArray();
    }

    /** Bought before the levels are there; what is not listed was bought or found at its level. */
    static boolean isWearable(int itemId, AccountState account) {
        Skill skill = ATTACK_NEEDED.containsKey(itemId) ? Skill.ATTACK : Skill.DEFENCE;
        Integer needed = ATTACK_NEEDED.getOrDefault(itemId, DEFENCE_NEEDED.get(itemId));
        return needed == null || account.getLevels().getOrDefault(skill, 0) >= needed;
    }
}
