package net.runelite.client.plugins.microbot.f2pascent;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.runelite.api.Client;
import net.runelite.api.EquipmentInventorySlot;
import net.runelite.api.GrandExchangeOffer;
import net.runelite.api.GrandExchangeOfferState;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import net.runelite.api.Skill;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.util.death.Rs2Death;
import net.runelite.client.plugins.microbot.questhelper.questinfo.QuestHelperQuest;
import net.runelite.client.plugins.microbot.util.bank.Rs2Bank;
import net.runelite.client.plugins.microbot.util.equipment.Rs2Equipment;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import net.runelite.client.plugins.microbot.util.inventory.Rs2ItemModel;
import net.runelite.client.plugins.microbot.util.player.Rs2Player;

/** Reads the {@link AccountState} the plan is made from. Reads only; never acts. */
public final class AccountStateReader {
    private AccountStateReader() {
    }

    /** Quests whose progress value is read: the ones the route runs in parts. */
    private static final Map<Quest, QuestHelperQuest> STAGED = stagedQuests();

    private static Map<Quest, QuestHelperQuest> stagedQuests() {
        Map<Quest, QuestHelperQuest> staged = new EnumMap<>(Quest.class);
        F2pRoute.build().stream()
                .flatMap(step -> questStages(step.getDone()))
                .map(Requirements.QuestStage::getQuest)
                .forEach(quest -> QuestHelpers.of(quest).ifPresent(helper -> staged.put(quest, helper)));
        return Map.copyOf(staged);
    }

    /** Every quest-stage check in a requirement, also inside anyOf/allOf. */
    static Stream<Requirements.QuestStage> questStages(Requirement requirement) {
        if (requirement instanceof Requirements.QuestStage) {
            return Stream.of((Requirements.QuestStage) requirement);
        }
        if (requirement instanceof Requirements.AnyOf) {
            return ((Requirements.AnyOf) requirement).getOptions().stream().flatMap(AccountStateReader::questStages);
        }
        if (requirement instanceof Requirements.AllOf) {
            return ((Requirements.AllOf) requirement).getParts().stream().flatMap(AccountStateReader::questStages);
        }
        return Stream.empty();
    }

    /** Empty when the client thread did not answer (logged out mid-read, interrupted, timed out). */
    public static Optional<AccountState> read(boolean tradeConfirmedManually, Playtime playtime) {
        Optional<AccountState.AccountStateBuilder> fromClient = Microbot.getClientThread().runOnClientThreadOptional(() -> {
            Client client = Microbot.getClient();
            Map<Skill, Integer> levels = new EnumMap<>(Skill.class);
            for (Skill skill : Skill.values()) {
                levels.put(skill, client.getRealSkillLevel(skill));
            }
            Map<Quest, Integer> stages = new EnumMap<>(Quest.class);
            STAGED.forEach((quest, helper) -> stages.put(quest, helper.getVar(client)));
            return AccountState.builder()
                    .levels(Map.copyOf(levels))
                    .questStages(Map.copyOf(stages))
                    .inInstance(client.getTopLevelWorldView().isInstance())
                    .totalLevel(client.getTotalLevel())
                    .questPoints(client.getVarpValue(VarPlayerID.QP));
        });
        if (fromClient.isEmpty()) {
            return Optional.empty();
        }
        boolean bankKnown = Rs2Bank.hasBankMirrorSnapshot();
        OptionalInt grave = Rs2Death.hasGrave() ? OptionalInt.of((int) Rs2Death.getGraveTimeRemaining().getSeconds())
                : OptionalInt.empty();
        return Optional.of(fromClient.get()
                .quests(questStates())
                .inventory(quantities(Rs2Inventory.items()))
                .equipment(equipment())
                .bank(bankKnown ? quantities(Rs2Bank.bankItems().stream()) : Map.of())
                .bankKnown(bankKnown)
                .buyOffers(buyOffers())
                .sellOffers(sellOffers())
                .graveSeconds(grave)
                .playtimeMinutes(playtime.minutes())
                .tradeConfirmedManually(tradeConfirmedManually)
                .tradeUnlockedBefore(playtime.isUnlocked())
                .build());
    }

    /** Read off the client thread, as Microbot's own Rs2GrandExchange does. */
    static Set<Integer> buyOffers() {
        return offers(GrandExchangeOfferState.BUYING, GrandExchangeOfferState.BOUGHT);
    }

    static Set<Integer> sellOffers() {
        return offers(GrandExchangeOfferState.SELLING, GrandExchangeOfferState.SOLD);
    }

    private static Set<Integer> offers(GrandExchangeOfferState open, GrandExchangeOfferState filled) {
        return Arrays.stream(Microbot.getClient().getGrandExchangeOffers())
                .filter(offer -> offer.getState() == open || offer.getState() == filled)
                .map(GrandExchangeOffer::getItemId).collect(Collectors.toUnmodifiableSet());
    }

    /** From the player state cache, filled at login; quests it has not loaded yet are left out. */
    private static Map<Quest, QuestState> questStates() {
        Map<Quest, QuestState> states = new EnumMap<>(Quest.class);
        for (Quest quest : Quest.values()) {
            QuestState state = Rs2Player.getQuestState(quest);
            if (state != null) {
                states.put(quest, state);
            }
        }
        return Map.copyOf(states);
    }

    /** From the equipment cache, filled by item container events. */
    private static Map<EquipmentInventorySlot, Integer> equipment() {
        Map<EquipmentInventorySlot, Integer> worn = new EnumMap<>(EquipmentInventorySlot.class);
        for (EquipmentInventorySlot slot : EquipmentInventorySlot.values()) {
            Rs2ItemModel item = Rs2Equipment.get(slot);
            if (item != null) {
                worn.put(slot, item.getId());
            }
        }
        return Map.copyOf(worn);
    }

    private static Map<Integer, Integer> quantities(Stream<Rs2ItemModel> items) {
        Map<Integer, Integer> byId = new HashMap<>();
        items.forEach(item -> byId.merge(item.getId(), item.getQuantity(), Integer::sum));
        return Map.copyOf(byId);
    }
}
