# F2P Ascent: interleaved questing route and item ledger

Status: **draft from the OSRS Wiki, not validated in game.** Companion to
[f2p-route.md](f2p-route.md): that file fixes the phases and decisions. This file fixes the
**order of actions** in the questing phase, because the efficient route works on several
quests per trip and collects items for later quests on the way. The Quest Helper does one
quest at a time and cannot do this, so F2P Ascent plans the trips itself.

Base source: the wiki's *Optimal quest guide/Free-to-play/Ironman* (marked incomplete; it
omits The Ides of Milk) plus the quest pages listed under [Sources](#sources). No source gives
tile-level walking steps; within a step, walking and dialogue are the executor's job.

Changes from the wiki order for this account: **Shield of Arrav is skipped** (needs a second
player). Learning the Ropes is already done. Lamps all go to Prayer.

## 1. The route as trips

Each trip is one area visit. A trip has *tasks* of four kinds: `START` a quest, `QUEST` (do
quest stages), `GATHER` an item for now or later, `FINISH` a quest.

| # | Trip (area) | Tasks |
|---|---|---|
| 1 | Lumbridge castle | Bank everything (room for wool). START Cook's Assistant, Rune Mysteries, The Restless Ghost. GATHER pot + bucket (kitchen/cellar or general store 1/2 gp) |
| 2 | Lumbridge farms + mill | GATHER egg, bucket of milk (dairy cow), grain → flour. GATHER **an extra pot of flour** (Prince Ali; the pie and bread are bought since 2026-12-21). FINISH Cook's Assistant |
| 3 | Fred's farm + castle wheel | Sheep Shearer: shear 20 + **3 extra** wool, spin all (castle 2nd floor). FINISH. GATHER **5 onions** behind Fred's house (4 → 2 yellow dye, 1 Witch's Potion) |
| 4 | Lumbridge → Draynor | START X Marks the Spot (Veos, Sheared Ram), digs at Bob's axes and castle back door. Wizards' Tower: give air talisman to Sedridor (Rune Mysteries). Draynor: START Vampyre Slayer, GATHER **garlic** (Morgan's house, upstairs). X Marks digs at Draynor jail and pig pen |
| 5 | Port Sarim + Karamja | X Marks: casket to Veos at the north dock → FINISH (lamp → Prayer). START Pirate's Treasure, rum run. (Beads for Imp Catcher are **not** farmed here: see trip 12) |
| 6 | Varrock (east) | Rune Mysteries: Aubury. START Demon Slayer, do its Varrock steps. Refill bucket of water |
| 7 | Varrock (south) + Barbarian Village | Romeo & Juliet → FINISH. GATHER **≥5 redberries** (bushes west of SE Varrock mine), **cooked meat** (Barbarian Village pub), **7 clay** (SW Varrock mine: 6 Doric's, 1 soft clay), **pink skirt** (Thessalia). Blue Moon Inn: Vampyre Slayer and Pirate's Treasure stages |
| 8 | Draynor village | The Restless Ghost and Prince Ali in parallel: skin paste (Aggie), wig (Ned, from wool), key print (Lady Keli), rope (Ned). GATHER **1 red dye, 2 yellow dye** from Aggie (redberries/onions + 5 gp each) |
| 9 | Mudfoot's Big Adventure | Run via Account Starter *Quest only*. Lamps → Prayer |
| 10 | Al Kharid | Prince Ali stages; START Misthalin Mystery between them. GATHER 5 copper + 1 tin, smelt **1 bronze bar** (Al Kharid furnace); bank spare copper for Doric's |
| 11 | Misthalin Mystery | FINISH |
| 12 | Wizards' Tower | (Imp Catcher moved to after The Corsair Curse: the 4 beads are bought on the Grand Exchange once trading unlocks; imps drop them too rarely for this account's damage.) Rune Mysteries → FINISH. GATHER ghost's skull (Restless Ghost), silverlight key part (Wizard Traiborn, needs 25 bones) |
| 13 | Draynor Manor | Ernest the Chicken → FINISH. GATHER **bronze med helm** on the way out (Black Knights' Fortress) |
| 14 | Draynor Manor | Vampyre Slayer → FINISH (needs melee ~20 + food, or safespot). Training gate before this trip |
| 15 | Falador | Doric's Quest → FINISH (6 clay, 4 copper, 2 iron ore; Mining 15 for iron). GATHER **cabbage** (Falador farm), **iron chainbody** (Wayne's Chains), **2 woad leaves** (Wyson, 20 gp). Pirate's Treasure: dig in Falador Park → FINISH. START Black Knights' Fortress, The Knight's Sword |
| 16 | Goblin Village | Goblin Diplomacy → FINISH (3 goblin mail from crates, blue + orange dye) |
| 17 | Black Knights' Fortress | FINISH (bronze med helm, iron chainbody, cabbage). START Below Ice Mountain on the way |
| 18 | Varrock | Demon Slayer → FINISH (Delrith lvl 27) |
| 19 | Ice Mountain | Below Ice Mountain → FINISH (bread, cooked meat, knife). Teleport to Lumbridge |
| 20 | Lumbridge + Al Kharid | The Restless Ghost → FINISH. Prince Ali → FINISH. Bake **redberry pie** next to the Al Kharid bank |
| 21 | Shantay Pass → Port Sarim | The Knight's Sword stages with Thurgo (pie), giant rat meat, eye of newt (Betty, 3 gp) |
| 22 | Port Sarim + Rimmington | Witch's Potion → FINISH. The Corsair Curse (needs ~20-30 combat) → FINISH |
| 23 | Falador + Asgarnian Ice Dungeon | The Knight's Sword → FINISH (2 iron bars, blurite ore, Sir Vyvin's portrait; Mining 10, Cooking 10) |
| 24 | Lumbridge cows | The Ides of Milk → FINISH (not in the wiki ironman order; placed after the combat gates) |
| 25 | Dragon Slayer I | Only after the readiness check in f2p-route.md |

Training gates between trips (from f2p-route.md): melee ~20 before trip 14; Mining 15 before
trip 15; Mining 10 + Cooking 10 + iron bars before trip 23; melee ~30 before trip 22.

## 2. Item ledger

The ledger is what drives inventory management: for every item, where it comes from and
which tasks still consume it. An item with **no remaining consumer** is surplus.

| Item | Qty | Source (free/cheap F2P) | Consumed by (trip) | After use |
|---|---|---|---|---|
| Pot | 1+ | Lumbridge kitchen / general store 1 gp | Flour (2) | Reused for every flour |
| Bucket | 1 | Castle cellar / general store 2 gp | Milk (2), water (6) | Keep until Prince Ali done |
| Egg, bucket of milk, pot of flour | 1 each | Lumbridge farms, mill | Cook's Assistant (2) | — |
| Pot of flour (extra) | 1 | Mill | Prince Ali (8/10) | — |
| Shears | 1 | Fred | Sheep Shearer (3) | **Drop** after trip 3 |
| Ball of wool | 20 + 3 | Sheep + spinning wheel | Sheep Shearer (3); wig (8) | — |
| Onion | 5 | Fred's backyard | Yellow dye ×2 (8), Witch's Potion (22) | — |
| Spade | 1 | Not found in the pages read | X Marks (4-5) | Drop after X Marks unless needed |
| Garlic | 1 | Morgan's house | Vampyre Slayer (14) | — |
| Beer | 3 | Blue Moon Inn bartender, 2 gp (dialogue) | Prince Ali (10) | — |
| Coloured beads | 4 | Grand Exchange (after the trade unlock) | Imp Catcher (end of block B) | — |
| Redberries | 4 | Bushes by SE Varrock mine | Red dye (8), Prince Ali (10) | — |
| Cooked meat | 1 | Barbarian Village pub | Below Ice Mountain (19) | — |
| Clay | 7 | SW Varrock mine | Doric's ×6 (15), soft clay ×1 (10) | — |
| Pink skirt | 1 | Thessalia, Varrock | Prince Ali (10) | — |
| Rope | 1 | Ned, Draynor (15-18 gp) | Prince Ali (10) | — |
| Red dye / yellow dye | 1 / 2 | Aggie (ingredients + 5 gp) | Orange dye (16), Prince Ali (10) | — |
| Copper ore / tin ore | 5+4 / 1 | Mines | Bronze bar (10), Doric's (15) | — |
| Bronze bar | 1 | Al Kharid furnace | Prince Ali (10) | — |
| Bones | 25 (guide notes say 23; confirm) | Kills | Silverlight key part, Demon Slayer (12) | Bury the rest (Prayer) |
| Bronze med helm | 1 | Draynor Manor | Black Knights' Fortress (17) | — |
| Iron ore | 2 | Mining 15 | Doric's (15) | — |
| Cabbage | 1 | Falador farm | Black Knights' Fortress (17) | — |
| Iron chainbody | 1 | Wayne's Chains, Falador | Black Knights' Fortress (17) | — |
| Woad leaves | 2 | Wyson, Falador (20 gp) | Blue dye (16) | — |
| Knife | 1 | Spawn/shop (location to confirm) | Below Ice Mountain (19) | Keep (tool) |
| Eye of newt | 1 | Betty, Port Sarim (3 gp) | Witch's Potion (22) | — |
| Iron bar | 2 | Smelt own iron | Knight's Sword (23) | — |
| Blurite ore | 1 | Asgarnian Ice Dungeon | Knight's Sword (23) | — |

Coins needed early: about 66 gp for Pirate's Treasure, 15-18 gp rope, toll 10 gp per Al Kharid
crossing until Prince Ali is done, 5 gp per dye, 20 gp woad, 3 gp eye of newt. Quest coin
rewards cover this: Sheep Shearer 60, X Marks 200, Doric's 180, Prince Ali 700.

### What the route fetches and what the Quest Helper does (2026-12-21)

The Quest Helper runs every quest step itself (dialogue, Ned's wig, Aggie's skin paste, Demon
Slayer's palace bucket), but F2P Ascent sets its *obtain missing items* to NO, because that path
buys on the Grand Exchange. So the route fetches only items a quest lists as a requirement and
never gets in a step, on a trip that passes the source anyway:

| Route step | Where | For |
|---|---|---|
| `buy-beers` | Blue Moon Inn, after the treasure map | Prince Ali |
| `gather-buckets`, `fill-buckets` | Varrock Palace: bucket upstairs, kitchen sink | soft clay, Aggie's paste |
| `make-soft-clay` | after the clay, anywhere | Prince Ali key print |
| `make-yellow-dye`, `make-red-dye` | Aggie; ingredients from the Draynor bank | wig, orange dye |
| `buy-rope` | Ned's shop | Prince Ali |
| `gather-copper`, `gather-tin` | South-east Varrock mine, beside the redberries | bronze bar, Doric's |
| `gather-ashes` | trees by the Draynor bank: chop, light, take the ashes | Aggie's paste |
| `buy-hammer` | Lumbridge general store | Vampyre Slayer |
| `smelt-bronze-bar` | Al Kharid furnace, on the way to Hassan | Prince Ali |
| `train-cooking` | Lumbridge cows, castle kitchen range | Cooking 10 (Knight's Sword), 20 cooked meat (food), 1 burnt meat (Witch's Potion) |
| `train-mining`, `gather-iron` | South-east Varrock mine: tin to Mining 15 (dropped), then 2 iron | Doric's; Mining 10 for Knight's Sword |
| `buy-bronze-med-helm` | Peksa, Barbarian Village | Black Knights' Fortress disguise |
| `buy-woad` | Wyson, Falador Park (20 coins, 2 leaves) | blue dye |
| `buy-iron-chainbody` | Wayne's Chains, Falador | disguise |
| `gather-cabbage` | farm south of Falador (not Draynor Manor's) | Black Knights' Fortress |
| `wear-bkf-disguise` | anywhere | the disguise is worn |
| `make-blue-dye`, `make-orange-dye` | Aggie (2 woad, 5 coins); red + yellow mixed | Goblin Diplomacy (the Quest Helper loots and dyes the goblin mail) |
| (Demon Slayer's own executor) | Lumbridge chickens, between the drain key and Traiborn, in trips | Traiborn's 25 bones |
| `buy-eye-of-newt` | Betty, Port Sarim | Witch's Potion |
| `cook-food` | as `train-cooking` | 12 cooked meat for The Corsair Curse |
| `buy-beads`, `buy-knights-sword-items`, `buy-sandwich-items` | Grand Exchange, need the trade unlock | Imp Catcher; 2 iron bars and a redberry pie; bread and a knife |

`melee-20` and `melee-30` train on the Lumbridge chickens (in rounds of five levels, Strength first;
bones are buried). Mudfoot's Big Adventure has no Quest Helper, so it sits last before Dragon
Slayer I. Before a step acts, `KitFetcher` takes its kit (`Ledger.KITS`) out of the bank, because
the Quest Helper does not; before that `RoomMaker` makes inventory room. The two melee steps start
with their gear on and the rest of the inventory in the bank (`GearKeeper`, then `TrainingPacker`).

Food: `FoodEater` eats at half health, also while the Quest Helper fights, and only the route's own
food (cooked meat, keeping the last piece for the sandwich; cooked chicken). Quest food (cabbage,
bread, redberry pie) is never eaten. Fights get cooked meat in their kit: 6 for Count Draynor and
Delrith, 4 for The Ides of Milk, 10 for Ithoi, 4 for the Ancient Guardian.

Demon Slayer is one step: `DemonSlayerExecutor` runs the Quest Helper and, between the drain key
and Traiborn's, farms bones until 25 are carried or the inventory is full, lets the helper hand them
over, and repeats until the key comes (Traiborn takes bones in several trips; no game value counts
them). Quest rewards the route does not use (gold bar, gold ring, emerald, air talisman) are banked
for room like ledger items.

Since 2026-12-21 every step from Prince Ali Rescue to the Dragon Slayer I gate has an executor
(`StepExecutorsTest.everyStepAfterPrinceAliHasAnExecutor`), except Mudfoot's Big Adventure. None of
the steps after Prince Ali has run in the real client yet.

## 3. Inventory policy

Built (2026-12-21) for rules 2 and 3: `Ledger.CARRY` says per route step how many slots it fills
and which items it uses; before a step that needs more free slots than there are, `RoomMaker`
banks the carried ledger items that the step and the next six steps do not use. Quest items and
gear are outside the ledger and are never banked by it. Rules 4 and 5 are still design only.

Since 2026-12-22 (after a real run reached Pirate's Treasure and Rune Mysteries with 28 of 28
slots full), every quest step starts with at least 4 free slots (`RoomMaker.QUEST_ROOM`);
Pirate's Treasure reserves 2 and Misthalin Mystery 8 (`Ledger.MISTHALIN_ROOM`, the island has no
bank). Room for a quest step is settled once, when it comes up, so a quest is never walked away
from mid-way. With room enough the step goes on; otherwise, cheapest first and only until there
is room: drop `Ledger.JUNK` and `Ledger.DROP_AFTER` leftovers of finished quests (pirate message,
research notes, beginner clue); bank unused ledger items and `Ledger.REWARDS`; bank
`Ledger.BANK_AFTER` items of finished quests (ghostspeak amulet, Silverlight); bank tradeable,
unstackable items no step knows. Other untradeable items count as quest items and stay.

The rules:

Rules, evaluated before every trip and when the inventory is nearly full:

1. **Demand** for an item = the summed quantity that remaining tasks in the ledger consume.
2. **Carry** what the current trip and the next trip consume (look-ahead of one trip).
3. **Bank** items with future demand beyond that look-ahead, when a bank is on the way or
   within a small detour.
4. **Drop** an item with zero future demand and a low value (shears, spade, chronicle).
   Never drop: tools still used for skilling (axe, pickaxe, net, tinderbox, hammer, knife),
   coins, quest items the game marks untradeable, anything above a value threshold.
5. **Sell** (only after the trade unlock) surplus that is worth something.

The ledger is the single source of truth for demand: the planner, the gather tasks and the
inventory policy all read it, so an item is never fetched twice or dropped while a later quest
still needs it.

## 4. What this means for the plugin

- Planning unit: **trip** (area + tasks), not quest. Progress per task is derived from game
  state: quest state and quest-stage varbits, items owned (inventory + bank), skills.
- Executors per task: `GATHER` = own code (walk, pick up, buy, make); `QUEST` stages = the
  built-in Quest Helper's step data for that quest, run until the wanted quest stage, then
  stopped (to prove in a prototype); `FINISH` = same.
- The Quest Helper's per-quest `ItemRequirement` lists are a second source for the ledger;
  the prototype should compare them with this table.

## Sources

- https://oldschool.runescape.wiki/w/Optimal_quest_guide/Free-to-play/Ironman
- https://oldschool.runescape.wiki/w/Free-to-play_Ironman_guide (first part only)
- https://oldschool.runescape.wiki/w/Cook%27s_Assistant
- https://oldschool.runescape.wiki/w/Sheep_Shearer
- https://oldschool.runescape.wiki/w/X_Marks_the_Spot
- https://oldschool.runescape.wiki/w/Prince_Ali_Rescue
- https://oldschool.runescape.wiki/w/Doric%27s_Quest
- https://oldschool.runescape.wiki/w/Goblin_Diplomacy
- https://oldschool.runescape.wiki/w/The_Knight%27s_Sword
- https://oldschool.runescape.wiki/w/Witch%27s_Potion

Not yet read: the pages of Rune Mysteries, The Restless Ghost, Romeo & Juliet, Pirate's
Treasure, Misthalin Mystery, Imp Catcher, Ernest the Chicken, Vampyre Slayer, Black Knights'
Fortress, Demon Slayer and Below Ice Mountain. Their items above come from the optimal guide's
notes only.
