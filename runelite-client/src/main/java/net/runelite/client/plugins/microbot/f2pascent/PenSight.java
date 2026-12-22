package net.runelite.client.plugins.microbot.f2pascent;

import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import lombok.Value;
import net.runelite.api.Actor;
import net.runelite.api.Client;
import net.runelite.api.NPC;
import net.runelite.api.Player;
import net.runelite.api.Skill;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.api.npc.models.Rs2NpcModel;

/**
 * What the melee trainer has to know of the game each tick, read in one visit to the client thread:
 * every separate visit waits for a frame, about 20 ms.
 */
@Value
class PenSight {
    /** How near the player the animal just killed lies. */
    static final int DEATH_DISTANCE = 2;

    /** Real levels of the skills asked for. */
    Map<Skill, Integer> levels;
    int hitpoints;
    /** Rises the moment a bone is really buried. */
    int prayerXp;
    /** Facing a living animal of the kind asked for; still facing a dead one is no fight. */
    boolean fighting;
    /** The animal attacked last died or fights another player: that attack cannot land any more. */
    boolean targetLost;
    /** The animal attacked last died in the player's fight, maybe before it was ever seen fighting. */
    boolean targetKilled;
    /** Where an animal is dying beside the player; null when none is. */
    WorldPoint dying;
    /** Whether an animal is still falling at the last kill, so its drop is not there yet. */
    boolean falling;

    /** Empty when the client did not answer. {@code lastKill} and {@code target} may be null. */
    static Optional<PenSight> read(String animal, Collection<Skill> skills, WorldPoint lastKill, Rs2NpcModel target) {
        return Microbot.getClientThread().runOnClientThreadOptional(() -> {
            Client client = Microbot.getClient();
            Player player = client.getLocalPlayer();
            if (player == null) {
                return null;
            }
            Map<Skill, Integer> levels = new EnumMap<>(Skill.class);
            skills.forEach(skill -> levels.put(skill, client.getRealSkillLevel(skill)));
            Actor facing = player.getInteracting();
            boolean fighting = facing instanceof NPC && isLiving(new Rs2NpcModel((NPC) facing), animal);
            Actor facedByTarget = target == null ? null : target.getInteracting();
            boolean targetLost = target != null
                    && (target.isDead() || facedByTarget != null && facedByTarget != player);
            boolean targetKilled = target != null && target.isDead()
                    && (facing != null && facing == target.getNpc() || facedByTarget == player);
            List<WorldPoint> dead = Microbot.getRs2NpcCache().query().withName(animal)
                    .where(Rs2NpcModel::isDead).toList().stream()
                    .map(Rs2NpcModel::getWorldLocation).collect(Collectors.toList());
            WorldPoint here = player.getWorldLocation();
            return new PenSight(levels, client.getBoostedSkillLevel(Skill.HITPOINTS),
                    client.getSkillExperience(Skill.PRAYER), fighting, targetLost, targetKilled,
                    dead.stream().filter(at -> isBeside(at, here)).findFirst().orElse(null),
                    dead.stream().anyMatch(at -> isBeside(at, lastKill)));
        });
    }

    private static boolean isLiving(Rs2NpcModel npc, String animal) {
        return !npc.isDead() && animal.equalsIgnoreCase(npc.getName());
    }

    private static boolean isBeside(WorldPoint at, WorldPoint spot) {
        return at != null && spot != null && at.distanceTo(spot) <= DEATH_DISTANCE;
    }
}
