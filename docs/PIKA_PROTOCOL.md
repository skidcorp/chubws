# PikaNetwork BedWars formats

PikaNetwork publishes no client protocol, so chubws reads what the vanilla client already gets: the server address, sidebar, scoreboard teams, tab list, chat and container windows.

- **CONFIRMED**: seen in a source that works with PikaNetwork. Not checked in game by us.
- **UNVERIFIED**: our inference. The feature may stay silent or be incomplete until someone checks it on the server.

All parsing is in `detector/PikaParser.kt`; shop checks are in `features/shop/BedwarsShop.kt`. With Debug Mode on, recognised chat messages are written to the log.

## Sources

| Id | Source |
|----|--------|
| KRO | [Krovus7/pika-overlay `patterns.ts`](https://github.com/Krovus7/pika-overlay/blob/9a18e8c6f81c4e20f3f19e5a86c5d9971c265516/src/main/log/patterns.ts), [its tests](https://github.com/Krovus7/pika-overlay/blob/9a18e8c6f81c4e20f3f19e5a86c5d9971c265516/tests/log-parser.test.ts) and [ADR-0012](https://github.com/Krovus7/pika-overlay/blob/9a18e8c6f81c4e20f3f19e5a86c5d9971c265516/docs/adr/0012-table-follows-the-lobby.md), checked by its author against logs of 174 Pika matches |
| CHU | [liwwyy/ChuStatsu `PikaContext.java`](https://github.com/liwwyy/ChuStatsu/blob/26a3d83c78d14322dd211254bdb33e7dae984d5a/src/main/java/dev/chustatsu/PikaContext.java) |
| GEM | [Wondermine/GemClient `PikaHelper.java`](https://github.com/Wondermine/GemClient/blob/438a3430be452cbdf756e0876636086313b832d0/src/main/java/io/wonderfied/helpers/PikaHelper.java) |
| KYR | [kyizl/kyra `proxy.ts`](https://github.com/kyizl/kyra/blob/14db34c404c7327df7f958981a274a47f2145f77/src/main/proxy.ts) |
| NBT | [kyizl/pika-nbt `chat-patterns.ts`](https://github.com/kyizl/pika-nbt/blob/c7d9030d8f84898694baec7adee1a730201a942a/src/core/chat-patterns.ts) |
| LIQ | [CCBlueX/LiquidBounce `pika-network.json`](https://github.com/CCBlueX/LiquidBounce/blob/6bb0eecac492d15c20727a1b9c9f3f83571c2eec/src/main/resources/resources/liquidbounce/data/shops/pika-network.json) |
| AIO | [unhazy/pika-aio `express.js`](https://github.com/unhazy/pika-aio/blob/main/src-tauri/express.js) |
| GUIDE | [BedWars guide on the PikaNetwork forum](https://pika-network.net/posts/388421) |

Only facts about the formats were taken from these projects, no code.

## Server address

| Format | Status | Source |
|--------|--------|--------|
| `pika-network.net`, `pika.host` and their subdomains | CONFIRMED | CHU |
| `pikasys.net` subdomains | CONFIRMED | AIO |
| Server brand | Unknown, not used | |

## Sidebar

| Format | Status | Source |
|--------|--------|--------|
| Title reads `BedWars` once colors and spaces are removed; the hub's reads `PikaNetwork` | CONFIRMED | CHU, GEM |
| BedWars lobby has a line with `All Wins` | CONFIRMED | GEM |
| Waiting room has a `Map: <name>` line and no team lines | CONFIRMED | CHU, GEM |
| A running match has lines with the team names (`Red`) | CONFIRMED | CHU |
| Whether a running match still shows the map: the sources disagree, so the waiting room's map is kept | CONFIRMED (disagreement) | CHU, GEM |
| Lines may be split over a scoreboard team's prefix and suffix | CONFIRMED | GEM |
| Layout of a team line: optional icon or letter, team name, then a bed marker (`✔` `❤` / `✘` `✖`) and/or a number of players | UNVERIFIED | |
| `Mode: <name>` line | UNVERIFIED | |

A number without a bed marker says nothing about the bed. The bed is then taken as alive only if chubws saw the match start, and as destroyed after the chat message below. If you join a running match, it stays unknown.

## Teams and tab list

| Format | Status | Source |
|--------|--------|--------|
| The scoreboard team's registered name contains the color's name | CONFIRMED | KYR |
| Eliminated players stay on the server as spectators | CONFIRMED | KRO |
| Color code before the player's name, used when the registered name doesn't help | UNVERIFIED | |
| Dead players waiting to respawn are spectators or leave the tab list | UNVERIFIED | |
| Health of far away players in the tab list | UNVERIFIED | |

## Modes

| Format | Status | Source |
|--------|--------|--------|
| Solo and Doubles have 8 teams, Triples and Quadruples have 4 | CONFIRMED | GUIDE |
| Mode worked out as queue size / number of teams, used when there is no `Mode:` line | UNVERIFIED | |

## Chat

`▸` can be another symbol; logs often show it as `?`.

| Message | Status | Source |
|---------|--------|--------|
| `Goodluck with your BedWars Game` when the match starts | CONFIRMED | KRO |
| `BedWars ▸ The game will start in 60 seconds.` (countdown, ignored) | CONFIRMED | KRO |
| `BedWars ▸ <player> has joined! (3/8)` and `has quit!` | CONFIRMED | KRO |
| `Red Team's Bed <text> <player>`; the text depends on the breaker's cosmetics, e.g. `has been destroyed by`, `experienced nuclear decay from` | CONFIRMED | KRO, real game logs |
| `⚠ Team Gray has been eliminated from the game!` | CONFIRMED | real game logs |
| `Your Bed has been destroyed`, in case your own bed has its own message | UNVERIFIED | |
| `<victim> ... FINAL KILL`, optionally `[x2]`; the text in between depends on the killer's cosmetics | CONFIRMED | KRO |
| Other deaths: `<victim> was killed by`, `has been killed by`, `slipped into the void for` and similar | UNVERIFIED without `FINAL KILL` | |
| `Team Upgrade ▸ <player> purchased Sharpened Swords I.` | CONFIRMED | KRO |
| The same message for traps | UNVERIFIED | |
| `<trap> has been triggered`, `was set off` or `activated` | UNVERIFIED | |
| `won the game` or `game has ended` | CONFIRMED | NBT |
| Team chat `BLUE <player>: text`, never read as a server message | CONFIRMED | KRO |

## Upgrades and traps

From GUIDE, CONFIRMED as names: Forge (4 levels), Maniac Miner (2), Sharpened Swords (1), Reinforced Armor (4), Heal Pool (1), and the traps Escape Room (Blindness) and Show Me Your Hands (Mining Fatigue). Any other purchased upgrade is shown under the name the server gives it. A new trap without `trap` or `alarm` in its name would be listed as an upgrade.

## Windows

| Format | Status | Source |
|--------|--------|--------|
| Shop title contains `shop` | CONFIRMED | LIQ |
| Title of the upgrades window | Unknown | |
| Items for sale have a price line such as `Cost: 4 Iron` in their lore, used where the title doesn't say `shop` | UNVERIFIED | |
| The shop accepts a middle click as a purchase | UNVERIFIED | |
| The ender chest opens as a normal chest window; it is recognised by the block you looked at | UNVERIFIED | |

## What the server doesn't tell

- **Build limit**: no source gives a value or a refusal message, so it is a setting. Private games let the owner choose it (NBT).
- **Owner of a bed**: worked out from, in this order: the base's shopkeepers, who wear leather armor in the team's color and have it in their bold name (reported by a player); whose players are near it in the first 10 seconds; at least 5 wool blocks of a color that this base has more of than every other base; other dyed blocks, compared the same way; whose players are seen near it later; and the last bed goes to the last team. A bed that can't be told apart keeps the vanilla look.
- **Ender chest contents**: only sent while it is open, so the counts are from the last time you opened it.
- **Upgrades bought before you joined** a running match.
