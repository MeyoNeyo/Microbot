package net.runelite.client.plugins.microbot.f2pascent;

import static net.runelite.client.plugins.microbot.util.Global.sleepUntil;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.util.bank.Rs2Bank;
import net.runelite.client.plugins.microbot.util.dialogues.Rs2Dialogue;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import net.runelite.client.plugins.microbot.util.player.Rs2Player;
import net.runelite.client.plugins.microbot.util.walker.WalkerState;

/**
 * Gets an item from an NPC through dialogue rather than a shop (a beer from the Blue Moon Inn
 * bartender, dyes from Aggie), one game action per call: walk there, talk, then pick the first
 * dialogue option that names one of {@code options} or click to continue. Done once the inventory
 * holds {@code quantity}. A talk that ends without the item, or a menu without a wanted option, is
 * a failed attempt; {@value #MAX_FAILED_ATTEMPTS} in a row end the step as FAILED (out of coins or
 * ingredients, say). Ingredients the NPC takes per item (two onions per yellow dye) are taken out of
 * the nearest bank first when not carried, for all the items still to get, so the route needs no
 * bank step whose done-check would undo itself as the ingredients are used up.
 */
public class TalkBuyExecutor implements StepExecutor {
    private final Approach approach = new Approach();
    static final int MAX_FAILED_ATTEMPTS = 3;
    private static final int ARRIVE_DISTANCE = 4;
    /** How far from the spot the NPC may stand. */
    static final int TALK_RADIUS = 8;
    private static final int DIALOGUE_TIMEOUT_MS = 4000;

    private final WorldPoint spot;
    private final String npcName;
    private final String[] options;
    private final int itemId;
    private final int quantity;
    private final String itemName;
    /** Ingredient item id to how many one item takes; empty when the NPC only takes coins. */
    private final Map<Integer, Integer> perItem;
    private int failedAttempts;
    /** The item count when the current talk began; -1 while not talking. */
    private int countAtTalk = -1;
    private String status = "Not started";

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
        int have = Rs2Inventory.count(itemId);
        if (have >= quantity) {
            failedAttempts = 0;
            countAtTalk = -1;
            status = "Have " + have + " " + itemName;
            return Result.DONE;
        }
        if (Rs2Dialogue.isInDialogue()) {
            if (Rs2Dialogue.hasSelectAnOption()) {
                if (!Rs2Dialogue.clickOption(options)) {
                    return failedAttempt("No option to get a " + itemName + " from " + npcName);
                }
                return talking(have);
            }
            if (Rs2Dialogue.hasContinue()) {
                Rs2Dialogue.clickContinue();
            }
            return talking(have);
        }
        Optional<Map.Entry<Integer, Integer>> shortIngredient = perItem.entrySet().stream()
                .filter(e -> Rs2Inventory.count(e.getKey()) < e.getValue())
                .sorted(Map.Entry.comparingByKey())
                .findFirst();
        if (shortIngredient.isPresent()) {
            return fetchIngredient(shortIngredient.get().getKey(), shortIngredient.get().getValue() * (quantity - have));
        }
        if (Rs2Bank.isOpen()) {
            Rs2Bank.closeBank();
            return working("Ingredients taken out of the bank");
        }
        if (countAtTalk >= 0) {
            boolean gained = have > countAtTalk;
            countAtTalk = -1;
            if (!gained) {
                return failedAttempt("Talked to " + npcName + " but got no " + itemName);
            }
        }
        WorldPoint here = Rs2Player.getWorldLocation();
        if (here == null || here.getPlane() != spot.getPlane() || here.distanceTo(spot) > TALK_RADIUS) {
            WalkerState walk = approach.step(spot, ARRIVE_DISTANCE);
            if (walk == WalkerState.MOVING) {
                status = "Walking to " + npcName + " for a " + itemName;
                return Result.WORKING;
            }
            if (walk != WalkerState.ARRIVED) {
                return failedAttempt("Could not get to " + npcName + " (" + walk + ")");
            }
        }
        if (!Microbot.getRs2NpcCache().query().withName(npcName).within(spot, TALK_RADIUS).interact("Talk-to")
                || !sleepUntil(Rs2Dialogue::isInDialogue, DIALOGUE_TIMEOUT_MS)) {
            return failedAttempt("Could not talk to " + npcName);
        }
        countAtTalk = have;
        status = "Talking to " + npcName;
        return Result.WORKING;
    }

    private Result fetchIngredient(int id, int wanted) {
        if (!Rs2Bank.isOpen()) {
            if (!Rs2Bank.walkToBankAndUseBank() || !Rs2Bank.isOpen()) {
                return failedAttempt("Could not reach or open a bank for the " + itemName + " ingredients");
            }
            return working("Bank opened for the " + itemName + " ingredients");
        }
        int carried = Rs2Inventory.count(id);
        if (Rs2Bank.count(id) < wanted - carried) {
            Rs2Bank.closeBank();
            status = "Not enough of item " + id + " in the bank for " + (quantity - Rs2Inventory.count(itemId))
                    + " " + itemName;
            return Result.FAILED;
        }
        if (!Rs2Bank.withdrawX(id, wanted - carried) || !sleepUntil(() -> Rs2Inventory.count(id) >= wanted, DIALOGUE_TIMEOUT_MS)) {
            return failedAttempt("Could not take item " + id + " out of the bank");
        }
        return working("Took item " + id + " out of the bank");
    }

    private Result working(String what) {
        failedAttempts = 0;
        status = what;
        return Result.WORKING;
    }

    @Override
    public void stop() {
        approach.reset();
        countAtTalk = -1;
    }

    @Override
    public String status() {
        return status;
    }

    private Result talking(int have) {
        if (countAtTalk < 0) {
            // A dialogue that was already open (a human click) counts as this talk.
            countAtTalk = have;
        } else if (have > countAtTalk) {
            failedAttempts = 0;
            countAtTalk = have;
        }
        status = "Talking to " + npcName + " (" + itemName + " " + have + "/" + quantity + ")";
        return Result.WORKING;
    }

    private Result failedAttempt(String reason) {
        failedAttempts++;
        status = reason + " (" + failedAttempts + "/" + MAX_FAILED_ATTEMPTS + ")";
        return failedAttempts < MAX_FAILED_ATTEMPTS ? Result.WORKING : Result.FAILED;
    }
}
