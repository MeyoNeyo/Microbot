package net.runelite.client.plugins.microbot.f2pascent;

import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;
import lombok.Builder;
import lombok.Value;
import net.runelite.api.EquipmentInventorySlot;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import net.runelite.api.Skill;

/**
 * What the plugin knows about the account at one moment. Built from the game by
 * {@link AccountStateReader}; everything else only reads it. A quest or skill missing from its
 * map has not been read yet and checks as UNKNOWN.
 */
@Value
@Builder
public class AccountState {
    @Builder.Default
    Map<Quest, QuestState> quests = Map.of();
    /**
     * Quest progress value (the varp or varbit the Quest Helper keys its steps on) for the quests
     * the route runs in parts; a quest missing here has not been read and checks as UNKNOWN.
     */
    @Builder.Default
    Map<Quest, Integer> questStages = Map.of();
    int questPoints;
    /** Real (unboosted) levels. */
    @Builder.Default
    Map<Skill, Integer> levels = Map.of();
    int totalLevel;
    /** Item id to quantity. */
    @Builder.Default
    Map<Integer, Integer> inventory = Map.of();
    /** Worn item id per filled slot; an empty slot is absent. */
    @Builder.Default
    Map<EquipmentInventorySlot, Integer> equipment = Map.of();
    /** Item id to quantity, from the bank mirror cache; meaningful only when {@link #bankKnown}. */
    @Builder.Default
    Map<Integer, Integer> bank = Map.of();
    boolean bankKnown;
    /** In an area made for this player alone, such as a quest's boss fight. */
    boolean inInstance;
    /** Items with a buy offer on the Grand Exchange, filled or not: their coins are gone and the item is not there yet. */
    @Builder.Default
    Set<Integer> buyOffers = Set.of();
    /** Items for sale on the Grand Exchange, sold or not: their coins are still to be collected. */
    @Builder.Default
    Set<Integer> sellOffers = Set.of();
    /** Seconds left of a grave that stands somewhere; empty without one. */
    @Builder.Default
    OptionalInt graveSeconds = OptionalInt.empty();
    /** Minutes played, read once per login and counted on from there; empty before the first reading. */
    @Builder.Default
    OptionalInt playtimeMinutes = OptionalInt.empty();
    /** The user ticked "Trading unlocked" after checking in game. */
    boolean tradeConfirmedManually;
    /** All trade rules were met at some moment before; none can be lost again. */
    boolean tradeUnlockedBefore;
}
