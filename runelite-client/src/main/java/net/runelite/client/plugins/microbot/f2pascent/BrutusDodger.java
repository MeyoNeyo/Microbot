package net.runelite.client.plugins.microbot.f2pascent;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Client;
import net.runelite.api.NPC;
import net.runelite.api.Perspective;
import net.runelite.api.Point;
import net.runelite.api.Skill;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.events.OverheadTextChanged;
import net.runelite.api.gameval.NpcID;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.util.Global;
import net.runelite.client.plugins.microbot.util.player.Rs2Player;
import net.runelite.client.plugins.microbot.util.tile.Rs2Tile;
import net.runelite.client.plugins.microbot.util.walker.Rs2Walker;

/**
 * Steps aside when Brutus, the bull of The Ides of Milk, announces a charge ("*growls*") or a stomp
 * ("*snorts*"). Each does 15 to 19 damage, through protection prayers, and misses a player who stands
 * {@value #TILES} tiles to the side (OSRS Wiki). It runs beside the route's own loop, which is too slow
 * for it: a tick there can take seconds.
 */
@Slf4j
final class BrutusDodger {
    static final int TILES = 2;
    /** From the announcement until the attack has landed. */
    private static final int HOLD_MS = 2_400;
    private static final int LOOK_MS = 100;
    /** One click per game tick; the Quest Helper may click back to the bull in between. */
    private static final int CLICK_MS = 600;

    private static volatile boolean dodging;

    /** True while standing aside, when nothing else may walk or attack. */
    static boolean isDodging() {
        return dodging;
    }

    /** On the client thread. */
    void onOverheadText(OverheadTextChanged event) {
        if (!(event.getActor() instanceof NPC) || ((NPC) event.getActor()).getId() != NpcID.COWBOSS) {
            return;
        }
        String text = event.getOverheadText();
        if (!announcesAttack(text) || dodging) {
            log.info(F2paLog.format("bull", "said", text));
            return;
        }
        Client client = Microbot.getClient();
        LocalPoint player = client.getLocalPlayer().getLocalLocation();
        LocalPoint bull = event.getActor().getLocalLocation();
        Optional<LocalPoint> aside = sideSteps(player.getX() - bull.getX(), player.getY() - bull.getY()).stream()
                .filter(step -> isFree(player, step))
                .map(step -> player.dx(step.getX() * TILES * Perspective.LOCAL_TILE_SIZE)
                        .dy(step.getY() * TILES * Perspective.LOCAL_TILE_SIZE))
                .findFirst();
        log.info(F2paLog.format("dodge", "said", text, "bull", bull, "from", player, "to", aside.orElse(null)));
        if (aside.isEmpty()) {
            return;
        }
        dodging = true;
        Thread thread = new Thread(() -> standAside(aside.get()), "f2p-ascent-dodge");
        thread.setDaemon(true);
        thread.start();
    }

    static boolean announcesAttack(String text) {
        String said = text == null ? "" : text.toLowerCase(Locale.ROOT);
        return said.contains("growl") || said.contains("snort");
    }

    /**
     * The two directions across the line from the bull to the player, the one that leads away from the
     * middle of that line first.
     */
    static List<Point> sideSteps(int dx, int dy) {
        boolean alongX = Math.abs(dx) >= Math.abs(dy);
        int side = (alongX ? dy : dx) < 0 ? -1 : 1;
        return alongX ? List.of(new Point(0, side), new Point(0, -side)) : List.of(new Point(side, 0), new Point(-side, 0));
    }

    private static boolean isFree(LocalPoint from, Point step) {
        for (int tile = 1; tile <= TILES; tile++) {
            LocalPoint to = from.dx(step.getX() * tile * Perspective.LOCAL_TILE_SIZE)
                    .dy(step.getY() * tile * Perspective.LOCAL_TILE_SIZE);
            if (!to.isInScene() || !Rs2Tile.isWalkable(to)) {
                return false;
            }
        }
        return true;
    }

    private static void standAside(LocalPoint spot) {
        try {
            long start = System.currentTimeMillis();
            long nextClick = start;
            while (System.currentTimeMillis() - start < HOLD_MS) {
                if (System.currentTimeMillis() >= nextClick && !standsOrGoesTo(spot)) {
                    Rs2Walker.walkFastLocal(spot);
                    nextClick = System.currentTimeMillis() + CLICK_MS;
                }
                Global.sleep(LOOK_MS);
            }
            log.info(F2paLog.format("dodge", "aside", standsOrGoesTo(spot),
                    "hitpoints", Rs2Player.getBoostedSkillLevel(Skill.HITPOINTS)));
        } finally {
            dodging = false;
        }
    }

    private static boolean standsOrGoesTo(LocalPoint spot) {
        return Microbot.getClientThread().runOnClientThreadOptional(() -> {
            Client client = Microbot.getClient();
            LocalPoint goal = client.getLocalDestinationLocation();
            LocalPoint at = goal != null ? goal : client.getLocalPlayer().getLocalLocation();
            return at.getSceneX() == spot.getSceneX() && at.getSceneY() == spot.getSceneY();
        }).orElse(false);
    }
}
