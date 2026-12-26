package net.runelite.client.plugins.microbot.f2pascent;

import static net.runelite.client.plugins.microbot.util.Global.sleepUntil;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.function.BiFunction;
import java.util.function.LongSupplier;
import lombok.Value;
import net.runelite.api.Skill;
import net.runelite.api.TileItem;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.api.npc.models.Rs2NpcModel;
import net.runelite.client.plugins.microbot.api.tileitem.models.Rs2TileItemModel;
import net.runelite.client.plugins.microbot.util.bank.Rs2Bank;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import net.runelite.client.plugins.microbot.util.player.Rs2Player;
import net.runelite.client.plugins.microbot.util.tabs.Rs2Tab;
import net.runelite.client.plugins.microbot.util.tile.Rs2Tile;
import net.runelite.client.plugins.microbot.util.walker.Rs2Walker;
import net.runelite.client.plugins.microbot.util.widget.Rs2Widget;

/**
 * Trains Strength, Attack and Defence to their targets in rounds of {@value #ROUND} levels, Strength
 * first because it raises the max hit: Strength to 5, Attack to 5, Defence to 5, then each to 10,
 * and so on, a round never past a skill's own target. One game action per call: the combat style
 * is set for the skill of the moment, and
 * the nearest free animal of its {@link Place} is attacked. A chicken has 3 hitpoints and hardly hits back, so no
 * time goes to resting (cows cost a quarter of it, run 2026-12-22). After every {@value #KILLS_PER_ROUND} kills
 * comes one short loot round: bones and feathers around the player, whoever left them there, at most
 * {@value #MAX_PICKS} picks or {@value #ROUND_SECONDS} seconds, beginning with the earlier drops while the last
 * chicken still falls; then the bones are buried for Prayer and
 * the fight goes on, also when more lies there. From Prayer {@value #PRAYER_TARGET} on nothing is
 * buried any more: then only bones are looted, and only until {@code bonesToSave} are carried or banked for
 * a later step (Demon Slayer). What is still carried at the end is for {@link BoneBurier}. Below {@value #REST_BELOW_HITPOINTS} hitpoints the player rests.
 * Attacks, pick-ups and burials are watched, not waited out ({@link #settle}): each call reads the
 * game once ({@link PenSight}) and does the next thing in the call that sees the last one land.
 * FAILED after {@value #MAX_FAILED_ATTEMPTS} actions in a row that did not land.
 */
public class TrainMeleeExecutor extends PenExecutor {
    static final int MAX_FAILED_ATTEMPTS = 8;
    /** Chicken pen by the mill (the Quest Helper's Cook's Assistant egg spot). */
    static final WorldPoint CHICKEN_PEN = new WorldPoint(3177, 3296, 0);
    private static final String ANIMAL = "Chicken";
    /** The bones are for Prayer: from this level on none is buried. */
    static final int PRAYER_TARGET = 20;
    /** All that is read of the player's levels. */
    private static final List<Skill> READ = List.of(Skill.STRENGTH, Skill.ATTACK, Skill.DEFENCE, Skill.PRAYER);
    /** Kills before a loot round: the first drop still lies there after the last kill. */
    static final int KILLS_PER_ROUND = 3;
    /** Bones and feathers of each kill; drops others left must not keep the training waiting. */
    static final int MAX_PICKS = 2 * KILLS_PER_ROUND;
    static final int ROUND_SECONDS = 10;
    /** This close to a drop it mostly lies clear of the chatbox and the panels; if not, its own tile is next. */
    static final int IN_VIEW = 2;
    private static final int LOOT_RADIUS = 5;
    /** How far from the last kill its drop may lie, wherever the picking has led the player. */
    private static final int DROP_DISTANCE = 2;
    /** Longer than any animal takes to fall; others' animals dying there must not stretch the round. */
    private static final long MAX_FALL_NANOS = TimeUnit.SECONDS.toNanos(3);
    /** The drop shows at most a game tick after the animal is gone. */
    static final long DROP_GRACE_NANOS = TimeUnit.MILLISECONDS.toNanos(800);
    /** Longer than the walk to an animal across the pen: facing one this long without a hit is no fight. */
    static final long NO_HIT_NANOS = TimeUnit.SECONDS.toNanos(12);
    /**
     * From a burial to the next click. The game ignores a bone that reaches it within a tick (600 ms) of the
     * experience and takes one on the tick after that; the click itself takes another 440 to 590 ms.
     */
    static final int BURY_GAP_MS = 250;
    /** Picked up around the player: bones to bury, feathers (stackable) to keep. */
    static final Map<Integer, String> LOOT = Map.of(ItemID.BONES, "bones", ItemID.FEATHER, "feathers");
    /** Levels per round; within a round the skills come in {@link #SKILLS} order. */
    static final int ROUND = 5;
    static final List<Skill> SKILLS = List.of(Skill.STRENGTH, Skill.ATTACK, Skill.DEFENCE);
    /** Sword styles: stab trains Attack, lunge Strength, block Defence (varp COM_MODE values). */
    static final Map<Skill, Integer> STYLE = Map.of(Skill.ATTACK, 0, Skill.STRENGTH, 1, Skill.DEFENCE, 3);
    private static final Map<Integer, Integer> STYLE_BUTTON = Map.of(0, InterfaceID.CombatInterface._0,
            1, InterfaceID.CombatInterface._1, 3, InterfaceID.CombatInterface._3);

    /** Where the training is, and what it leaves behind. */
    @Value
    static class Place {
        WorldPoint pen;
        String animal;
        int bones;
        /** Item id to name: the bones to bury and what else to keep. */
        Map<Integer, String> loot;
        int killsPerRound;
        /** How far from the player a drop may lie. */
        int lootRadius;
        /** From this level on no bones are buried. */
        int prayerTarget;
        /** Rests below this; 0 fights on until death, which costs nothing with all else in the bank. */
        int restBelow;
        int respawnPatienceSeconds;
        /** The bones to save go to the bank before any is buried; otherwise they are saved once Prayer is there. */
        boolean saveFirst;
    }

    static final Place CHICKENS = new Place(CHICKEN_PEN, ANIMAL, ItemID.BONES, LOOT, KILLS_PER_ROUND, LOOT_RADIUS,
            PRAYER_TARGET, REST_BELOW_HITPOINTS, 0, false);
    /**
     * Seven times a chicken's hitpoints, so a hard hit is not wasted, and big bones every time (the user's choice).
     * Eight of them, back 30 seconds after they fall. They stand far apart: two are killed, then both drops are taken (the user's wish). Dragon Slayer I asks for Prayer 31.
     */
    static final Place GIANT_FROGS = new Place(F2pRoute.GIANT_FROGS, "Giant frog", ItemID.BIG_BONES,
            Map.of(ItemID.BIG_BONES, "big bones"), 2, PEN_RADIUS, 31, 0, 90, true);

    private final Place place;
    private final Map<Skill, Integer> targets;
    /** Reads the game, given the place of the last kill and the animal attacked last (either may be null). */
    private final BiFunction<WorldPoint, Rs2NpcModel, Optional<PenSight>> look;
    /** Bones to own, carried and banked together, when the training is over; 0 when no later step needs any. */
    final int bonesToSave;
    private PenSight sight;
    private Rs2NpcModel target;
    /** Whether an animal was fought since the last kill, so one dying animal is one kill. */
    private boolean fought;
    /** An attack was clicked whose fight has not been seen yet. */
    private boolean attacked;
    /** When the last hit fell or the last attack began. */
    private long fightAliveAt;
    private int kills;
    private WorldPoint lastKill;
    private long killedAt;
    /** When the animal killed last was still seen falling: its drop comes right after. */
    private long fallingAt;
    private int picks;
    /** When the last bone was seen buried. */
    private long buriedAt;
    /**
     * What this round was tried once already: the item cache may show an item for a moment after it was
     * taken, and one behind the chatbox cannot be clicked however often it is tried.
     */
    private final Set<TileItem> tried = new HashSet<>();
    /** Nothing under way that ends soon: walking, resting. */
    private boolean slow = true;

    /** The same target for all three. */
    public TrainMeleeExecutor(int level) {
        this(CHICKENS, level);
    }

    TrainMeleeExecutor(Place place, int level) {
        this(place, level, 0);
    }

    TrainMeleeExecutor(Place place, int level, int bonesToSave) {
        this(place, Map.of(Skill.STRENGTH, level, Skill.ATTACK, level, Skill.DEFENCE, level), bonesToSave, System::nanoTime,
                (lastKill, target) -> PenSight.read(place.getAnimal(), READ, lastKill, target));
    }

    public TrainMeleeExecutor(Map<Skill, Integer> targets, int bonesToSave) {
        this(targets, bonesToSave, System::nanoTime, (lastKill, target) -> PenSight.read(ANIMAL, READ, lastKill, target));
    }

    TrainMeleeExecutor(Map<Skill, Integer> targets, int bonesToSave, LongSupplier nanos,
            BiFunction<WorldPoint, Rs2NpcModel, Optional<PenSight>> look) {
        this(CHICKENS, targets, bonesToSave, nanos, look);
    }

    TrainMeleeExecutor(Place place, Map<Skill, Integer> targets, int bonesToSave, LongSupplier nanos,
            BiFunction<WorldPoint, Rs2NpcModel, Optional<PenSight>> look) {
        super(MAX_FAILED_ATTEMPTS, nanos);
        this.place = place;
        this.targets = Map.copyOf(targets);
        this.bonesToSave = bonesToSave;
        this.look = look;
        this.buriedAt = now() - TimeUnit.MILLISECONDS.toNanos(BURY_GAP_MS);
    }

    /** The skill to train now: the first below the current round's level; empty when all reached their target. */
    Optional<Skill> skillToTrain(Map<Skill, Integer> levels) {
        int highest = targets.values().stream().mapToInt(Integer::intValue).max().orElse(0);
        for (int round = ROUND; round < highest + ROUND; round += ROUND) {
            for (Skill skill : SKILLS) {
                if (levels.get(skill) < Math.min(round, targets.getOrDefault(skill, 0))) {
                    return Optional.of(skill);
                }
            }
        }
        return Optional.empty();
    }

    private int goal(Skill skill, int level) {
        return Math.min(targets.getOrDefault(skill, 0), (level / ROUND + 1) * ROUND);
    }

    @Override
    public Result execute(Step step) {
        slow = false;
        Optional<PenSight> seen = look.apply(lastKill, target);
        if (seen.isEmpty()) {
            return slowly(waiting("Waiting for the client"));
        }
        sight = seen.get();
        Optional<Result> underWay = settle();
        if (underWay.isPresent()) {
            return underWay.get();
        }
        Optional<Skill> train = skillToTrain(sight.getLevels());
        if (train.isEmpty()) {
            return done("Strength, Attack and Defence reached " + targets);
        }
        Skill skill = train.get();
        int level = sight.getLevels().get(skill);
        return watchFight(name(skill) + " " + level + "/" + goal(skill, level))
                .or(() -> trainsPrayer() || bonesToSave > 0 ? lootRound() : Optional.empty())
                .or(this::bankBones)
                .or(this::bury)
                .or(() -> setStyle(skill))
                .or(this::getReady)
                .orElseGet(() -> attack(name(skill)));
    }

    /** Watches the fight and counts its kill; empty once there is none. */
    private Optional<Result> watchFight(String purpose) {
        if (!near(place.getPen(), PEN_RADIUS)) {
            return Optional.empty();
        }
        // Stays true for ten seconds after the last hit, so it tells of hits, not of a fight.
        boolean hits = Rs2Player.isInCombat();
        if (hits) {
            hit();
        }
        if (hits || !sight.isFighting()) {
            fightAliveAt = now();
        }
        if (sight.isFighting() || sight.isTargetKilled()) {
            fought = true;
            if (attacked) {
                // Counted here, not at the click: one that someone else was first to is no attack.
                attacked = false;
                Optional<Result> hopeless = hits ? Optional.empty() : countAttack(place.getAnimal());
                if (hopeless.isPresent()) {
                    return hopeless;
                }
            }
        }
        if (sight.isFighting()) {
            String status = "Fighting a " + name() + " for " + purpose;
            // Facing it is not hitting it: only a hit is progress that clears the failures.
            return now() - fightAliveAt >= NO_HIT_NANOS ? Optional.empty()
                    : Optional.of(hits ? working(status) : waiting(status));
        }
        if (fought && sight.getDying() != null) {
            fought = false;
            target = null; // counted: it lies there dead for a while yet
            kills++;
            lastKill = sight.getDying();
            killedAt = now();
            fallingAt = killedAt;
        }
        return Optional.empty();
    }

    /**
     * One action of the loot round; empty when no round is due or this one is over. Its time counts
     * from the moment the last animal is gone: what is done before that costs no fighting time.
     */
    private Optional<Result> lootRound() {
        if (kills < place.getKillsPerRound()) {
            return Optional.empty();
        }
        if (sight.isFalling() && now() - killedAt < MAX_FALL_NANOS) {
            fallingAt = now();
        }
        int[] wanted = wanted();
        long sinceFall = now() - fallingAt;
        if (wanted.length > 0 && picks < MAX_PICKS && sinceFall < TimeUnit.SECONDS.toNanos(ROUND_SECONDS)) {
            Rs2TileItemModel drop = Microbot.getRs2TileItemCache().query().withIds(wanted)
                    .where(this::isWorthTaking).nearestReachableOnClientThread();
            if (drop != null) {
                picks++;
                return Optional.of(take(drop));
            }
            if (sinceFall < DROP_GRACE_NANOS) {
                return Optional.of(bury().orElseGet(() -> waiting("Waiting for the " + name() + "'s drop")));
            }
        }
        kills = 0;
        picks = 0;
        tried.clear();
        return Optional.empty();
    }

    private boolean trainsPrayer() {
        return sight.getLevels().get(Skill.PRAYER) < place.getPrayerTarget() && !isSavingFirst();
    }

    private boolean isSavingFirst() {
        return place.isSaveFirst() && Rs2Bank.count(place.getBones()) < bonesToSave;
    }

    /** A full inventory of the bones to save, or the last of them; empty when there is nothing to bank. */
    private Optional<Result> bankBones() {
        if (!place.isSaveFirst() || bonesToSave == 0) {
            return Optional.empty();
        }
        int carried = Rs2Inventory.count(place.getBones());
        if (carried > 0 && isSavingFirst()
                && (Rs2Inventory.isFull() || carried + Rs2Bank.count(place.getBones()) >= bonesToSave)) {
            return Optional.of(slowly(bankAll(place.getBones(), place.getLoot().get(place.getBones()))));
        }
        if (Rs2Bank.isOpen()) {
            Rs2Bank.closeBank();
        }
        return Optional.empty();
    }

    /** With a full inventory only what stacks on what is carried. */
    private int[] wanted() {
        if (!trainsPrayer()) {
            boolean more = !Rs2Inventory.isFull()
                    && Rs2Inventory.count(place.getBones()) + Rs2Bank.count(place.getBones()) < bonesToSave;
            return more ? new int[] {place.getBones()} : new int[0];
        }
        return place.getLoot().keySet().stream().mapToInt(Integer::intValue)
                .filter(id -> !Rs2Inventory.isFull() || id == ItemID.FEATHER && Rs2Inventory.hasItem(id)).toArray();
    }

    boolean isWorthTaking(Rs2TileItemModel item) {
        WorldPoint at = item.getWorldLocation();
        return at != null && !tried.contains(item.getTileItem())
                && (near(at, place.getLootRadius()) || lastKill != null && at.distanceTo(lastKill) <= DROP_DISTANCE);
    }

    private Result take(Rs2TileItemModel drop) {
        int id = drop.getId();
        String name = place.getLoot().get(id);
        TileItem item = drop.getTileItem();
        tried.add(item);
        // The quantity, not the slots: a stack that grows (feathers) stays one slot.
        int before = Rs2Inventory.itemQuantity(id);
        String doing = "Picking up the " + name;
        boolean clicked = clickAndWatch(doing, "pick up the " + name, () -> drop.click("Take"),
                () -> Rs2Inventory.itemQuantity(id) > before,
                () -> Microbot.getRs2TileItemCache().getStream().noneMatch(other -> other.getTileItem() == item),
                pickUpTimeout(drop));
        WorldPoint at = drop.getWorldLocation();
        long walkedFrom = now();
        if (!clicked && !near(at, 0) && Rs2Walker.walkTo(at, near(at, IN_VIEW) ? 0 : IN_VIEW)) {
            // Behind the chatbox or a side panel, but in the middle of the view from close by: one more try.
            tried.remove(item);
            // The walk is no picking time: it can take longer than the whole round.
            fallingAt += now() - walkedFrom;
            return waiting("Walked up to the " + name + " that could not be clicked");
        }
        // Still behind them: left lying, no reason to give the step up.
        return waiting(clicked ? doing : "Leaving the " + name + ", they cannot be clicked");
    }

    /**
     * Buried once the Prayer experience rises, not when the bone leaves the inventory: a next bone clicked
     * on that sign was ignored by the game 65 times in a run (2026-12-22).
     */
    private Optional<Result> bury() {
        if (!trainsPrayer() || Rs2Inventory.count(place.getBones()) == 0) {
            return Optional.empty();
        }
        int before = sight.getPrayerXp();
        return Optional.of(begin("Burying the bones", "bury the bones",
                () -> {
                    sleepUntil(() -> now() - buriedAt >= TimeUnit.MILLISECONDS.toNanos(BURY_GAP_MS), 2 * BURY_GAP_MS);
                    return Rs2Inventory.interact(place.getBones(), "Bury");
                },
                () -> isBuried(before), () -> false, TIMEOUT_MS));
    }

    private boolean isBuried(int xpBefore) {
        if (sight.getPrayerXp() <= xpBefore) {
            return false;
        }
        buriedAt = now();
        return true;
    }

    /** Waited for: it happens once every few levels. */
    private Optional<Result> setStyle(Skill skill) {
        int style = STYLE.get(skill);
        if (Microbot.getVarbitPlayerValue(VarPlayerID.COM_MODE) == style) {
            return Optional.empty();
        }
        Rs2Tab.switchToCombatOptionsTab();
        if (!Rs2Widget.clickWidget(STYLE_BUTTON.get(style))
                || !sleepUntil(() -> Microbot.getVarbitPlayerValue(VarPlayerID.COM_MODE) == style, TIMEOUT_MS)) {
            return Optional.of(failedAttempt("Could not set the combat style for " + name(skill)));
        }
        Rs2Tab.switchToInventoryTab();
        return Optional.of(working("Combat style set for " + name(skill)));
    }

    /** Walks to the pen and rests; empty once ready to fight. */
    private Optional<Result> getReady() {
        Optional<Result> walk = walkToPen(place.getPen(), place.getAnimal());
        if (walk.isPresent()) {
            return Optional.of(slowly(walk.get()));
        }
        if (sight.getHitpoints() < place.getRestBelow()) {
            return Optional.of(slowly(waiting("Resting until hitpoints come back")));
        }
        return Optional.empty();
    }

    private Result attack(String purpose) {
        target = freeAnimal(place.getPen(), place.getAnimal());
        if (target == null) {
            // Only now does the gate matter: a chicken that can be reached proves the way is open.
            if (Rs2Tile.isTileReachable(place.getPen())) {
                if (kills > 0) {
                    kills = place.getKillsPerRound(); // time to pick up what lies there
                }
                return slowly(noneFree(place.getPen(), place.getAnimal()));
            }
            return throughGate(place.getPen()) ? slowly(working("Went through the gate of the " + name() + " pen"))
                    : failedAttempt(noWayIn(place.getAnimal()));
        }
        attacked = true;
        Rs2NpcModel animal = target;
        fightAliveAt = now();
        // The hitpoints each fight starts with show in the log what the last one cost.
        return begin("Attacking a " + name() + " for " + purpose + " with " + sight.getHitpoints() + " hitpoints",
                "attack a " + name(), () -> animal.click("Attack"), () -> sight.isFighting() || sight.isTargetKilled(),
                () -> sight.isTargetLost(), TIMEOUT_MS);
    }

    private Result slowly(Result result) {
        slow = true;
        return result;
    }

    @Override
    public boolean quick() {
        return !slow && !missed();
    }

    @Override
    public void stop() {
        super.stop();
        target = null;
        fought = false;
        attacked = false;
    }

    @Override
    protected int respawnPatienceSeconds() {
        return place.getRespawnPatienceSeconds();
    }

    private String name() {
        return place.getAnimal().toLowerCase(Locale.ROOT);
    }

    private static String name(Skill skill) {
        return skill.getName();
    }
}
