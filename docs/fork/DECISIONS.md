# Fork decision log

Reversible decisions made without asking, newest first. Date, choice, why.

- **2026-12-21: XP lamps are used between actions, never during a running Quest Helper.** The
  runner rubs a carried lamp only when the current executor is not `busy()` (a started Quest
  Helper is), no dialogue is open and the player is not animating, so it never interrupts a quest
  step; a quest's reward lamp is used as that step ends. The skill is a setting ("Use XP lamps on",
  Prayer by default, per the route's lamp policy). Three failed uses leave the lamps alone so a
  changed lamp window cannot stall the route.

## 2026-12-15

- **F2P Ascent splits reading from acting.** The reader (`F2pAscentScript`) stays outside
  `Script` and remains the one source of the plan. Acting lives in `F2pAscentRunner`, which
  does extend `Script`: it is a gameplay run, so `Script.run()`'s readiness checks and the
  `ScriptStarted` announcement are what it should get. "Only show the plan" keeps the runner
  off, so the plugin can still be used read-only; toggling it while enabled stops or starts
  the runner at once.
- **Step executors are a registry keyed by step id** (`StepExecutors.create()`), not a branch
  per step kind in the runner. A step without an entry is shown as "No executor yet", so the
  route can list steps before any code can perform them. `StepExecutors` is not named
  `Executors` because the reader already imports `java.util.concurrent.Executors`.
- **An executor reports its reason through `status()`** next to the WORKING/DONE/FAILED
  result, so the overlay can say why a step failed. After FAILED the runner stops acting until
  the plugin (or the runner, via the setting) is restarted; a restart gets fresh executors.
- **The route starts with `bank-snapshot`.** Item requirements count the bank, so the plan is
  only trustworthy once a bank snapshot exists. The executor counts a failed walk or a missing
  snapshot as a failed attempt; any attempt that works resets the count ("3 in a row").
- **F2P Ascent's script skips `super.run()` and `super.shutdown()`.** `Script.run()` toggles run,
  drinks stamina potions and executes queued blocking events; `Script.shutdown()` exits the
  shared walker and clears the global pause flag. A read-only status plugin must do none of
  that, so it checks `Microbot.isLoggedIn()` itself and cancels only its own loop.
- **Requirements return an `Outcome` (MET/MISSING/UNKNOWN plus progress text)** instead of a
  boolean and a separate `describe()`, so the text on the overlay ("Clay 2/6 (bank not loaded
  yet)") always matches the check that produced it.
- **The DS1 readiness gate also passes once Dragon Slayer I is done.** Otherwise an account that
  finished the quest below 40/40/40 would stay stuck on the gate.
- **The manual "Trading unlocked" tick lives in `AccountState`** (`tradeConfirmedManually`), so
  `TradeUnlock` and the `tradeUnlocked()` requirement read one value and cannot disagree.
- **Quest states come from the player state cache** (`Rs2Player.getQuestState`), filled at login,
  rather than running `Quest.getState` (a client script per quest) every second; a quest the
  cache has not loaded yet checks as UNKNOWN.
- **2026-12-21: F2P Ascent is `enabledByDefault`, no longer `alwaysOn`** (user's request: on at
  client start, but switchable). The plugin list shows a normal on/off switch and RuneLite keeps
  the choice: a fresh profile starts it, a profile where the user switched it off keeps it off
  until switched on again. The real-client harness relies on the stored value being on.
  `F2pAscentEnabledByDefaultTest` pins both halves.
- **Auto login is set up from F2P Ascent, not by editing AutoLogin** (upstream code). At start,
  with "Log in automatically on an F2P world" on (default), F2P Ascent writes only the AutoLogin
  settings that differ: `Members Only` false, `usePreferredWorld` false, `worldSelectionMode`
  RANDOM_WORLD. AutoLogin has no "free worlds only" option: `Members Only` false means "any world
  the account can enter", which `Rs2WorldUtil.isWorldAccessible` limits to free worlds for an
  account it does not see as a member. The preferred world (360 by default) would bypass the
  picker, so it is turned off. RANDOM_WORLD over BEST_POPULATION/BEST_PING: it is AutoLogin's
  default and spreads logins. A profile recorded as member is logged as
  `problem=profile-marked-member`, because it could then get a members world.
- **Turning "Log in automatically" off leaves AutoLogin as it is.** AutoLogin is a separate
  plugin the user may want on for other reasons; F2P Ascent only ever turns it on.
- **Auto login does not depend on "Only show the plan".** Logging in is not acting in game, and a
  read-only plan still needs a logged-in account to read.
- **Credentials are checked for presence only** (name plus password or Jagex session) and never
  written or logged. What the user must do is in `HUMAN_TODO.md`.
- **One `[F2PA] event=... key=value` line per event, only on change.** Runner lines log a change
  of state, not of detail; executor lines log a change of step, result or status text; the plan
  line logs a change of done count, prev, now or next. A 600 ms runner tick therefore logs
  nothing while nothing changes. Plan lines use step ids (no spaces) so they grep cleanly.
- **The plan carries `previous`**, the last done step before the current one in route order, so
  "Prev" never names a step done out of order further down the route.
- **Runner status is a state plus short detail** (no step title; the overlay shows the step on
  "Now"). A new WAITING state covers "plan" and "not ready", so a failed readiness check no
  longer leaves the previous status on screen.
- **The overlay content is `StatusLines`, a pure function** of snapshot, dry-run flag and runner
  status, drawn in the RuneScape small font at 190 px (was 260 px, regular font). Requirement
  reasons in brackets become " ?", values are cut at 28 characters, at most four needs and two
  next steps are shown. "Bank never opened in this client" became "Bank not opened".
- **The test harness runs `gradlew :client:run --no-daemon`.** With a daemon the client JVM is a
  child of the daemon, outside the harness's process tree, so `taskkill /T` would miss it.
- **The harness stops on** a runner FAILED event, an `[F2PA] event=error`, `OutOfMemoryError`,
  `Exception in thread "main"`, or F2P Ascent/AutoLogin failing to start; other plugins' WARN and
  ERROR lines only go to `events.log`, since the client logs many unrelated ones.
- **`verify-changed` runs the fork scripts' `node --test` files**, so the harness's parsing and
  refusal stay proven without anyone remembering to run them.

## 2026-12-14

- **Synced with upstream; kept only `wildyrunite` and `wineofzamorak`.** The user judged the other
  own plugins not worth porting. Both kept plugins use the removed `Rs2GameObject` API, so they
  live in `parked-plugins/` (outside the build) until ported.
- **Reverted the three small edits to upstream files** (`Microbot`, `ShortestPathPlugin`,
  `BankLocation`). Nothing kept used them, and every upstream edit is a future merge conflict.
- **Verification is change-scoped.** The full suite (~5000 tests, ~12 min, nearly all upstream
  code) runs once per upstream sync; each change runs only related tests plus the guardrails.
  Measured: incremental compile 1 s, guardrail tests 22 s, checkstyle 15 s.
- **Removal-API check scans source, not compiler warnings.** Incremental compiles do not repeat
  `[removal]` warnings for unchanged class files, so a warning-based check passed a file that
  imported `Rs2Npc`. The source scan caught it.
- **PMD is not part of verification.** `runelite-client/pmd-ruleset.xml` contains no rules.
- **Fork scripts are Node, not bash.** The Stop hook runs the verify command through `cmd.exe`,
  where `bash` may resolve to WSL instead of Git Bash.
- **Fork rules live in `.claude/rules/fork.md`, not `CLAUDE.md`.** Upstream tracks `CLAUDE.MD`
  (upper case; Windows hid the clash), so editing it would conflict on every sync. The drift
  check caught this on its first real run.
- **Guard hardened after an independent verifier FAIL.** Rules matched `git push` literally, so
  `git -C <dir> push upstream`, `git push origin +main` and chained `gh` commands got through.
  `check()` now strips git's global options and checks each part of a chain, raw and with
  quoted text removed. Force-push is inverted to an allowlist: only a named `claude/*` branch.
  Every bypass the verifier found is a test case (62 cases). A local `commit-msg` hook covers
  attribution written through `git commit -F`.
- **Removal-API scan matches the simple type name as a word**, falling back to the fully
  qualified name when a current type shares the name, so wildcard imports and same-package use
  are caught (the verifier showed `import ...npc.*` slipped through). Not yet proven with a
  probe run; the full-suite proof run of verify-full.mjs was also stopped at 2750/~5000 (green).
- **Guard profile for this repo** lives in `~/.claude/hooks/serti/profiles/`, outside the repo,
  so repository content cannot loosen its own guardrails.
- **2026-12-14: F2P route documented before any orchestrator code** (`docs/fork/f2p-route.md`).
  The route is theory from the OSRS Wiki; the plugin design waits until the open decisions in
  its section 8 are answered, so code follows an agreed route instead of shaping it.
- **2026-12-15: verify-changed reruns its unit tests and fails on zero passed.** An up-to-date
  `runUnitTests` task ran nothing and the script reported "0 passed" as green. `--rerun` makes
  every run prove the tests; zero passed is now a failure.
- **2026-12-15: F2P Ascent's reader does not extend `Script`.** Verifier FAIL: scheduling on a
  Script executor posts `ScriptStarted`, which lifts the auto-login suppression, so a read-only
  overlay could cause a login. The reader owns one daemon thread; `F2pAscentReadOnlyTest` keeps
  it outside `Script`. It no longer writes the global `Microbot.status`. The DS1 gate also
  checks Hitpoints 40 and an anti-dragon shield; weapon, armour and food stay manual for now.
- **2026-12-15: the runner calls `Script.run()` only when a step will really be executed.**
  Verifier FAIL: `super.run()` ran every tick before the FAILED and no-executor checks, so run
  toggling, stamina drinking and blocking events went on while the overlay said "failed" or
  "no executor yet". `act(snapshot, ready)` now resolves the executor first; tests count the
  readiness calls. A failed bank step also closes the bank.
- **2026-12-15: launch Jagex Account counts as login credentials.** The first real run warned
  `no-credentials` and then logged in anyway: LoginManager selects the Jagex Account character
  the client was started with when the profile has no password. `loginProblems` now takes that
  into account (`JagexCredentials.fromLaunch()`), so the warning means what it says.
- **2026-12-15: starter-kit step before Cook's Assistant (trip 1 of f2p-ascent-steps.md).**
  Wear the tutorial bronze sword and wooden shield, keep pot, bucket and coins (Cook's Assistant
  and the general store), bank the rest. **Nothing is dropped**: every other starter item is a
  tool (axe, pickaxe, net, tinderbox), food, runes or ammo that a later step uses, so for an
  ironman-like account none is "really unneeded". A filled slot is left alone, so a later
  upgrade still counts as worn. The step stays passed once Cook's Assistant is started, so later
  quest items in the inventory do not send the route back. One `Loadout` value feeds both the
  done check and the executor, so they cannot disagree on what "ready" means.
- **2026-12-15: quest block A runs as trips through the built-in Quest Helper, in parts.** The
  route lists "quest X until stage N" steps (`QUEST_PART`), with N the Quest Helper's own step
  key for the quest (read from its helper source, e.g. Rune Mysteries 1 = Duke Horacio talked to,
  3 = package from Sedridor). F2P Ascent selects the helper, lets it run, and deselects it once
  the stage is observed, so quests interleave by area (Lumbridge, swamp/Draynor, Wizards' Tower,
  Port Sarim/Karamja, Varrock, Falador) instead of one quest at a time. Gathering steps beyond
  what a helper does itself (extra flour, onions, garlic of the item ledger) are not coded yet.
- **2026-12-15: Quest Helper "Obtain Missing Items" = No, "Enable QuestHelper" = on.** Ironman-like:
  the helpers' own steps gather quest items (Cook's Assistant picks the egg, milks the cow, mills
  the flour); "Yes" would withdraw or buy them on the GE, "Ask" would block an unattended run with
  a dialog. Both are written with `setConfiguration`, because the helper's config proxy reads the
  plain value (the agent-server handler writes the RS-profile value, which that proxy ignores).
  They stay set after F2P Ascent stops.
- **2026-12-15: a Quest Helper pause longer than 2 minutes fails the step.** QuestScript pauses on
  manual steps, unknown dialogue options, missing NPCs and unreachable targets; F2P Ascent then
  stops with the helper's own reason instead of standing still. A test pins the pause prefixes to
  QuestScript's constants.
- **2026-12-15: the spade is bought at the Lumbridge General Store** before the X Marks digs
  (the X Marks helper names that store and does not buy it itself); Pirate's Treasure reuses it.
- **2026-12-15: trip 1 gathers everything north of Lumbridge in one go.** The first client run
  walked north twice (Cook's items, back to the kitchen, then north again for wool). Cook's
  Assistant and Sheep Shearer now each start with an item part ("done when the quest items are
  carried or the quest is finished"), so the helpers gather egg, milk, flour and 20 wool before
  either hand-in, and the ledger wool and onions for Prince Ali follow in the same area.
- **2026-12-15: item-ledger steps are done when the items are owned or the quest using them has
  started.** `GATHER` steps (3 wool, 5 onions, garlic, 5 redberries, pink skirt) gather with the
  coded `GatherExecutor`, not a Quest Helper. Once the consuming quest starts the items may be
  used up, so "started" keeps the step passed and the route never goes back for them.
- **2026-12-15: only the shears are dropped** after Sheep Shearer (no later F2P use); everything
  else stays banked or carried, as in the starter kit.
- **2026-12-15: onion field (3189,3266) and Varrock redberry bushes (3274,3372) are unverified
  coordinates.** A wrong spot fails the gather step after 5 tries with "No Onion to use near the
  spot", which the next client run will show. Spinning the 3 extra wool, extra flour/pots, pie
  dish, clay, beers and beads are not coded yet.
- **2026-12-15: item parts stay done once their hand-in began.** The verifier found that Cook's
  and Sheep Shearer item parts fell back to "not done" while the hand-in or the spinning used
  the items up, which made the runner restart the Quest Helper mid-dialogue. Wool now counts
  wool and balls together, and a part also passes at its hand-in state: Cook's Assistant started
  (it starts at the hand-in) and Sheep Shearer stage 2 (Fred took a ball). The reader now also
  reads quest stages nested inside anyOf/allOf.
- **2026-12-15: the rest of block A's ledger in Lumbridge and Varrock.** 3 extra pots bought
  before the trip north, 3 extra flour milled right after Cook's own (bin count from varbit
  `MILL_FLOUR`), 3 wool spun at the castle wheel on the way to the swamp, and in Varrock: bank
  flour, balls, onions and garlic (quest items stay carried), take the tutorial pickaxe, mine
  7 clay at the south-west mine. Inventory at the sheep is exactly 28; if that ever overflows,
  the shearing step shows it. Ledger cutoffs are "Prince Ali started" (and Doric's for clay).
- **2026-12-15: gather steps wait up to 90 s for a picked-clean spot to grow back** before
  failing, instead of counting each empty tick as a failed try.
- **2026-12-15: not coded yet:** beers (bought through bar dialogue, Port Sarim/Blue Moon),
  beads (imp kills), pie dish (source unconfirmed), cooked meat, bucket of water. They belong to
  block B quests and come with those.
- **2026-12-15: pots bought after Cook's hand-in, flour milled on the second visit to Fred.**
  The verifier counted 29 items at the sheep (the air talisman from Rune Mysteries rides along),
  which would force an extra Fred-castle round trip. Buying the pots beside the castle after
  Cook's and milling next to Fred's farm keeps the first trip north at 26 items, and buying no
  longer depends on whether Cook's was started earlier by hand. Known gap: grain left in the
  hopper from an earlier session makes the mill step fail after 5 tries.
- **2026-12-15: a picked-clean gather spot is left by hopping world (user's suggestion).** After
  10 s without a source (onions, redberries, sheep, clay) the gather step hops to a random F2P
  world from `LoginManager.getRandomWorld(false)` (no PvP, high-risk, skill-total, members or
  other special worlds) through `Microbot.hopToWorld`, at most 3 times per step; after that it
  waits out the 90 s respawn patience and fails with the reason.

## 2026-12-15: a shop executor closes a shop that does not sell its item

Client run 4 failed at `buy-pots` in seconds: Wydin's food store was open (the player had logged
in stuck in Wydin's back room, and the walk was stopped by hand), and `ShopBuyExecutor` took any
open shop as its own, so `Rs2Shop.buyItem(pot)` failed three times. Now an open shop that does not
list the item is closed and the walk goes on; a listed item with stock 0 fails with "out of".
The wrong-shop count is kept apart from the other failures, because the walk and open ticks reset
those, so a shop that never lists the item still ends the step after three closes.

## 2026-12-21: quest items the Quest Helper does not fetch are route steps; beads come from the GE

Choice: the route gets gather steps for the items a quest only lists as requirements (beers,
two buckets of water, pie dish, soft clay, yellow and red dye, rope), placed on the Varrock and
Draynor trips that pass their source. Imp Catcher moves to the end of block B behind a Grand
Exchange purchase of the four beads (offer ceiling 1000 gp each, the exchange charges the lower
ask). Dye steps take their onions and redberries out of the bank themselves, so no bank step
needs a done-check that undoes itself as the ingredients are used.
Why: the user asked for the guide's items to be picked up during the trips, and for beads to be
bought: the bead drop rate is low and the account does little damage. The Quest Helper's own
fetching is off because it buys on the GE, which is locked early and not what the route wants.

## 2026-12-21: make inventory room by banking ledger items the next steps do not use

Choice: each route step that fills the inventory says how many slots (`Ledger.CARRY`). Before it
runs, the runner banks carried ledger items that this step and the next 6 steps do not use, until
the step has room; quest items and gear are never banked this way, coins neither. An unreachable
bank is tried 3 times, then the step runs and reports the full inventory itself.
Why: the user asked that the route never pick everything up and then lack room for a quest; the
ironman guides carry what the current trip uses and bank the rest. A look-ahead of steps stands in
for "this trip", because the route has no trip boundaries as data.

## 2026-12-21: train melee on cows, fetch quest kits from the bank, Mudfoot last

Choice: the melee gates run on a cow trainer (Lumbridge pen; lowest of Attack/Strength/Defence;
bones buried for Prayer, the lamp skill). Every quest with banked items gets a kit taken out of the
bank before it starts. Copper and tin are mined at the south-east Varrock mine beside the
redberries; the bronze bar is smelted at Al Kharid on the way to Hassan; ashes come from a fire by
the Draynor bank on the dye trip. Mudfoot's Big Adventure moves to the end: no Quest Helper exists
for it, so in its old place it stopped the route. Beers go to 4 (Vampyre Slayer needs one).
Why: the user wants a long unattended run; these were the stops between Romeo & Juliet and Prince
Ali Rescue. Spots come from the wiki's raw map and spawn templates.

## 2026-12-21: melee in rounds of five, Strength first, chickens below 10, Attack 15 before Vampyre Slayer

Choice: the trainer raises Strength, then Attack, then Defence by rounds of five levels; a skill
fights the chickens by the mill (3177,3296, the Quest Helper's egg spot) below level 10 and the
Lumbridge cows from 10. The gate before Vampyre Slayer is Strength 20, Attack 15, Defence 20,
because the quest gives 4,825 Attack experience (wiki). Count Draynor is fought in melee, not from
a safespot: melee is needed later anyway and his fast healing outpaces low ranged or magic damage.
Why: the user asked for Strength first (higher max hit), chickens early, and Attack 15 here. The
AIO Fighter plugin was not used: it is an external plugin-hub jar, so driving it would tie the
route to its config keys.

## 2026-12-21: quest block B written out after Prince Ali; iron bars, pie, bread and knife from the Grand Exchange

Choice: after Prince Ali the route trains Cooking 10 on the Lumbridge cows' beef (the cooked meat
is the food, one burnt piece is Witch's Potion's) and Mining 15 on tin, then walks Draynor Manor,
south-east Varrock, Barbarian Village, Falador and Draynor again for Ernest, Vampyre, Doric's,
Black Knights' Fortress and Goblin Diplomacy, with each requirement-only item bought or gathered
on that trip. Demon Slayer runs in three parts around the 25 bones. A food eater acts at half
health even while the Quest Helper fights, and eats only the route's own food. The Knight's
Sword's 2 iron bars and redberry pie and Below Ice Mountain's bread and knife are bought on the
Grand Exchange, each quest's items as a step of its own; both quests move after the exchange. So
the pie dish step goes, and the ledger keeps 1 pot of flour and 4 redberries instead of 3 and 5.
Why: the user asked for the route past Prince Ali. Smelting iron needs Smithing 15 (hundreds of
bronze bars), and the pie and bread need water, dough choices and a range chain that is four
untested executors; the user already accepted the exchange for the beads. Reversible: the ledger
counts and the buy steps are data.

## 2026-12-21: Demon Slayer as one step with its own bone runs

Choice: Demon Slayer is no longer split into parts with a bones step between them. Its executor
wraps the Quest Helper and farms bones in inventory-sized trips once the first two keys are
carried, handing each load to Traiborn until his key comes; a dialogue, and a short grace after a
handover, keep the helper in charge. Unused quest rewards may be banked for room.
Why: the verifier found that the bones step needed 25 free slots next to keys and a gold bar that
are never banked, and that its done check fell back while Traiborn held the bones but had not yet
given the key (no varbit counts his bones). One step has no earlier step to fall back to.


## 2026-12-22: walks keep away from the dark wizards south of Varrock

Choice: the route's own walks (`Approach`) treat the dark wizards' circle at (3227,3370) as a
danger zone. A walk between two spots south of Varrock that would pass it (the clay mine to the
redberries and the south-east mine) first goes to (3227,3343), well south of it. Any other walk
past it (through Varrock's south gate) waits out of reach (18 tiles) until run energy is 50%, then
turns run on and goes through.
Why: the user saw the run of 2026-12-22 walk from the clay straight through the wizards, who
attack low levels, and asked for exactly these two remedies. The walker's own avoidance list
(`dangerous_tiles.tsv`) is an upstream file and its restricted-tiles call is marked forRemoval, so
the detour lives in fork code. Walks the Quest Helper makes itself are not covered.

## 2026-12-22: F2P Ascent makes inventory room by dropping junk and banking unknown tradeables

A real run reached Pirate's Treasure and Rune Mysteries with 28 of 28 slots full: quest steps
without a ledger entry never asked RoomMaker for room. Now every quest step starts with at least
4 free slots (`RoomMaker.QUEST_ROOM`), and Pirate's Treasure reserves 2 for its casket and reward.
RoomMaker makes room cheapest first: drop `Ledger.JUNK` (burnt chicken/fish, empty jug/vial; a
test keeps it disjoint from every item the route uses), then bank ledger items the next steps do
not use, then bank tradeable, unstackable items no step knows. Untradeable items are treated as
quest items (research notes, pirate message, skull, keys) and are never dropped, banked or
destroyed; stackables such as coins stay as well. Risk: a tradeable quest item the ledger does not
list could be banked; it is banked only as a last resort, after ledger items.

## 2026-12-22: quest room is settled once per quest step; quest leftovers by quest state

Misthalin Mystery reserves 8 slots: its island hands out up to about ten items and has no bank.
Room for a quest step is decided once when the step comes up, so RoomMaker never walks a
half-done quest to a bank. Quest rewards are sorted from the Quest Helper's item rewards: unused
valuables are banked (`Ledger.REWARDS`), the ghostspeak amulet and Silverlight are banked once
their quest is done (`BANK_AFTER`), and the pirate message, research notes and beginner clue are
dropped once their quest is done (`DROP_AFTER`). `Prep` now receives the `AccountState` so it can
see quest states.

## 2026-12-22: F2P Ascent acts faster; requirements hold a step back

The user wants every action done quickly. Choices, all in fork code:

- The runner ticks every 150 ms instead of 600. Limits that count ticks are written as a duration
  (`Ticks.in`), so they still last as long as before. An action that did not land is followed by a
  600 ms pause (`missed()`): without it, a few quick misses would fail a step within a second.
- A step reporting DONE has the account read at once instead of at the reader's next second.
- A fight is over when the player no longer faces the animal. `Rs2Player.isInCombat()` stays true
  for ten seconds after the last hit. An animal dying beside the player is waited for, because its
  drop appears only once it is gone.
- A rock or bush that is used up while the player waits on it is left for the next one, and is not
  a failed attempt; 20 in a row without an item still count as failures.
- Objects are clicked from up to 10 tiles away and shopkeepers from up to 7, once reachable (object)
  or in sight (shopkeeper). A shop that did not open that way is walked up to on the next try.
- When the Quest Helper is walking to the NPC its step talks to, F2P Ascent ends that walk and
  clicks "Talk-to" once the NPC is within 10 tiles, reachable and in sight. The Quest Helper's own
  waits (`QuestScript`) are upstream code and stay as they are.
- A step does not start while one of its `requires` is missing or unknown; it waits and says which.
  A started step is not stopped by this, as it may use its required items up.
- A quest's kit is settled once per quest step, like its room, so a used-up item never sends a
  half-done quest to the bank.
- The executors share `AttemptExecutor` (status, failure count, walk) and the two that kill animals
  share `PenExecutor`, instead of each having its own copy.

## 2026-12-22: gear goes back on, melee has room for loot (30-minute real run)

The run trained melee on 115 chickens with bare hands: Misthalin Mystery had swapped the sword for
its knife. The inventory was full, so no bone was buried. `GearKeeper` now runs before a step's own
actions and puts carried starter gear into an empty slot; a filled slot is left alone. Both melee
steps reserve two slots, for bones and feathers. A tick was measured at about 280 ms (150 ms pause
plus the checks around it), so `Ticks.in` counts with that. A walk from another map (an island, a
cave) goes to the full walker at once. Executor log lines carry `tookMs`, to see where time goes.

## 2026-12-22: melee training starts packed (asked by the user)

Before the first fight of `melee-20` and `melee-30`: wear the gear, bank everything else, then
train. `GearKeeper` wears what is carried; `TrainingPacker` banks the rest in one visit and takes
gear for an empty slot out of the bank (`RoomMaker` may have put it there). Coins (later shops),
bones and feathers stay carried, and untradeable items too while a quest is in progress, because the
Quest Helper does not take them out again. Settled once per step, so loot never causes a bank trip.

The next animal is picked in one client-thread visit. Off that thread, the name of every NPC around
and the place of every animal were separate visits, each waiting for a frame.

## 2026-12-22: melee loots in short rounds (agreed with the user)

Drops other players leave made the trainer pick up item after item (34 s between two attacks in the
real run). Now it kills 3 animals in a row, then has one loot round: bones and feathers within 5
tiles, anyone's, at most 6 picks or 10 seconds. After it the bones are buried and it fights again,
whatever still lies there. Only the last kill of a round is waited for. A pick is checked by the
item's quantity: feathers stay one slot, so the slot count called every later pick a failure and cost
3 seconds each time. Farming a drop (`FarmDropExecutor`) still loots after every kill.

## 2026-12-22: after a death the grave comes first (asked by the user)

`GraveCollector` empties the grave with `Rs2Death` before the route goes on, also in the middle of a
quest: the Quest Helper is stopped for it and started again after. It takes only what is free (every
item under 100,000 coins each) and never goes to Death's Office. The grave is left after 3 failed
tries, in the Wilderness, or when the player dies again on the way, so it cannot loop. The death spot
is known only while the client runs: after a restart the grave is not looked for.

A new fight starts from 6 hitpoints instead of 4, since a fight once begun is not broken off. The
"Attacking" log line says how many hitpoints the player has, so a run shows what cows cost.

## 2026-12-22: melee trains on chickens only (decided by the user)

On cows the player rested for 23% of a 30-minute run and the rest of it stayed at 6 to 7 hitpoints.
Both melee steps now stay at the chickens at every level. Cows are killed only for what a step
needs: raw beef in `train-cooking` and `cook-food`, after the training. No route step needs cowhide.

## 2026-12-22: melee training watches its actions instead of waiting them out (asked by the user)

An attack, pick-up or burial is clicked and then watched as a `PendingAction`: busy, landed, gone
(someone else was first) or timed out. The call that sees one land does the next at once. The time
limit is only the safety net. "Gone" is no failure and has to hold for 150 ms, because an item may
leave the ground just before it shows in the inventory. `PenSight` reads all a tick needs in one visit
to the client thread, where each separate visit costs a frame.

The runner calls an executor that is `quick()` every 50 ms; every other one, and every prep, walk, rest
and pause after a miss, keeps the 150 ms pause, since their limits count ticks of that length. First
only for the chickens: measure it in game, then convert the other steps. The natural mouse movement
stays as it is.

The loot round begins the moment the third animal dies: the earlier drops are taken and bones buried
while it falls, and its 10 seconds count from when it is gone. Each action logs
`event=action what=... result=... clickMs=... tookMs=...`.

## 2026-12-22: the hours played are read once per login and counted on (asked by the user)

The game shows the time played only in the Character Summary, behind "Click to reveal". After a login
`PlaytimeReader` opens it once and reads the text itself ("5 hours, 0 minutes"), which leaves no doubt
about the unit. If the game asks first, the plain "Yes" is chosen, so no account setting changes.
`Playtime` counts on from there. Every login reads again, because the account may have been played on
another device; a world hop (under 30 seconds offline) does not. The last reading is kept per account
as a lower bound. From 20 hours on nothing is read any more, and once all three trade rules were met
that is saved per account and never checked again. This prep also runs while a step still waits for its
requirements, since the Grand Exchange steps wait for exactly these hours.

## 2026-12-22: a bone counts as buried once the Prayer experience rises (decided by the user)

In a 30-minute run 65 of 238 burials timed out after 3 seconds, every one right after another bone: the
trainer clicked the next one as soon as the last left the inventory, which was too soon for the game. Now
the next bone, or any next action, follows as soon as the experience rises. No fixed wait was added: the
user wants actions driven by status, not by time.

Loot behind the chatbox or a side panel is tried once per round and does not count as a failure: five such
clicks in a row happened, and eight would have ended the step.

## 2026-12-22: no looting or burying at the chickens from Prayer 20 on (decided by the user)

The melee training picks up bones and feathers and buries the bones only until Prayer is 20. After that it
only fights, until the melee levels of the step are reached. No route step uses the feathers, and Demon
Slayer farms its own bones. The world stays a random one: the user does not want it chosen by ping.

## 2026-12-22: Aggie's dialogue is matched on its fixed words

The route stopped at `make-yellow-dye`: none of the wanted options matched Aggie's first menu. The wiki and
the Quest Helper write that option differently (with and without a comma), so the dye steps now match only the
words both share, and accept her other opening too. Since March 2025 the game also has a make interface for
these dyes; it is answered when it opens. A menu without a wanted option now logs what it did show
(`event=dialogue npc=... wanted=... shown=...`).

## 2026-12-22: bones still carried after the melee training are buried (asked by the user)

When the route leaves the training, `BoneBurier` buries what is left in the inventory.
It runs before the next step instead of at the end of the training, because the plan moves on the moment the
levels are reached and would cut the burying short.

From Prayer 20 on, until Demon Slayer is done, bones are kept instead: the first training loots them (no
feathers) until 25 are carried and banked together. `RoomMaker` banks them when a quest needs the room, and
`DemonSlayerExecutor` takes them out once two of the three keys are held, then farms only what is short.

## 2026-12-24: Draynor Manor's front doors are taught to the walker as one-way

They never open from the inside; the exit is the back door in the east room. `OneWayDoors` learns the two
outward edges at every start through the walker's own session store, so no upstream file is patched. Left as
is: in Ernest's lever basement the walker clicks the second shut door from behind the first, which cost about
90 seconds there. The quest still completes, and it is done on this account, so a fix could not be verified.

## 2026-12-24: reworded quest dialogues are answered by F2P Ascent

The game reworded Dr. Harlow's options, and the built-in Quest Helper only knows the old ones: it paused and
the run ended. `QuestAnswers` holds the options it misses, taken from the wiki transcripts of every quest still
ahead, and `QuestHelperExecutor` picks them. A menu neither side knows is logged with its options
(`event=dialogue quest=... shown=...`) before the step fails, so the next gap can be filled from the log.

## 2026-12-24: every walk spot is a tile one can stand on, checked against the map

The mining training stood still at the Draynor bank: its spot was a rock's own tile, and the walker searches
for a blocked tile with a small budget that does not reach it from far away. Eight spots had this (also Peksa,
the Al Kharid furnace, the spinning wheel, the mill, the range and the sink) and moved one tile. `RouteSpotsTest`
now checks that each spot is standable and that a route from the Draynor bank reaches it. A walk that is
refused every other tick now ends the step: only a step made resets the failure count.

## 2026-12-24: the client closes only after a death's items are picked up (asked by the user)

`DeathLog` keeps the last death per account in the settings, so `GraveCollector` also finds the grave after a
client restart (this replaces the limit noted on 2026-12-22). It now also works after a failed step and while a
step waits for its requirements. The test harness holds its stop from `event=death` until the grave is
`emptied`, `left` or `none`, at most 10 minutes; a fatal error does not wait. Picked up counts as safe: the
items are not banked first. A grave in the Wilderness, or one the player died on again, is still left.

## 2026-12-24: a source the player is still working on is not clicked again

At Mining 3 a tin rock often takes longer than the 6 second wait. Each new click started the swing over and
counted as a failed attempt, so the training failed after five. `GatherExecutor` now waits on while the
player animates and the source is still there, at most 90 seconds per source.

## 2026-12-24: "Start the ... quest?" is answered for every quest

Doric's helper does not know the game's own yes/no question, so it paused there and the run ended.
`QuestAnswers.accept` answers it for every quest. Microbot's own `acceptQuestStartDialogue()` did not recognise
Doric's question in run 8 (the listed "Yes." did), so its test is wider here. Every menu is now logged with its question, and a walk logs its position and run energy every 20 seconds.

## 2026-12-24: what a grave lost is fetched from Death, and nothing else happens in Death's Domain

The player died in the Black Knights' Fortress (run 8), behind secret doors the walker does not know. Such a
grave is left at once; when it has run out, `GraveCollector` fetches the items from Death's Office between two
steps. That is free per item under 100,000 coins, like the grave; the route carries nothing above that. The
death stays in the settings until the items are back, so a later run still fetches them.

In Death's Domain the gear prep put a shield on, which most likely broke off the talk with Death; Microbot's
`DeathEvent` does not start it again and blocked every script. The runner now only leaves the domain there, and
`LiveDomainExit` restarts the talk. The cause of the death: the Quest Helper counts as arrived within 3 tiles
of an object, walls or not, and stood still for a minute among the knights without food. The wall rescue now
looks 4 tiles far, and the quest's kit has cooked meat.

## 2026-12-24: keep away from the tree south-east of Draynor Manor, and fetch from Death before the next step

In run 9 the player stood still beside the tile (3138,3352) for 45 seconds and died. The walker's restrictions
call it "Tree near Draynor Manor"; its list of undead trees does not have it. That the tree did it is an
inference: the log names no attacker. `NoGoZones` keeps walks more than 2 tiles away, through the walker's own
session store. The coins lay in the first grave, so the helmet could not be bought: items that Death keeps are
now fetched before the next step. A second death counts as "died again on the way" only when the player had
set out for the grave.

## 2026-12-24: to Death through Lumbridge only

`Rs2Death.enterDeathsOffice()` looks for one object id, the grave at Lumbridge. In run 10 it walked to Edgeville
and found no entrance (other entrances have their own ids). `GraveCollector` now always uses Lumbridge, a few minutes'
walk but verified. An empty office settles the matter. In the same run the game said a grave stood, yet none was
at the last death: most likely the one in the fortress, as a death that drops nothing leaves it. When
it runs out, Death is visited (again).

Run 11 found the entrance at Lumbridge, but its action is "Enter", not Microbot's "Enter Death's Domain".
`GraveCollector` clicks it itself. `Rs2Death` is upstream's and stays as it is.

Run 11 also showed 0 coins carried and 25 in the bank. `KitFetcher` now takes all banked coins along before a step
that pays (`Ledger.PURCHASES`).

## 2026-12-24: a door that asks something is left to the Quest Helper

In run 12 the meeting room in the Black Knights' Fortress asked "I don't care. I'm going in anyway." The helper
knows that answer, but the wall rescue broke the talk off every two seconds. It no longer runs during a dialogue,
and its three tries count per step of the helper. Inside the fortress the quest goes before what Death still keeps.
Death's "take all" left 7 items with 18 slots free (cause unknown): it is repeated for as long as it takes some,
and what stays is logged by name.

## 2026-12-24: the cabbage is needed until it is in the hole

The step "pick a cabbage" counted as done once Black Knights' Fortress had started. The cabbage went with a death,
so in run 13 the player stood at the hole without one (seen by the user). The step now ends at quest stage 3, the
stage at which the Quest Helper sends the player back to Sir Amik. `FortressExit` leaves the storage room, whose
secret wall and ladder the walker does not know, for any step but the quest itself.

Run 14: the way out worked, but the player left at a third of full health, ate for 20 seconds among the knights and
then died while the walker stood still in the meeting room. `FortressExit` now eats in the storage room and before
the fortress, walks to the meeting room's door itself, and also leads out once the cabbage is used. The quest takes
12 cooked meat instead of 6.

While a grave that was left still stands, `GraveCollector` trains melee towards 30, which the route needs anyway:
the steps that come up miss the very items in it, and its timer stops while the player idles. Death opened no
window on three visits in run 14, probably because he had nothing left; what he says is now logged.

Run 15 logged Death's menu while a grave stands: "Can I collect the items from that gravestone now?". The OSRS Wiki
says he then collects them at once, free below 100,000 coins an item. A grave that was left is therefore asked for
right away; training until it runs out is what remains if that fails. The plugin says no "yes" to a price.

## 2026-12-24: nothing but clicking on during a cutscene

In run 16 the cabbage went into the hole, but the quest moves on only after a cutscene. In between the route saw no
cabbage, went to pick one and turned the Quest Helper off, so nobody clicked the cutscene on. `CutsceneWatcher`
comes before every step's own work.

## 2026-12-24: lamps that ask for the skill in the chat

The lamp from Black Knights' Fortress opens a chat menu of skills instead of the skill window. `LampUser` turns its
pages to the chosen skill; a lamp that does not offer that skill is kept, since a use cannot be undone. The XP
follows only after one more page to click on (run 18). `TalkBuyExecutor` took that menu for Aggie's in run 17: a menu
that is open far from the NPC is no longer his.

Run 18 also stopped for want of woad: two leaves in one stack counted as one. `TalkBuyExecutor` counts quantities.

## 2026-12-24: answers given only at a pause

Demon Slayer's helper knows "Climb up" on the middle floor of the castle tower but not "Climb down". `QuestAnswers`
answers that menu only after the helper paused at it, so it never competes with the helper on the way up.

## 2026-12-24: F2P Ascent fetches a quest step's ground item itself

In runs 20 and 21 the Quest Helper stood for minutes near the bucket it needed: a shut door was in between (seen by
the user), and the helper keeps clicking an item it can see. `walledOffEntry` now covers item steps, so the full walker
goes through the door first; within reach, F2P Ascent takes the item with "Take", as the route's own steps do. The
upstream file stays as it is.

## 2026-12-24: the walk ends where a fight's own area begins

In run 23 the player went in and out of Delrith's stone circle for minutes. The OSRS Wiki says that running to the
edge leaves the fight, and the log shows the helper's walk clicking on after every entry. `fightInInstance` ends that
walk once the player is in an instance on a "Kill ..." step, and attacks.

## 2026-12-24: Brutus, the bull of The Ides of Milk

Run 25 died to him: two attacks of 15 to 19 damage against 20 hitpoints, with eight pieces of meat eaten.
- `BrutusDodger` steps two tiles aside at "*growls*" and "*snorts*", as the OSRS Wiki advises, on its own thread.
- A new step, `cook-brutus-food`, comes before the quest. The food counts as made while the player is in an instance,
  so eating in the fight does not send the route back to the range; after a lost fight it is cooked again.
- `melee-30` stays after the quest: it takes hours at the chickens, and a lost fight costs nothing since Death returns
  everything. If dodging proves not to be enough, it goes first.
- After a death in an instance the last spot outside it is recorded, since the grave stands near the entrance. When
  only the spot in the fight is known, the collector goes straight to Death. He empties the grave at once for "Bring my items here now; I'll pay your fee.", picked only after he said it is free.
- Run 26 forgot the grave: the settings are written every five minutes and run 25 was killed before that. A death is
  now written to disk at once, and a grave that stands with no death on record is fetched through Death.

## 2026-12-24: Death first, then the grave

The user's choice, after run 27 got everything back from Death for free: he is asked first, for every grave. When he
names a price, or three visits fail, the player walks to the grave, whose items under 100,000 coins are free too. A
standing grave goes before everything else, also in the middle of a quest. Whether Death handed the items over is
read from the inventory; his window goes on listing them. The game's own death coordinate (varp 3916) is used when
no death was recorded; what it holds has not been seen on the real client yet.

## 2026-12-24: mithril gear from the Grand Exchange as soon as it can be paid

The user's idea, and their timing: from Attack and Defence 20 on, the moment the coins suffice. The OSRS Wiki lists the new-account limit as a block on selling certain items, not on buying, so
`buy-gear` does not wait for the trade unlock. Scimitar, amulet of power and kiteshield cost about 3,650 of the
4,328 coins and are exactly the three items a death never takes. Training also banks the coins now, so dying there
costs nothing. The later purchases keep their trade gate until this step has bought something on the real client.

Run 28 beat Brutus with 12 pieces of meat and every special attack dodged. Outside his pen the route then went for
more food; `cook-brutus-food` now counts as done from the quest's stage after the fight.

Run 29 placed the first offer, so buying does work on a restricted account, and then left: the coins were in the offer
and the step counted as not affordable. An open buy offer now keeps the step going. All offers are placed at once, 5%
above the live price and never above the ceiling, then collected (the user's wishes), and the replaced starter gear is
dropped.

## 2026-12-25: no trade gate for buying, and coins for the beads

Run 30 bought all three pieces on the restricted account within seconds, so no purchase waits for the trade unlock any
more. The gear left about 700 coins and the four beads cost about 4,300. The user's plan pays for them: 25 big bones
from the giant frogs of Lumbridge Swamp (about 270 coins each), sold on the exchange. The training packs first, so a
death there costs nothing. Below Ice Mountain and The Knight's Sword follow later for a few hundred coins.
Silverlight is worn between Demon Slayer and the scimitar (the user's observation); it is banked, never dropped.
`melee-30` trains at the giant frogs too, and buries what is not needed for sale, up to Prayer 31 for Dragon Slayer I.

Later that day the user made it two full inventories (56 bones, about 15,000 coins): the first goes to the bank, both are
sold together 5% below the live price. What is left after the quest items is saved: at Attack 20 the mithril scimitar
is the best there is and a frog hits 2 at most, so body armour gains next to nothing. The plan is an adamant scimitar
at Attack 30 and a rune scimitar at 40.

Run 31 took about 35 seconds and 3 to 4 hitpoints per frog. The user decided against food and rests there: he fights
until he dies, gets everything back from Death (free for goods worth this little), puts the gear on and goes on. Every
other place still rests below 6 hitpoints. Two frogs are killed before both drops are picked up (the user's wish).

Run 33 filled the first inventory in about eight minutes, also with bones other players left lying. While farming, all
bones within 12 tiles now go before the next fight (the user's wish); the training keeps its rounds of two kills.

Run 34 sold the 56 bones for 16,072 coins within half a minute and bought the four beads. The later quests' items are
bought in that same visit from now on (the user's wish): bread, knife, iron bars, pie, 20 cooked meat instead of cooking
it, and Dragon Slayer I's bowl, mind bomb, lobster pot, silk, planks and nails. What hardly trades (meat, bowl, mind
bomb, lobster pot) is bid for at its ceiling at once. The quest's own kit, and the training its gate asks for, are still to be built.

## 2026-12-25: gear for Elvarg, paid with the training's bones

The user's plan. The training saves its first 140 big bones (five inventories, about 40,000 coins), sells them as one
offer of notes and buys everything up to Elvarg in that one visit: adamant scimitar, helm, platebody and platelegs, a rune
shortsword (Elvarg defends worst against stabs, and it costs less than the scimitar), 20 lobsters and a strength potion.
What the levels do not allow yet waits in the bank; the training fetches it at Attack 30, Defence 30 and Attack 40 and
banks the old piece. Bones after the first 140 are buried up to Prayer 31. The fight itself, Smithing 34 and Crafting 8
are still to be built.

## 2026-12-26: Dragon Slayer I no longer waits for Mudfoot or the shield

The run ended at Mudfoot's Big Adventure (no Quest Helper), with a gate behind it that could never be met. The user:
always fix such blockers. Mudfoot is now the very last step. The readiness gate no longer asks for the anti-dragon
shield: Duke Horacio gives it only during the quest, and the Quest Helper fetches and wears it before Elvarg. Smithing
34 and Crafting 8 only serve to make the steel nails and the unfired bowl; owning those (they were bought) is enough.
Hitpoints was 39 after Melee 40/40/40, so `hitpoints-40` trains on at the giant frogs.
Once the quest has begun, neither the gate nor `buy-fight-gear` opens again: eating one lobster in Melzar's Maze would
have sent the player to the Grand Exchange.

## 2026-12-26: a way out of Thalzar's chest room

With Thalzar's map piece in hand the player stood still: the walker does not know the magic door and kept planning to
the nearest corner. `ThalzarExit` opens the door and steps out, as `FortressExit` does for the Black Knights' Fortress;
the walker's data belongs to upstream and stays untouched. The chest took about seven tries (2.5 minutes),
because it often shut again before the quest helper searched it; fixed later, see "open map chests are searched".

## 2026-12-26: the helper pays Wormbrain instead of attacking him

The quest helper's script attacks at any step whose text has the word "kill". Wormbrain's says "pay him ... or kill him
with ranged/mage", so it clicked Attack through the bars of his cell for two minutes. F2P Ascent now takes that
half of the sentence out of the step's text at run time (`QuestAnswers.MISLEADING`), next to the reworded dialogue
options, so the upstream helper stays untouched.

## 2026-12-26: the zombie rat's key

The quest helper only picks up drops a step asks for, and "Kill the marked zombie rat for a key" does not ask for the
key (the maze's other kill steps do). The bot killed rat after rat with keys on the floor. F2P Ascent adds that
requirement at run time (`QuestAnswers.FORGOTTEN_DROPS`).

## 2026-12-26: Melzar's demon room, and no bank trips out of the maze

Beside the lesser demon the quest helper said "Enter Melzar's Maze": its zone for the room's east part ran from x 2934
to 2933, so the fight went on by itself and the key stayed on the floor. That is upstream data without a way in from
outside, so this is the fork's one patch of an upstream file (one number, listed in `upstream-patches.txt`, guarded by
`DragonSlayerDemonRoomTest`); drop it when upstream fixes it.
`NearBanks` holds `RoomMaker` and `KitFetcher` back in the maze and on Crandor: a client restarted there would try to
fetch the lobsters eaten and the coins paid from a bank that cannot be walked to.

## 2026-12-26: a run is stopped by logging out, and a grave found at the start goes first

The client was killed for a fix while the player stood beside the lesser demon, and the player died there without a
client (the user pointed it out). Every stop now goes through `SafeStop`: F2P Ascent ends its step, fights and eats
until ten seconds after the last hit, logs out, and only then the harness closes the client. `f2pa-stop.mjs` asks for
it from outside. After three minutes without a logout the client is closed all the same, and the summary says so.
The next start went to a bank and began the quest before it looked at the grave. `GraveCollector` now holds everything
back from the first look at a grave it has no record of.

## 2026-12-26: lobsters are bought again during Dragon Slayer I

The user's wish: twice as many as the route's 20, so 40, as a reserve for a death or a mistake, and plenty for Elvarg.
`ElvargFood` works outside the maze and Crandor: with fewer than 8 carried before the maze, 14 after it or 18 for the
voyage it fills the inventory from the bank, and when the bank cannot, it buys the stock back up to 40 on the Grand
Exchange (at most 95 coins each), keeping back what Wormbrain and Klarense still have to be paid.

## 2026-12-26: open map chests are searched

Thalzar's and Melzar's chests shut again by themselves. The helper has no step for Melzar's open chest, so it only kept
opening it, and the user searched it by hand. F2P Ascent now clicks Search on either chest while it stands open and its
map piece is not carried. Not seen live: this account has both pieces.

## 2026-12-26: the new id of Lumbridge Castle's staircase

Dragon Slayer I's helper looks for staircase 16671, the game has 56230 there, so the helper never saw it and the player
stood still. `QuestAnswers.RENUMBERED` teaches a step the new id by the object's place, without an upstream patch.

## 2026-12-26: the map of Crandor is joined, and the ship left, by F2P Ascent

The quest helper pauses at "Use the three map parts together" for the player to do it. `CrandorMap` uses one piece on
another. The player stands in the ship's hull then, and the walker's data has neither her ladder nor her gangplank, so
`ShipExit` takes both once the map is there. From quest stage 7 on (Ned is the captain) the player stays aboard.

## 2026-12-26: the anti-dragon shield is worn everywhere on Crandor

The user's wish. The quest helper puts it on at the jump into Elvarg's lair only, and never looks again in the fight.
`DragonShield` puts it on as soon as the player is on Crandor, and again whenever it is off. `GearKeeper` leaves it on:
it does not replace a shield the route does not know.

## 2026-12-26: the way out of Elvarg's lair

The walker knows neither the lair's wall nor the secret door to the Karamja volcano, so the player stood still beside
the dead dragon. `ElvargExit` takes both. While the home teleport is ready the walker gets a minute in the lair to
cast it first; outside it the monsters break off the cast (seen by the user), so there it goes on at once. The fight itself was close: 18 of 19 lobsters at 40/40/40 with 40 Hitpoints.

## 2026-12-26: Mudfoot's Big Adventure is out of the route

The user's choice: it is not needed, and not available to an account that said it is an experienced player. Dragon
Slayer I is the last step now. The harness stops the run at "route complete"; before, only a step without an
executor ended it, so a finished route would have stood idle until the time limit.

## 2026-12-26: F2P Ascent is off by default

The user's wish: the route is finished for this account and the plugin is parked. Replaces the choice of 2026-12-21.
To test again, for example with a new account, switch F2P Ascent on in the plugin list first: the harness only
starts the client, and with the plugin off nothing logs the player out before it closes the client.
