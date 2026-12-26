package net.runelite.client.plugins.microbot.f2pascent;

import java.time.Clock;
import java.time.Duration;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.coords.WorldArea;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.ObjectID1;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.api.tileobject.models.Rs2TileObjectModel;
import net.runelite.client.plugins.microbot.util.Global;
import net.runelite.client.plugins.microbot.util.death.DeathsOfficeLocation;
import net.runelite.client.plugins.microbot.util.death.Rs2Death;
import net.runelite.client.plugins.microbot.util.dialogues.Rs2Dialogue;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import net.runelite.client.plugins.microbot.util.player.Rs2Player;
import net.runelite.client.plugins.microbot.util.player.Rs2Pvp;
import net.runelite.client.plugins.microbot.util.walker.Rs2Walker;

/**
 * After a death, gets back what was dropped, before the route goes on: also in the middle of a quest, after a
 * failed step and after a restart of the client. Death is asked first: he empties a standing grave at once,
 * free for what the route carries (items under 100,000 coins each). Only when he names a price, or
 * {@value #MAX_FAILED_ATTEMPTS} visits fail, the player walks to the grave and takes what is free there. That is not
 * tried in the Wilderness, where the walker cannot come ({@link #FORTRESS}, an instance), or when the player
 * died again on the way to it: what killed them twice would do so a third time.
 *
 * <p>A grave that runs out after fifteen minutes, or is still there at the next death, goes to Death, who
 * keeps the items for good. They are fetched from him before the next step: the coins may be among them.
 * If neither way works, melee is trained until it runs out: the route misses what is in it, and
 * its timer stops while the player idles.
 *
 * <p>Every death logs {@code event=grave} with result {@code emptied}, {@code left} or {@code none}; a
 * test run closes the client only after it (scripts/fork/f2pa-events.mjs).
 */
@Slf4j
final class GraveCollector implements Prep {
    static final int MAX_FAILED_ATTEMPTS = 3;
    /** Longer than dying and respawning takes; the grave shows only after that. */
    static final int NO_GRAVE_TICKS = Ticks.in(15_000);
    /** For a grave that stood and was left: only a new death hides it for a moment, and that one is on record. */
    private static final int RAN_OUT_TICKS = Ticks.in(3_000);
    /** How long a grave stands at least. */
    static final Duration GRAVE_LASTS = Duration.ofMinutes(15);
    /** The Black Knights' Fortress inside: guards at the door, and secret doors and ladders the walker does not know. */
    static final WorldArea FORTRESS = new WorldArea(3007, 3504, 26, 16, 0);
    /**
     * The one entrance used. Microbot knows only the object of a grave as the way in; Edgeville, nearest in
     * the run of 2026-12-24, has another one and was never found.
     */
    static final WorldPoint OFFICE = DeathsOfficeLocation.LUMBRIDGE.getEntrance();
    private static final int AT_THE_OFFICE = 6;
    private static final int ENTER_MS = 10_000;
    /** Walking up to Death and his talk; the runner leaves the domain when this visit ends. */
    private static final int TALK_MS = 20_000;
    private static final int ITEMS_SHOW_MS = 2_000;
    private static final Pattern PRICE = Pattern.compile("[1-9][\\d,]*(<[^>]*>|\\s)*(coins|gp)");
    /** Instances are built from here on; the walker cannot come there, and the grave stands outside. */
    private static final String BRING = "Bring my items here now";
    private static final int INSTANCES_FROM_X = 6400;
    private static final Set<String> TRAINING = Set.of(F2pRoute.MELEE_20, F2pRoute.SAVE_BONES, F2pRoute.MELEE_30, F2pRoute.MELEE_40, F2pRoute.HITPOINTS_40);
    private static final int FREE_ITEMS_ONLY = 0;
    /** Close enough that the nearest grave is the player's own. */
    private static final int AT_THE_SPOT = 5;

    private final DeathLog deaths;
    private final Clock clock;
    /** How a talk with Death ended: his items are shown, they cost money, or neither. */
    enum Talk { OPEN, PRICED, SHUT }

    private final Supplier<Talk> askDeath;
    /** What is done while a grave that was left runs out. */
    private final StepExecutor meanwhile;
    private boolean meanwhileOver;
    private boolean waits;
    private boolean looks;
    /** The death being dealt with; null when there is none. */
    private DeathLog.Death death;
    private boolean graveSeen;
    /** Not gone to: Death is asked, or it was given up. */
    private boolean graveLeft;
    /** The grave can still be walked to when Death does not help. */
    private boolean mayWalk;
    /** Tried to reach the grave of {@link #death}. */
    private boolean onTheWay;
    private boolean officeLeft;
    private boolean officeSeen;
    /** Decided in {@link #due}: the grave's varbit is briefly zero while the player dies. */
    private boolean fromDeath;
    private int failedAttempts;
    private int noGraveTicks;
    private int unrecordedTicks;
    private boolean missed;

    GraveCollector(DeathLog deaths) {
        this(deaths, Clock.systemUTC(), () -> enterOffice() ? talkToDeath() : Talk.SHUT, new TrainMeleeExecutor(30));
    }

    GraveCollector(DeathLog deaths, Clock clock, Supplier<Talk> askDeath, StepExecutor meanwhile) {
        this.deaths = deaths;
        this.clock = clock;
        this.askDeath = askDeath;
        this.meanwhile = meanwhile;
    }

    /** Microbot's own clicks "Enter Death's Domain"; the game calls it "Enter" (run of 2026-12-24). */
    private static boolean enterOffice() {
        if (Rs2Death.isInDeathsOffice()) {
            return true;
        }
        Rs2TileObjectModel entrance = Microbot.getRs2TileObjectCache().query()
                .withId(ObjectID1.DEATH_OFFICE_ACCESS_GRAVE).nearest();
        return entrance != null && entrance.click("Enter") && Global.sleepUntil(Rs2Death::isInDeathsOffice, ENTER_MS);
    }

    /** As Microbot's own, with more time, and what Death says in the log: he may have nothing to give. */
    private static Talk talkToDeath() {
        Set<String> said = new LinkedHashSet<>();
        AtomicBoolean priced = new AtomicBoolean();
        boolean ended = Global.sleepUntil(() -> priced.get() || Rs2Death.isDeathsOfficeOpen(), () -> {
            said.add(Rs2Dialogue.getDialogueText());
            if (Rs2Dialogue.hasContinue()) {
                Rs2Dialogue.clickContinue();
            } else if (Rs2Dialogue.hasSelectAnOption()) {
                List<String> options = Rs2Dialogue.getDialogueOptions().stream().map(Widget::getText).collect(Collectors.toList());
                Optional<String> answer = answer(options, String.join(" ", said));
                answer.ifPresent(Rs2Dialogue::clickOption);
                priced.set(answer.isEmpty() && (options.stream().anyMatch(option -> option.contains(BRING))
                        || PRICE.matcher(String.join(" ", said)).find()));
                said.addAll(options);
            }
        }, TALK_MS, 600);
        Talk talk = priced.get() ? Talk.PRICED : ended ? Talk.OPEN : Talk.SHUT;
        log.info(F2paLog.format("office", "talk", talk, "said", String.join(" | ", said)));
        return talk;
    }

    /** What to pick in Death's menus: the grave's items, else what he keeps; yes, unless he names a price. */
    static Optional<String> answer(List<String> options, String said) {
        for (String wanted : List.of("collect the items from that gravestone", "have you got anything for me")) {
            Optional<String> found = options.stream().filter(option -> option.contains(wanted)).findFirst();
            if (found.isPresent()) {
                return found;
            }
        }
        if (PRICE.matcher(said).find()) {
            return Optional.empty();
        }
        // "I'll pay your fee", so only when he said that there is none.
        Optional<String> bring = options.stream().filter(option -> option.contains(BRING)).findFirst();
        if (bring.isPresent()) {
            return bring.filter(option -> said.replaceAll("(<[^>]*>|\\s)+", " ").contains("free for this reclaim"));
        }
        return options.stream().filter(option -> option.startsWith("Yes")).findFirst();
    }

    @Override
    public boolean due(Step step, AccountState account) {
        Optional<DeathLog.Death> last = recorded();
        fromDeath = false;
        waits = false;
        looks = false;
        if (last.isEmpty()) {
            death = null;
            if (unrecordedTicks > 0) {
                // A grave from before the client started: no bank and no quest until it is known what it is.
                looks = true;
                return true;
            }
        } else if (graveDue(last.get(), step)) {
            return true;
        }
        if (death != null && !Rs2Death.hasGrave()) {
            // It is not known yet what became of the grave. One that was left is worth a short wait: the
            // step would walk off without what is in it.
            looks = graveSeen && graveLeft;
            return looks;
        }
        if (inTheFortress()) {
            return false;
        }
        if (officeLeft || !deaths.keptByDeath() && death == null) {
            waits = death != null && !meanwhileOver && !TRAINING.contains(step.getId());
            return waits;
        }
        if (!officeSeen) {
            officeSeen = true;
            failedAttempts = 0;
            log.info(F2paLog.format("grave", "result", "pending", "step", step.getId(), "at", "Death's Office"));
        }
        fromDeath = true;
        return true;
    }

    /** A grave that keeps standing with no death on record is one all the same; an emptied one is gone at once. */
    private Optional<DeathLog.Death> recorded() {
        Optional<DeathLog.Death> last = deaths.last();
        unrecordedTicks = last.isEmpty() && Rs2Death.hasGrave() ? unrecordedTicks + 1 : 0;
        if (unrecordedTicks <= RAN_OUT_TICKS) {
            return last;
        }
        unrecordedTicks = 0;
        deaths.record(spotFromTheGame().orElse(DeathLog.UNKNOWN), clock.instant());
        deaths.save();
        return deaths.last();
    }

    /** Where the game says the death was; empty when it does not say, or names a spot inside an instance. */
    private static Optional<WorldPoint> spotFromTheGame() {
        int coord = Microbot.getVarbitPlayerValue(VarPlayerID.GRAVESTONE_CREATION_DEATH_COORD);
        WorldPoint spot = WorldPoint.fromCoord(coord);
        log.info(F2paLog.format("gravecoord", "raw", coord, "spot", spot));
        return coord <= 0 || spot.getX() >= INSTANCES_FROM_X ? Optional.empty() : Optional.of(spot);
    }

    private boolean graveDue(DeathLog.Death last, Step step) {
        if (death == null || !death.equals(last) && !onTheWay) {
            start(last, step);
        } else if (!death.equals(last)) {
            start(last, step);
            leaveGrave("died again before it was emptied");
        }
        if (Rs2Death.hasGrave()) {
            graveSeen = true;
            noGraveTicks = 0;
            return !graveLeft;
        }
        if (noGraveTicks < (graveSeen && graveLeft ? RAN_OUT_TICKS : NO_GRAVE_TICKS)) {
            noGraveTicks++;
            return false;
        }
        if (graveSeen || Duration.between(death.getTime(), clock.instant()).compareTo(GRAVE_LASTS) >= 0) {
            log.info(F2paLog.format("grave", "result", "left", "reason", "ran out"));
            deaths.ranOut(death);
            death = null;
            officeLeft = false;
            officeSeen = false;
        } else {
            // A grave would still stand: this death dropped nothing.
            settle("none", step);
        }
        return false;
    }

    private void start(DeathLog.Death last, Step step) {
        death = last;
        graveSeen = false;
        graveLeft = true;
        onTheWay = false;
        meanwhileOver = false;
        officeLeft = false;
        officeSeen = false;
        failedAttempts = 0;
        noGraveTicks = 0;
        WorldPoint spot = death.getSpot();
        log.info(F2paLog.format("grave", "result", "pending", "step", step.getId(), "at", spot,
                "remaining", Rs2Death.getGraveTimeRemaining()));
        spotFromTheGame();
        mayWalk = Rs2Pvp.getWildernessLevelFrom(spot) == 0 && !inFortress(spot) && !spot.equals(DeathLog.UNKNOWN)
                && spot.getX() < INSTANCES_FROM_X;
    }

    /** Death keeps the items; a quest that got this far goes first. */
    private static boolean inTheFortress() {
        WorldPoint here = Rs2Player.getWorldLocation();
        return here != null && inFortress(here);
    }

    private static boolean inFortress(WorldPoint spot) {
        return FORTRESS.contains(new WorldPoint(spot.getX(), spot.getY(), FORTRESS.getPlane()));
    }

    @Override
    public String make(Step step, AccountState account) {
        missed = false;
        if (looks) {
            return "Seeing what became of the grave";
        }
        if (waits) {
            meanwhileOver = meanwhile.execute(step) != StepExecutor.Result.WORKING;
            missed = meanwhile.missed();
            return "Until the grave runs out: " + meanwhile.status();
        }
        return fromDeath ? fetchFromDeath(step) : emptyGrave(step);
    }

    private String emptyGrave(Step step) {
        onTheWay = true;
        // Microbot forgets the spot when the client restarts, and then cannot walk there itself.
        WorldPoint known = Rs2Death.getLastDeathLocation();
        if (known != null && !known.equals(death.getSpot())) {
            // A spot inside an instance, where nobody can walk to.
            Rs2Death.clearDeathState();
            known = null;
        }
        boolean there = known != null || Rs2Walker.walkTo(death.getSpot(), AT_THE_SPOT);
        boolean handled = there && Rs2Death.recoverItems(FREE_ITEMS_ONLY);
        if (deaths.last().filter(last -> !last.equals(death)).isPresent()) {
            // Died on the way: the next look at it leaves the grave, this result is about nothing.
            return "Died again on the way to the grave";
        }
        // An emptied grave is gone; recoverItems can still call that a failure when nothing had a fee.
        if (handled || there && !Rs2Death.hasGrave()) {
            settle("emptied", step);
            return "Emptied the grave";
        }
        // A death that dropped nothing leaves an earlier grave standing, somewhere else.
        String reason = failed(there && Rs2Death.getGrave() == null ? "No grave at the spot" : "Could not empty the grave");
        if (failedAttempts >= MAX_FAILED_ATTEMPTS) {
            failedAttempts = 0;
            leaveGrave(reason);
        }
        return reason;
    }

    /** One "take all" can leave items behind with room to spare: go on for as long as it takes some. */
    private static boolean takeAll() {
        Map<Integer, Integer> wanted = new HashMap<>();
        Rs2Death.getDeathsOfficeItems().forEach(item -> wanted.merge(item.getId(), item.getQuantity(), Integer::sum));
        wanted.replaceAll((id, quantity) -> quantity + Rs2Inventory.itemQuantity(id));
        int before = Integer.MAX_VALUE;
        for (int left = Rs2Death.getDeathsOfficeItems().size(); left < before; left = Rs2Death.getDeathsOfficeItems().size()) {
            // His window goes on listing what he handed over (run of 2026-12-24T22-34-15): the inventory decides.
            if (left == 0 || Rs2Death.reclaimAll() || wanted.entrySet().stream()
                    .allMatch(item -> Rs2Inventory.itemQuantity(item.getKey()) >= item.getValue())) {
                return true;
            }
            before = left;
        }
        return false;
    }

    private String fetchFromDeath(Step step) {
        Talk talk = Talk.SHUT;
        boolean open = (Rs2Death.isInDeathsOffice() || Rs2Walker.walkTo(OFFICE, AT_THE_OFFICE))
                && (talk = askDeath.get()) == Talk.OPEN;
        boolean empty = open && !Global.sleepUntil(() -> !Rs2Death.getDeathsOfficeItems().isEmpty(), ITEMS_SHOW_MS);
        int items = empty || !open ? 0 : Rs2Death.getDeathsOfficeItems().size();
        boolean taken = open && !empty && takeAll();
        if (open && !taken) {
            log.warn(F2paLog.format("office", "left", Rs2Death.getDeathsOfficeItems().stream()
                    .map(item -> item.getQuantity() + " " + item.getName()).collect(Collectors.joining(", "))));
        }
        Rs2Death.closeInterfaces();
        boolean graveStands = death != null && Rs2Death.hasGrave();
        if (taken && death != null && !graveStands) {
            Rs2Death.clearDeathState();
            deaths.forget(death);
            death = null;
        }
        if (empty && !graveStands) {
            deaths.fetchedFromDeath();
            officeSeen = false;
            log.info(F2paLog.format("grave", "result", "none", "step", step.getId(), "from", "Death"));
            return "Death keeps nothing";
        }
        if (taken && !graveStands) {
            deaths.fetchedFromDeath();
            officeSeen = false;
            log.info(F2paLog.format("grave", "result", "emptied", "step", step.getId(), "from", "Death", "items", items));
            return "Took the dropped items back from Death";
        }
        String reason = failed("Could not get the items back from Death");
        if (graveStands && mayWalk && (talk == Talk.PRICED || failedAttempts >= MAX_FAILED_ATTEMPTS)) {
            mayWalk = false;
            graveLeft = false;
            failedAttempts = 0;
            log.info(F2paLog.format("grave", "result", "pending", "step", step.getId(), "at", death.getSpot(), "death", talk));
            return reason + ", walking to the grave";
        }
        if (failedAttempts >= MAX_FAILED_ATTEMPTS) {
            // Death keeps the items, and the next start of the client tries again.
            officeLeft = true;
            log.warn(F2paLog.format("grave", "result", "left", "reason", reason));
        }
        return reason;
    }

    private String failed(String what) {
        missed = true;
        failedAttempts++;
        return what + (Rs2Inventory.isFull() ? ", inventory full" : "") + " (" + failedAttempts + "/" + MAX_FAILED_ATTEMPTS + ")";
    }

    private void settle(String result, Step step) {
        Rs2Death.clearDeathState();
        deaths.forget(death);
        death = null;
        log.info(F2paLog.format("grave", "result", result, "step", step.getId()));
    }

    /** What is in it goes to Death when it runs out. */
    private void leaveGrave(String reason) {
        graveLeft = true;
        mayWalk = false;
        log.warn(F2paLog.format("grave", "result", "left", "reason", reason, "remaining", Rs2Death.getGraveTimeRemaining()));
    }

    @Override
    public boolean missed() {
        return missed;
    }

    /** A grave runs out, so it goes before anything else; what Death keeps can wait until the step is not busy. */
    @Override
    public boolean interruptsStep() {
        return Rs2Death.hasGrave() && !(graveLeft && officeLeft);
    }

    /** The step may be waiting for the very items that were dropped. */
    @Override
    public boolean beforeRequirements() {
        return true;
    }

    @Override
    public boolean afterFailure() {
        return true;
    }
}
