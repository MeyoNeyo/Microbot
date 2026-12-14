# F2P account route: level 1 to max (theory)

Status: **draft route, not yet validated in game.** This document fixes *what* the account
should do and in which order. It is the input for a later orchestrator plugin; the
plugin design section at the end is a sketch, not a decision.

Account profile (2026-12-14):

- Fresh free-to-play account, normal (not ironman, not hardcore), botted with Microbot plugins.
- Tutorial Island is done; the account stands in Lumbridge with the tutorial starter kit.
- **No Adventure Paths**: the account told the Gielinor Guide it is "experienced", so it can
  never join. Account Starter's full run is out; its *Quest only* mode still does Mudfoot's
  Big Adventure.
- Play style: **ironman-like**. Gather and make your own supplies; use the GE only to buy a few
  shortcuts (quest items, feathers, runes) and, after the trade unlock, to sell surplus.
- "Max" means 99 in every F2P skill (15 skills, total 1493) where practical; Prayer 99 is the
  exception because it costs tens of millions of gp in F2P.

All numbers come from the OSRS Wiki (read 2026-12-14); see [Sources](#sources). GE prices and
profits are snapshots and move. The quest order follows the wiki's *F2P ironman* optimal quest
guide, adjusted for this account.

## 1. Constraints that shape the route

### New-account restrictions (Free-to-play page)

Lifted only when **all three** are met (or by buying membership):

| Requirement | How the route meets it |
|---|---|
| 20 hours played | Comes naturally; schedule quests and non-sell skilling inside these hours |
| 10 quest points | Quest block A (phase 2) |
| Total level 100 | Training block 1 (phase 3) passes it: melee 20/20/20 plus Hitpoints and the gathering skills |

Until then:

- **GE: cannot create sell offers for "commonly botted items". Buying is allowed.** The blocked
  list includes: oak, willow and yew logs, raw and
  cooked shrimps, anchovies and lobster, clay and soft clay, copper, tin, iron, silver, gold,
  coal, mithril, adamantite and runite ore, air/water/earth/fire/mind/chaos runes, cowhide,
  leather, hard leather, red spiders' eggs, steel bar, redberries, ashes, vial (of water), jug
  of water, fishing bait, feather, eye of newt, wine of Zamorak.
- Cannot give items in a player trade or drop items for others; can receive.
- Cannot log in to PvP worlds.

Consequence: before the unlock, money comes from **quest coin rewards and selling items not on
the list** (for example big bones, limpwurt roots, bronze/iron bars, smithed items, gold
jewellery). Gathering for profit (ore, logs, fish) only pays after the unlock.

### F2P limits that cap methods

- 3 GE slots; buy limits per 4 hours per item.
- Gear caps: rune melee, green d'hide + maple shortbow + adamant arrows, elemental staves.
  No weapon upgrade past 40 Attack.
- Magic: strike/bolt/blast spells, teleports, alchemy, enchant 1-4, Superheat.
- Runecraft: elemental, mind and body runes only; no pouches.
- Prayer up to Protect from Melee (43) and Mystic Might (45) are the useful ones.

## 2. Route overview

| Phase | Goal | Exit condition |
|---|---|---|
| 2 | Quest block A: safe, no-combat quests | 13 QP, essence mine open |
| 3 | Training block 1 + Mudfoot | Melee ~20, food supply, Mudfoot's Big Adventure done |
| 4 | Quest block B: combat and skill quests | All F2P quests except Shield of Arrav and Dragon Slayer I |
| 5 | Trade unlock | 20 h played + 10 QP + total 100 (comes during phases 2-4) |
| 6 | Dragon Slayer I prep and quest | DS1 done; Corsair Cove open |
| 7 | Long tail to 99 | Per-skill methods in section 6 |

Phases 0 and 1 (Adventure Paths) do not apply to this account. Mudfoot is done with Account
Starter's **Quest only** mode in phase 3.

Speed rule (decision 1): within the safe, self-sufficient options, always pick the **fastest
XP** method, not the most AFK one.

## 3. Phases 2-3: from Lumbridge to Mudfoot

**Phase 2 – quest block A** (no skill or combat requirements; all near Lumbridge, Draynor,
Varrock and Port Sarim):

| # | Quest | QP (total) | Reward | Self-sufficient notes |
|---|---|---|---|---|
| 1 | Cook's Assistant | 1 (1) | Cooking 300 | Egg, milk, flour all gathered in Lumbridge |
| 2 | Sheep Shearer | 1 (2) | Crafting 150 | Shear and spin **3 extra balls of wool** for Prince Ali |
| 3 | X Marks the Spot | 1 (3) | 300 XP lamp | Lamp → Prayer (wiki tip for the DS1 Prayer grind) |
| 4 | Rune Mysteries | 1 (4) | Runecraft 500 | Opens the rune essence mine |
| 5 | The Restless Ghost | 1 (5) | Prayer 1,125 | Skeleton lvl 13 can be run past |
| 6 | Romeo & Juliet | 5 (10) | 500 XP lamp | **10 QP reached** |
| 7 | Pirate's Treasure | 2 (12) | Cooking 800 | Needs coins for the boat and rum |
| 8 | Misthalin Mystery | 1 (13) | Crafting 600 | |

Learning the Ropes (Tutorial Island) may also count as 1 QP; the pages read disagree on this,
so the totals here ignore it.

**Phase 3 – training block 1 + Mudfoot** (all free, own supplies):

| Skill | Target | Where | Why |
|---|---|---|---|
| Attack / Strength / Defence | 20 / 20 / 20 | Chickens and cows (Lumbridge) → giant frogs (Lumbridge Swamp, from ~20) | Vampyre Slayer, Mudfoot, quest bosses |
| Fishing / Cooking | 15 / 15 | Shrimp and anchovies at Draynor or Lumbridge Swamp; cook on a fire or the Lumbridge range | Food for every later fight; Cooking 10 for Knight's Sword |
| Woodcutting / Firemaking | 15 / 15 | Normal trees, burn the logs | Fires for cooking |
| Prayer | bury everything | Bones from chickens, cows and frogs (big bones) | Prayer for DS1 later |
| Ranged / Magic | a few levels each | Starter bow/arrows and runes; Wind Strike on chickens | Mudfoot's mage and warrior fights need Ranged and Magic XP |

Then **Mudfoot's Big Adventure** (1 QP → 14): Account Starter with *Quest only* on. Reward:
bow, arrows, staff, runes, 500 coins, 4 × 500 XP lamps.

## 4. Phase 4: quest block B

Order follows the wiki's F2P ironman guide. Running QP assumes phases 2-3 (14 QP).

| # | Quest | QP (total) | XP reward | Before you start |
|---|---|---|---|---|
| 1 | Prince Ali Rescue | 3 (17) | Crafting 500, Smithing 500 | Wool, soft clay, bronze bar (mine + smelt), pink skirt, onions, redberries, ashes, flour, bucket of water, beers; 700 coins reward |
| 2 | Imp Catcher | 1 (18) | Magic 875 | 4 beads: kill imps or buy them on the GE (buying is allowed) |
| 3 | Ernest the Chicken | 4 (22) | 500 XP lamp | 300 coins |
| 4 | Vampyre Slayer | 3 (25) | Attack 4,825 | Count Draynor lvl 34: melee 20 + food, or safespot |
| 5 | Doric's Quest | 1 (26) | Mining 1,300 | Mine 6 clay, 4 copper, 2 iron ore; 180 coins |
| 6 | Goblin Diplomacy | 5 (31) | Crafting 200 | Orange and blue dye (make your own or buy) |
| 7 | Black Knights' Fortress | 3 (34) | 2 × 1,000 lamp | Bronze med helm, iron chainbody, cabbage; 2,500 coins |
| 8 | Demon Slayer | 3 (37) | 2 × 1,000 lamp | Delrith lvl 27: armour and food |
| 9 | Below Ice Mountain | 1 (38) | Mining 1,200 | Bread, cooked meat, knife; 2,000 coins; opens Camdozaal |
| 10 | The Knight's Sword | 1 (39) | Smithing 12,725 | **Mining 10, Cooking 10**; iron bars (mine + smelt) |
| 11 | Witch's Potion | 1 (40) | Magic 325 | Onion, eye of newt, burnt meat |
| 12 | The Ides of Milk | 1 (41) | 1,000 combat lamp | Bull lvl 30; opens Brutus |
| 13 | The Corsair Curse | 2 (43) | Firemaking 1,200 | Ithoi lvl 35: melee ~30 and trout first |

Skipped: **Shield of Arrav** (needs a second player in the other gang; general game knowledge,
not from the pages read). Dragon Slayer I follows in phase 6.

Training inside this phase, in the gaps between quests:

- Mining 15 and Smithing via own bronze/iron bars before Prince Ali and Knight's Sword.
- Fishing 20 (fly fishing; feathers are the one GE buy that pays off early) and Cooking 20+
  for trout before Corsair Curse.
- Melee to ~30 (giant frogs, Al Kharid warriors) before Corsair Curse.

**Lamp policy (decided): every lamp goes to Prayer.** About 8,600 XP in free lamps (X Marks,
Romeo & Juliet, Mudfoot ×4, Ernest, Black Knights ×2, Demon Slayer ×2; Ides of Milk's combat
lamp can also go to Prayer). With The Restless Ghost's 1,125 that is roughly 9,700 Prayer XP:
about **Prayer 27** from quests alone (level 27 = 9,730 XP, level 31 = 14,833 XP, standard XP
table). The rest to 43-45 comes from burying own bones (big bones from giant frogs and hill
giants).

### Phase 6: Dragon Slayer I

Requirements: 32 QP (met after quest block B), Crafting 8 (quests), **Smithing 34**. Elvarg is
level 83; the wiki calls the stats needed "significantly higher than any other" F2P quest.

Decision: do DS1 only when a **readiness check** passes. The plugin checks this from game
state before it starts the quest; a fail means "train first", not "try anyway".

| Check | Target | Source of the item / level |
|---|---|---|
| Attack / Strength / Defence | 40 / 40 / 40 | Hill giants, giant frogs (section 5) |
| Hitpoints | ~40 | Follows from melee |
| Prayer | 31+ (Protect Item not needed; just buffer) | Lamps + bones |
| Smithing | 34 | Knight's Sword + own bars |
| Crafting | 8 | Quests |
| Weapon | Rune scimitar (40 Att) or adamant scimitar (30) | Buy on the GE (buying is allowed) |
| Armour | Rune or adamant med/full helm, platelegs; body is the reward | GE buy, or own smithing later |
| Shield | Anti-dragon shield | Free from Duke Horacio, Lumbridge Castle |
| Food | 20+ of the best own fish (salmon/tuna/lobster/swordfish) | Own fishing and cooking |

The 40/40/40 target is this document's proposal, derived from Elvarg's level and the wiki's
warning; the wiki pages read give no exact recommended levels. Reward: Strength and Defence
18,650 each, rune platebody, Corsair Cove (maples, swordfish, ogresses).

## 5. Mid-game skilling targets

Goal: get every skill past its slow early levels, with skills feeding each other, before the
long grind. Targets are where the next method unlocks.

| Skill | Target | Method to get there | Feeds |
|---|---|---|---|
| Attack/Strength/Defence | 40 | Al Kharid warriors (20-30), giant frogs (20-40), hill giants (30-50) | Rune gear, DS1 |
| Ranged | 40 | Seagulls → barbarians → giant frogs | Green d'hide |
| Magic | 33-43 | Splash/combat with strikes, quests | 43 Superheat, 33 Telegrab, 37 Falador tele |
| Prayer | 31-43 | Lamps + bury big bones from frogs/hill giants | Protect from Melee for ogresses/demons |
| Mining | 15 → 41 | Copper/tin, then iron at Al Kharid | Smithing |
| Smithing | 34 | Knight's Sword to 29, then bronze/iron items from own bars | DS1 req (34) |
| Crafting | 8+ | Quests get ~10 | DS1 req (8) |
| Woodcutting | 30 | Normal → oak → willow (Draynor) | Firemaking |
| Firemaking | 30 | Burn own logs | Corsair Curse is quest XP |
| Fishing | 20-40 | Shrimp/anchovies → fly fishing trout/salmon | Cooking, food |
| Cooking | 30 | Cook own catch | Food for combat |
| Runecraft | 20 | Air → earth → fire, own essence (Rune Mysteries) | Body runes 20+ |

After the trade unlock, profitable gathering (ore, logs, fish) can be sold, and money for
the expensive skills (Prayer, Smithing, Magic, Firemaking) comes from there.

## 6. Phase 7: long tail per skill (wiki methods)

| Skill | Levels → method |
|---|---|
| Melee | 30-50 hill giants / hobgoblins; 40-60 moss giants, flesh crawlers; 60-99 giant spiders (Stronghold, AFK); 80-99 ogresses (Corsair Cove, after DS1 + Corsair Curse) or lesser demons with Protect from Melee |
| Ranged | 26-56 giant frogs; 57-99 moss giants (~35k XP/hr at 72 with adamant arrows); 82+ ogresses |
| Magic | 13 Fire Strike splash (AFK); 35 Fire Bolt splash; 55 High Alchemy (up to 78k/hr); 59 Fire Blast in Asgarnian Ice Dungeon (~70k/hr, safespot) |
| Prayer | Bury drops; vile ashes from the GE (25 XP, ~119 gp each) when money allows. Practical target: 43-45, not 99 |
| Mining | 15-99 iron at Al Kharid (3-rock tile, ~50k/hr); 70-85 adamantite in the Mining Guild (profitable); runite in the Wilderness is out of scope (PvP risk) |
| Smithing | Platebodies by metal (iron 33, steel 48, mithril 68, adamant 88, rune 98) at Varrock west anvil; or AFK smelting at Edgeville. Money sink until adamant |
| Fishing | 20-99 fly fishing (Barbarian Village/Lumbridge, AFK); 40 lobsters and 50+ tuna/swordfish at Musa Point for money |
| Cooking | Cook own fish; 35+ jugs of wine (fastest, ~470k/hr, costs ~77 gp each) |
| Woodcutting | 30-60 willows; 60-99 yews (profitable); maples at Corsair Cove after DS1 |
| Firemaking | GE tile line-burning: oak 15, willow 30, maple 45, yew 60 (~300k/hr). Bought logs |
| Crafting | 5-20 gold jewellery (profit); 20+ cut gems; 8-99 pottery; amulet stringing for money |
| Runecraft | 20-99 body runes (profitable, ~18M to 99 with bought essence) |
| Hitpoints | Follows combat |

## 7. Mapping to existing plugins

Capabilities below are from the Hub manifest and plugin descriptions only; **none is verified
in game yet.**

| Route step | Existing plugin | Gap to check |
|---|---|---|
| Mudfoot's Big Adventure | Account Starter, *Quest only* mode | The built-in Quest Helper has no Mudfoot helper (quest is from Nov 2026) |
| All other quests | Built-in Microbot Quest Helper (`microbot/questhelper`, `QuestScript`), "Obtain Missing Items" | Which F2P quests it completes unattended; its item fetching must stay self-sufficient (gather, not buy) |
| Melee/Ranged training | AIO Fighter | Spot list, food/banking, safespots |
| Magic | AIO Magic, Jewellery Enchant | Splashing support |
| Mining | Auto Mining, Essence Mining | Al Kharid 3-rock tile |
| Smithing | Auto Smelting (+ anvil smithing?) | No anvil plugin found yet |
| Fishing | Fishing | Fly fishing + drop mode |
| Cooking | Auto Cooking | Wine making |
| Woodcutting | Auto Woodcutting | |
| Firemaking | AI Firemaking, Firemaking trainer | GE-tile line mode |
| Crafting | Crafting | Gold jewellery, pottery |
| Runecraft | Auto Runecrafter (F2P) | Body runes |
| Always on | Random Event Handler, Break Handler | |

The missing piece is an **orchestrator**: something that knows the current phase, picks the
next step, starts the right plugin with the right settings, and stops it at the target.

## 8. Decisions (2026-12-14)

1. **Speed**: fastest XP among safe, self-sufficient methods (not most AFK).
2. **Lamps**: all to Prayer.
3. **Shield of Arrav**: skipped (needs a second player).
4. **Dragon Slayer I**: yes, gated by the readiness check in phase 6.
5. **Wilderness content**: excluded.
6. **Prayer**: 43-45 for now; 99 later as one of the last skills.
7. **Resume**: the plugin must pick up where the account is, every time it starts (section 9).
8. Still open: hours per day and break pattern.

## 9. Plugin requirements and design (draft)

### What the plugin must know on every start (decision 7)

Nothing is trusted from a previous session alone; everything is re-read from the game:

| Question | Read from | API in this client |
|---|---|---|
| Which quests are done / started / not started | Quest state | `Rs2Player.getQuestState(Quest)` |
| Quest points | QP varp | client varp (to confirm in the prototype) |
| Skill levels | Real levels | `Rs2Player.getRealSkillLevel(Skill)` |
| Items carried | Inventory | inventory queryable |
| Items in the bank | Bank mirror cache, restored at login | `Rs2Bank.restoreBankMirrorCache()`, `Rs2Bank.hasBankItem(..)` |
| Hours played (trade unlock) | Not found in the client yet | **Gap**: read the in-game play time, or count own session time |

### Route as data

The route is a list of **steps** in a data file, so the order can change without code. Each
step has:

- `done`: a condition on game state (quest finished, skill ≥ level, item owned, QP ≥ n).
- `requires`: skills, quests and items needed to start it.
- `gather`: how to get each missing item, self-sufficient first (mine, fish, buy only if the
  item is on an allowed-to-buy list).
- `run`: the executor (an existing plugin with settings, the Quest Helper for a quest, or own
  code).

On start the plugin walks the list from the top: the first step whose `done` is false is the
current step. If its `requires` are not met it schedules the matching `gather` or training
steps first. That is what makes "start anywhere, continue where you were" work.

### Status panel (what the user asked to see)

- Done: quests and targets already met.
- Now: current step, and why it was chosen.
- Blocked: missing items or levels, and the step that will fix them.
- Next: the following few steps.
- Trade unlock progress: QP x/10, total level x/100, hours x/20.

### Executors

- Quests: the built-in Microbot Quest Helper (`microbot/questhelper/QuestScript`); Mudfoot via
  Account Starter *Quest only*.
- Skilling and combat: existing Hub plugins, started and stopped with
  `Microbot.startPlugin(..)` / `Microbot.stopPlugin(..)` / `Microbot.isPluginEnabled(..)`,
  configured through their config group.
- The plugin itself stops a delegated plugin when the step's `done` becomes true.

### First prototypes (decide before writing the real plugin)

1. **State reader**: a probe that prints the status panel data (quests, QP, levels, inventory,
   bank cache) for the logged-in account. Proves the resume logic's inputs.
2. **Delegation**: start one Hub plugin (for example Auto Woodcutting) with set config, stop it
   at a target level. Decides between "orchestrate existing plugins" and "own executors".
3. **Quest Helper unattended**: run Cook's Assistant through `QuestScript` from start to end.

## Sources

- https://oldschool.runescape.wiki/w/Free-to-play (new-account restrictions, F2P limits)
- https://oldschool.runescape.wiki/w/Grand_Exchange (restricted sell list)
- https://oldschool.runescape.wiki/w/Optimal_quest_guide/Free-to-play
- https://oldschool.runescape.wiki/w/Optimal_quest_guide/Free-to-play/Ironman
- https://oldschool.runescape.wiki/w/Quests/Free-to-play
- https://oldschool.runescape.wiki/w/Quest_experience_rewards_(F2P)
- https://oldschool.runescape.wiki/w/Free-to-play_melee_training
- https://oldschool.runescape.wiki/w/Free-to-play_Ranged_training
- https://oldschool.runescape.wiki/w/Free-to-play_Magic_training
- https://oldschool.runescape.wiki/w/Free-to-play_Prayer_training
- https://oldschool.runescape.wiki/w/Free-to-play_Mining_training
- https://oldschool.runescape.wiki/w/Free-to-play_Smithing_training
- https://oldschool.runescape.wiki/w/Free-to-play_Fishing_training
- https://oldschool.runescape.wiki/w/Free-to-play_Cooking_training
- https://oldschool.runescape.wiki/w/Free-to-play_Woodcutting_training
- https://oldschool.runescape.wiki/w/Free-to-play_Firemaking_training
- https://oldschool.runescape.wiki/w/Free-to-play_Crafting_training
- https://oldschool.runescape.wiki/w/Free-to-play_Runecraft_training
