package net.runelite.client.plugins.microbot.f2pascent;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.plugins.microbot.shortestpath.Transport;
import net.runelite.client.plugins.microbot.shortestpath.WorldPointUtil;
import net.runelite.client.plugins.microbot.shortestpath.pathfinder.CollisionMap;
import net.runelite.client.plugins.microbot.shortestpath.pathfinder.PathTerminationReason;
import net.runelite.client.plugins.microbot.shortestpath.pathfinder.Pathfinder;
import net.runelite.client.plugins.microbot.shortestpath.pathfinder.PathfinderConfig;
import net.runelite.client.plugins.microbot.shortestpath.pathfinder.SplitFlagMap;
import org.junit.BeforeClass;
import org.junit.Test;

/**
 * Every spot the route walks to must be a tile one can stand on. The walker searches for a blocked
 * tile (a rock, a counter) with a small budget: fine from nearby, but from far away it answers
 * UNREACHABLE (run of 2026-12-24: the south-east Varrock mine from the Draynor bank, for ever).
 */
public class RouteSpotsTest {
    private static final int[][] STEPS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
    private static final WorldPoint DRAYNOR_BANK = new WorldPoint(3093, 3245, 0);
    /** Only measured to, never walked to. */
    private static final Set<String> NOT_WALKED_TO = Set.of("DARK_WIZARDS");
    private static PathfinderConfig config;
    private static CollisionMap map;

    @BeforeClass
    public static void loadMap() throws ReflectiveOperationException {
        Map<WorldPoint, Set<Transport>> transports = Transport.loadAllFromResources();
        config = new PathfinderConfig(SplitFlagMap.fromResources(), transports, List.of(), null, null);
        Field cutoff = PathfinderConfig.class.getDeclaredField("calculationCutoffMillis");
        cutoff.setAccessible(true);
        cutoff.setLong(config, 10_000);
        // Doors, stairs and gates only: no teleport may hide a spot that cannot be walked to.
        transports.forEach((origin, from) -> {
            if (origin != null) {
                config.getTransports().put(origin, from);
                config.getTransportsPacked().put(WorldPointUtil.packWorldPoint(origin), from);
            }
        });
        NoGoZones.edges().forEach(edge -> config.learnBlockedEdge(edge.getFrom(), edge.getTo(), "test"));
        map = config.getMap();
        map.beginSearch();
    }

    @Test
    public void everySpotIsATileOneCanStandOnAndWalkTo() throws IllegalAccessException {
        List<String> blocked = new ArrayList<>();
        int spots = 0;
        for (Class<?> owner : List.of(F2pRoute.class, Approach.class, TrainMeleeExecutor.class,
                MillFlourExecutor.class, CookingTrainer.class)) {
            for (Field field : owner.getDeclaredFields()) {
                if (NOT_WALKED_TO.contains(field.getName()) || field.getType() != WorldPoint.class
                        || !Modifier.isStatic(field.getModifiers())) {
                    continue;
                }
                field.setAccessible(true);
                WorldPoint spot = (WorldPoint) field.get(null);
                spots++;
                if (!standable(spot)) {
                    blocked.add(field.getName() + " " + spot + ", nearest: " + nearestStandable(spot));
                    continue;
                }
                Pathfinder search = new Pathfinder(config, DRAYNOR_BANK, spot);
                search.run();
                if (search.getTerminationReason() != PathTerminationReason.TARGET_REACHED) {
                    blocked.add(field.getName() + " " + spot + ": " + search.getTerminationReason());
                }
            }
        }
        assertFalse("found no spots to check", spots == 0);
        assertEquals(List.of(), blocked);
    }

    /** The walk on which the tree south-east of Draynor Manor killed the player (run of 2026-12-24). */
    @Test
    public void theWalkFromLumbridgeToTheHelmetShopKeepsAwayFromTheTree() {
        Pathfinder search = new Pathfinder(config, new WorldPoint(3221, 3239, 0), F2pRoute.PEKSA);
        search.run();

        assertEquals(PathTerminationReason.TARGET_REACHED, search.getTerminationReason());
        for (WorldPoint tile : search.getPath()) {
            for (WorldPoint spot : NoGoZones.SPOTS) {
                assertFalse("passes " + tile, tile.distanceTo(spot) <= NoGoZones.RADIUS);
            }
        }
    }

    private static boolean standable(WorldPoint tile) {
        for (int[] step : STEPS) {
            if (map.canStep(tile.getX() - step[0], tile.getY() - step[1], tile.getPlane(), step[0], step[1])) {
                return true;
            }
        }
        return false;
    }

    private static List<WorldPoint> nearestStandable(WorldPoint spot) {
        for (int radius = 1; radius <= 5; radius++) {
            List<WorldPoint> found = new ArrayList<>();
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dy = -radius; dy <= radius; dy++) {
                    if (Math.max(Math.abs(dx), Math.abs(dy)) == radius && standable(spot.dx(dx).dy(dy))) {
                        found.add(spot.dx(dx).dy(dy));
                    }
                }
            }
            if (!found.isEmpty()) {
                return found;
            }
        }
        return List.of();
    }
}
