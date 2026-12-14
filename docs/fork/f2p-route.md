# F2P account route: level 1 to max (theory)

Status: **draft route, not yet validated in game.** This document fixes *what* the account
should do and in which order. It is the input for a later orchestrator plugin; the
plugin design section at the end is a sketch, not a decision.

Account profile: fresh free-to-play account, normal (not ironman, not hardcore), botted with
Microbot plugins. "Max" means 99 in every F2P skill (15 skills, total 1493) where that is
practical; Prayer 99 is the exception because it costs tens of millions of gp in F2P.

All numbers come from the OSRS Wiki (read 2026-12-14); see [Sources](#sources). GE prices and
profits are snapshots and move.

## 1. Constraints that shape the route

### New-account restrictions (Free-to-play page)

Lifted only when **all three** are met (or by buying membership):

| Requirement | How the route meets it |
|---|---|
| 20 hours played | Comes naturally; schedule quests and non-sell skilling inside these hours |
| 10 quest points | Phase 2 (fast quests) |
| Total level 100 | Account Starter alone passes it (five combat skills at 20 is already 100) |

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
| 0 | Tutorial Island | Learning the Ropes done (1 QP), Adventure Paths chosen ("new" or "returning") |
| 1 | Account Starter | Combat and Gatherer paths done, rewards claimed, Mudfoot's Big Adventure done |
| 2 | Fast quest points | 10+ QP |
| 3 | Main quest block | All F2P quests except Dragon Slayer I |
| 4 | Unlock trading | 20 hours played (filled with phase 3 and 5 work) |
| 5 | Mid-game skilling | All skills to their "money engine" levels (table in section 5) |
| 6 | Dragon Slayer I | Done (Corsair Cove: maples, swordfish, ogresses) |
| 7 | Long tail to 99 | Per-skill methods in section 6 |

## 3. Phases 0-2: start and the first 10 quest points

**Phase 0 – Tutorial Island.** Answer the Gielinor Guide with "new" or "returning" so the
account gets Adventure Paths. Not ironman. Existing plugin: `TutorialIslandPlugin` (Hub).

**Phase 1 – Account Starter** (Hub plugin, see its config): Combat path (Attack, Strength,
Defence, Ranged, Magic up to level 20), Gatherer path (Fishing, Woodcutting, Mining to 5),
all kits/lamps/vouchers, then Mudfoot's Big Adventure (1 QP, bow, arrows, staff, runes,
500 coins, 4 × 500 XP lamps). Recommended settings: Paths = Everything, Bury bones = on,
Spending limit > 0 only if the account has coins.

After phase 1 the account has 2 QP (Learning the Ropes, Mudfoot) and roughly 5 × 20 combat
plus Hitpoints, which already puts total level above 100.

**Phase 2 – cheapest 10 QP** (no skill or QP requirements, all safe at low combat):

| # | Quest | QP | Reward |
|---|---|---|---|
| 1 | Cook's Assistant | 1 | Cooking 300 |
| 2 | Sheep Shearer | 1 | Crafting 150 |
| 3 | X Marks the Spot | 1 | 300 XP lamp |
| 4 | Pirate's Treasure | 2 | Cooking 800 (needs 36 coins for beers) |
| 5 | Rune Mysteries | 1 | Runecraft 500; unlocks the essence mine |
| 6 | Romeo & Juliet | 5 | 500 XP lamp |

Running total with phase 1: 2 + 11 = **13 QP**. Trade unlock now waits only on the 20 hours.

## 4. Phase 3: the main quest block

Order follows the wiki's F2P optimal quest guide, minus the phase 1-2 quests. Running QP
assumes phase 2 is done (13 QP).

| # | Quest | QP (total) | XP reward | Notes / danger |
|---|---|---|---|---|
| 1 | The Restless Ghost | 1 (14) | Prayer 1,125 | Skeleton lvl 13 |
| 2 | Prince Ali Rescue | 3 (17) | Crafting 500, Smithing 500 | Many items (wool, soft clay, bronze bar, pink skirt, ...); 700 coins |
| 3 | Misthalin Mystery | 1 (18) | Crafting 600 | |
| 4 | Imp Catcher | 1 (19) | Magic 875 | 4 beads: buy on the GE (buying is allowed before the unlock) |
| 5 | Ernest the Chicken | 4 (23) | 500 XP lamp | 300 coins |
| 6 | Vampyre Slayer | 3 (26) | Attack 4,825 | Count Draynor lvl 34: needs ~20 melee + food (phase 1 gives this) |
| 7 | Doric's Quest | 1 (27) | Mining 1,300 | 6 clay, 4 copper, 2 iron ore; 180 coins |
| 8 | Black Knights' Fortress | 3 (30) | 2 × 1,000 lamp | 12 QP req; 2,500 coins |
| 9 | Shield of Arrav | 1 (31) | 500 lamp | Needs a second player in the other gang (general game knowledge, not from the pages read); **skip unless a partner is available** |
| 10 | Demon Slayer | 3 (34) | 2 × 1,000 lamp | Delrith lvl 27 |
| 11 | Below Ice Mountain | 1 (35) | Mining 1,200 | 16 QP req; 2,000 coins; unlocks Camdozaal |
| 12 | Witch's Potion | 1 (36) | Magic 325 | |
| 13 | Goblin Diplomacy | 5 (41) | Crafting 200 | Orange and blue dye |
| 14 | The Knight's Sword | 1 (42) | Smithing 12,725 | **Mining 10 and Cooking 10 required** |
| 15 | The Ides of Milk | 1 (43) | 1,000 combat lamp | Bull lvl 30; unlocks Brutus |
| 16 | The Corsair Curse | 2 (45) | Firemaking 1,200 | Ithoi lvl 35: train combat to ~30 first |

Without Shield of Arrav this ends at **44 QP**; Dragon Slayer I needs 32, so it is not blocked.

Training inserted in this phase (all doable before the trade unlock):

- Before Knight's Sword: Mining 10 (Doric's gives most of it) and Cooking 10 (Cook's +
  Pirate's give ~level 9; cook a few shrimp).
- Before Corsair Curse: melee to ~30 (Al Kharid warriors / giant frogs, section 6).

**Lamp policy (open decision, see section 8).** About 8,600 XP in free lamps. Default
proposal: put them in **Prayer** (slow and expensive in F2P; the wiki also suggests the X
Marks lamp for Prayer) until Prayer 31, then Magic.

## 5. Phase 5: mid-game skilling targets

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
| Phase 0 | TutorialIslandPlugin (Hub) | Does it pick Adventure Paths? |
| Phase 1 | Account Starter 1.0.4 (built locally from Microbot-Hub PR #1112) | — |
| Phases 2, 3, 6 quests | Built-in Microbot Quest Helper (`microbot/questhelper`, `QuestScript`), "Obtain Missing Items" | Which F2P quests it completes unattended; item buying before trade unlock |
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

## 8. Open decisions (for the user)

1. **What "optimal" means**: fastest XP, most AFK/robust for a bot, or most money. Proposal:
   robust and AFK first, because a failing bot step costs more than slower XP.
2. **Lamp skill**: Prayer (proposal), or spread over slow skills.
3. **Shield of Arrav**: skip (proposal) or do it with a second account.
4. **Dragon Slayer I**: include (proposal; unlocks Corsair Cove) or stop at 44 QP.
5. **Wilderness content** (runite, greater demons, lava maze): exclude (proposal).
6. **Prayer target**: 43-45 (proposal) instead of 99.
7. **Session shape**: hours per day and break pattern; affects the 20-hour unlock timing.

## 9. Plugin implications (sketch, decided after the route is agreed)

- One fork-owned plugin (for example `f2proute`) with a state machine (see
  `microbot/statemachine/AGENTS.md`): phases from section 2, a step list per phase, each step
  = *goal condition* (skill level, quest state, QP, varbit) + *executor* (delegate to an
  existing plugin, or own code where no plugin fits).
- The route itself as data (JSON/enum), so the order can change without code changes.
- Progress derived from game state (skills, quest states, play time), never only stored, so
  a restart resumes correctly.
- First prototype question to answer: can one plugin start, configure and stop another Hub
  plugin reliably? That decides between "orchestrate existing plugins" and "own executors".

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
