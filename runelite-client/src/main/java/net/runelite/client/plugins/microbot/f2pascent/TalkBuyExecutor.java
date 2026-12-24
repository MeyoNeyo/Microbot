package net.runelite.client.plugins.microbot.f2pascent;

import static net.runelite.client.plugins.microbot.util.Global.sleepUntil;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.widgets.Widget;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.util.bank.Rs2Bank;
import net.runelite.client.plugins.microbot.util.dialogues.Rs2Dialogue;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import net.runelite.client.plugins.microbot.util.player.Rs2Player;
import net.runelite.client.plugins.microbot.util.widget.Rs2Widget;

/**
 * Gets an item from an NPC through dialogue rather than a shop (a beer from the Blue Moon Inn
 * bartender, dyes from Aggie), one game action per call: walk there, talk, then pick the first
 * dialogue option that names one of {@code options} or click to continue. A make interface that opens
 * during the talk (Aggie's dyes have one) is answered with {@code itemName}. Done once the inventory
 * holds {@code quantity}. A talk that ends without the item, or a menu without a wanted option, is
 * a failed attempt; {@value #MAX_FAILED_ATTEMPTS} in a row end the step as FAILED (out of coins or
 * ingredients, say). Ingredients the NPC takes per item (two onions per yellow dye) are taken out of
 * the nearest bank first when not carried, for all the items still to get, so the route needs no
 * bank step whose done-check would undo itself as the ingredients are used up. Items are counted by
 * quantity, not by slot: woad leaves stack.
 */
@Slf4j
public class TalkBuyExecutor extends AttemptExecutor {
    static final int MAX_FAILED_ATTEMPTS = 3;
    private static final int ARRIVE_DISTANCE = 4;
    /** How far from the spot the NPC may stand. */
    static final int TALK_RADIUS = 8;
    private static final int DIALOGUE_TIMEOUT_MS = 4000;
    /** Two game ticks: a dialogue page follows on the click within that. */
    private static final int PAGE_TIMEOUT_MS = 1200;
    private static final int PRODUCT_TIMEOUT_MS = 3000;

    private final WorldPoint spot;
    private final String npcName;
    private final String[] options;
    private final int itemId;
    private final int quantity;
    private final String itemName;
    /** Ingredient item id to how many one item takes; empty when the NPC only takes coins. */
    private final Map<Integer, Integer> perItem;
    /** The item count when the current talk began; -1 while not talking. */
    private int countAtTalk = -1;

    /**
     * @param options dialogue options to pick, matched as parts of the option text, for example
     *                "A glass of your finest ale please."
     */
    public TalkBuyExecutor(WorldPoint spot, String npcName, List<String> options, int itemId, int quantity,
            String itemName) {
        this(spot, npcName, options, itemId, quantity, itemName, Map.of());
    }

    public TalkBuyExecutor(WorldPoint spot, String npcName, List<String> options, int itemId, int quantity,
            String itemName, Map<Integer, Integer> perItem) {
        super(MAX_FAILED_ATTEMPTS);
        this.perItem = Map.copyOf(perItem);
        this.spot = spot;
        this.npcName = npcName;
        this.options = options.toArray(String[]::new);
        this.itemId = itemId;
        this.quantity = quantity;
        this.itemName = itemName;
    }

    @Override
    public Result execute(Step step) {
        int have = Rs2Inventory.itemQuantity(itemId);
        if (have >= quantity) {
            countAtTalk = -1;
            return done("Have " + have + " " + itemName);
        }
        // One left open by something else is not this talk's.
        if (countAtTalk >= 0 && Rs2Widget.isProductionWidgetOpen()) {
            return make(have);
        }
        // A menu far from the NPC is somebody else's (a lamp's skill choice, run 2026-12-24): walking closes it.
        if (Rs2Dialogue.isInDialogue() && (countAtTalk >= 0 || !Rs2Dialogue.hasSelectAnOption() || atNpc())) {
            if (Rs2Dialogue.hasSelectAnOption()) {
                if (!Rs2Dialogue.clickOption(options)) {
                    log.info(F2paLog.format("dialogue", "npc", npcName, "wanted", String.join(" | ", options),
                            "shown", shownOptions()));
                    return failedAttempt("No option to get a " + itemName + " from " + npcName);
                }
                if (countAtTalk < 0) {
                    // A menu that was already open (a human click) is this talk once it is answered.
                    countAtTalk = have;
                }
                // Until the answer is taken, the menu still shows: do not answer it twice.
                sleepUntil(() -> !Rs2Dialogue.hasSelectAnOption(), PAGE_TIMEOUT_MS);
                return talking(have);
            }
            if (Rs2Dialogue.hasContinue()) {
                Rs2Dialogue.clickContinue();
                sleepUntil(() -> !Rs2Dialogue.hasContinue(), PAGE_TIMEOUT_MS);
            }
            return talking(have);
        }
        if (countAtTalk >= 0 && have <= countAtTalk && sleepUntil(
                () -> Rs2Dialogue.isInDialogue() || Rs2Widget.isProductionWidgetOpen()
                        || Rs2Inventory.itemQuantity(itemId) > countAtTalk, PAGE_TIMEOUT_MS)) {
            // Between two pages no dialogue shows for a moment: the talk was not over yet.
            return waiting("Talking to " + npcName);
        }
        if (countAtTalk >= 0) {
            boolean gained = have > countAtTalk;
            countAtTalk = -1;
            if (!gained) {
                return failedAttempt("Talked to " + npcName + " but got no " + itemName);
            }
        }
        Optional<Map.Entry<Integer, Integer>> shortIngredient = perItem.entrySet().stream()
                .filter(e -> Rs2Inventory.itemQuantity(e.getKey()) < e.getValue())
                .sorted(Map.Entry.comparingByKey())
                .findFirst();
        if (shortIngredient.isPresent()) {
            return fetchIngredient(shortIngredient.get().getKey(), shortIngredient.get().getValue() * (quantity - have));
        }
        if (Rs2Bank.isOpen()) {
            Rs2Bank.closeBank();
            return working("Ingredients taken out of the bank");
        }
        Optional<Result> walk = walkTo(spot, TALK_RADIUS, ARRIVE_DISTANCE, npcName + " for a " + itemName);
        if (walk.isPresent()) {
            return walk.get();
        }
        if (!Microbot.getRs2NpcCache().query().withName(npcName).within(spot, TALK_RADIUS).interact("Talk-to")
                || !sleepUntil(() -> Rs2Dialogue.isInDialogue() || Rs2Widget.isProductionWidgetOpen(),
                        DIALOGUE_TIMEOUT_MS)) {
            return failedAttempt("Could not talk to " + npcName);
        }
        countAtTalk = have;
        return waiting("Talking to " + npcName);
    }

    private boolean atNpc() {
        WorldPoint here = Rs2Player.getWorldLocation();
        return here != null && here.distanceTo(spot) <= TALK_RADIUS;
    }

    private Result make(int have) {
        if (quantity - have == 1) {
            // The menu remembers "All", which would use up ingredients meant for another step.
            Rs2Widget.enableQuantityOption("1");
        }
        // Its answer is no proof: it is also false when a page follows the item. The inventory tells.
        Rs2Widget.handleProcessingInterface(itemName);
        if (!sleepUntil(() -> Rs2Inventory.itemQuantity(itemId) > have, PRODUCT_TIMEOUT_MS)) {
            countAtTalk = -1;
            return failedAttempt("Chose but got no " + itemName + " from " + npcName);
        }
        return working("Got a " + itemName + " from " + npcName);
    }

    private static String shownOptions() {
        return Rs2Dialogue.getDialogueOptions().stream().map(Widget::getText).collect(Collectors.joining(" | "));
    }

    private Result fetchIngredient(int id, int wanted) {
        if (!Rs2Bank.isOpen()) {
            if (!Rs2Bank.walkToBankAndUseBank() || !Rs2Bank.isOpen()) {
                return failedAttempt("Could not reach or open a bank for the " + itemName + " ingredients");
            }
            return working("Bank opened for the " + itemName + " ingredients");
        }
        int carried = Rs2Inventory.itemQuantity(id);
        if (Rs2Bank.count(id) < wanted - carried) {
            Rs2Bank.closeBank();
            return failed("Not enough of item " + id + " in the bank for " + (quantity - Rs2Inventory.itemQuantity(itemId))
                    + " " + itemName);
        }
        if (!Rs2Bank.withdrawX(id, wanted - carried) || !sleepUntil(() -> Rs2Inventory.itemQuantity(id) >= wanted, DIALOGUE_TIMEOUT_MS)) {
            return failedAttempt("Could not take item " + id + " out of the bank");
        }
        return working("Took item " + id + " out of the bank");
    }

    @Override
    public void stop() {
        super.stop();
        countAtTalk = -1;
    }

    private Result talking(int have) {
        String talk = "Talking to " + npcName + " (" + itemName + " " + have + "/" + quantity + ")";
        // Pages left of an earlier talk (the last dye's) are clicked away, but are not this talk.
        return countAtTalk >= 0 && have > countAtTalk ? working(talk) : waiting(talk);
    }
}
