# AFK Anchors

<img src="src/main/resources/assets/afkanchors/icon.png" alt="AFK Anchors logo" width="128" align="right">

Farms that keep running while you are away, for Minecraft 26.4.1 (Fabric). A **Chunk Anchor** keeps chunks loaded and
ticking with nobody near: furnaces, hoppers, redstone and crops run, but no mobs spawn there. Three sizes reach 1 x 1,
3 x 3 and 5 x 5 chunks, and a map picks which of them load. An **AFK Anchor** puts a **statue** of you on top of
itself: the game takes the statue for a player, so mobs spawn and despawn around it as they would around you, each
statue has its own mob cap and chunks load around it. The statue cannot be hurt, monsters ignore it and it stays out of
the player list; it is awake for a time you set, 8 hours at first, up to forever. The **Overview Scroll** lists every
anchor on the server with a way there and to its settings. Everything is in its own creative tab, *AFK Anchors*.

> *"I never left. My statue says so."*

![A Grand Chunk Anchor and an AFK Anchor with its statue](docs/statue.png)

## Download

Get `afkanchors-<version>.jar` from [CurseForge](https://www.curseforge.com/minecraft/mc-mods/afk-anchors) or the
[GitHub releases](../../releases) and put it into `mods/` on the client and the server, next to Fabric API. Requires
Minecraft 26.4.1, Fabric Loader 0.20.1+ and Java 25.

## The guide book

The **AFK Anchors Guide** is a book with a chapter for each anchor and the scroll, and one on what the server allows,
with the recipes, in English and German. Craft it from a book and an amethyst shard, or take it from the creative tab.
Right-click opens it, E or Escape closes it; the anchors' and the scroll's tabs are on the left, the topics' on the
right.

This page follows the book chapter by chapter and adds the details that do not fit on its pages.

![The guide book open on the AFK Anchor chapter](docs/book.png)

<!-- listing:skip -->
| Chapter | |
|---|---|
| [Getting Started](#getting-started) | three steps to a farm that runs alone |
| [Chunk Anchor](#chunk-anchor) | three sizes, the chunk map |
| [AFK Anchor](#afk-anchor) | the statue, its active time |
| [Overview Scroll](#overview-scroll) | every anchor, Teleport and Edit |
| [Server](#server) | the limits and switches of this server |

Not in the book: [Config](#config), [Building](#building).
<!-- listing:end -->

## Getting Started

AFK Anchors keeps your farms running while you are away.

1. Set down a **Chunk Anchor** and pick its chunks on the map.
2. Set down an **AFK Anchor** by your mob farm: your statue appears.
3. Read the **Overview Scroll** to find every anchor again.

## Chunk Anchor

A block that keeps chunks loaded and ticking with nobody near.

> *"The furnace works nights now."*

**Crafting** – iron, amethyst shards, an ender pearl and a redstone block:

```
I A I      I = iron ingot, A = amethyst shard
A E A      E = ender pearl
I R I      R = block of redstone
```

The bigger ones are made from the smaller:

```
B E B      B = block of amethyst, E = ender pearl         D Y D      D = diamond, Y = eye of ender
E C E      C = Chunk Anchor  → Greater Chunk Anchor        Y G Y      G = Greater Chunk Anchor → Grand Chunk Anchor
B E B                                                     D Y D
```

| Anchor | Reach |
|---|---|
| Chunk Anchor | its own chunk |
| Greater Chunk Anchor | 3 x 3 chunks around it |
| Grand Chunk Anchor | 5 x 5 chunks around it |

**Use**

- Set down, it loads the chunk it stands in.
- Right-click opens its map: the land seen from above, chunk by chunk. Click a chunk to load or unload it; *All* and
  *None* do the whole square. Teal frames are this anchor's chunks, grey ones are held by other anchors.
- Loaded chunks run as if a player stood nearby (block entities, redstone, random ticks), but vanilla spawns mobs only
  around players, so none spawn there. Several anchors may share a chunk; it stays loaded while any of them holds it.
- Only the owner (or an operator) changes the map; others see it.
- A name given to it in an anvil goes with it and shows in the Overview Scroll.
- ![The map of a Grand Chunk Anchor](docs/chunk-map.png)

## AFK Anchor

A block with your statue on top. The game takes the statue for you.

> *"Stand still. Look busy."*

**Crafting** – amethyst, a clock, ender pearls, an armor stand and obsidian:

```
A C A      A = amethyst shard, C = clock
E S E      E = ender pearl, S = armor stand
O O O      O = obsidian
```

**Use**

- Set down, your statue appears on it, facing you, with your skin and the name "AFK Anchor" (or the name the anchor was
  given in an anvil), which shows when you look at it. It is a player logged in without a client: mobs spawn and despawn around it as around a player, it has its
  own mob cap and chunks load around it. While it is awake, the figure on the anchor's face glints.
- It never moves, cannot be hurt (except by `/kill`, which sends it to sleep) or set on fire, takes no potion or beacon
  effects, monsters ignore it, and it is not in the player list. It does not count when players sleep through the night.
- Right-click the anchor or the statue opens its clock: the statue's name as its title (the pencil beside it renames
  the statue), its skin (*Edit* gives it another player's skin by their name, also on offline servers), its state (a click wakes it or sends it to sleep), and its active time: one
  hour more or less, or the presets 1 h, 8 h, 24 h and ∞. The time counts while the server runs; when it is up the
  statue falls asleep and its owner is told.
- Asleep, the statue sits on its anchor as a mannequin: it loads no chunks and spawns no mobs.
- Statues leave when the server stops and come back when it starts, with their time left.
- ![The clock of an AFK Anchor](docs/afk-anchor.png)

## Overview Scroll

A black scroll that lists every anchor on the server.

> *"Where did I put that thing?"*

**Crafting** – shapeless: paper, an ink sac and an eye of ender.

**Use**

- Right-click opens the list: each anchor's owner as their face (the name shows under the mouse), its name (the one
  it was given, else its block's), its position (green in the Overworld, red in the Nether, purple in the End) and
  what it does (chunks loaded, awake and for how long, asleep). Text cut short shows in full under the mouse.
- *Teleport* puts you beside the anchor, in any dimension.
- *Edit* opens the anchor's map or clock from afar, for its owner (and operators), while you hold the scroll.
- ![The Overview Scroll](docs/scroll.png)

## Server

The book's last chapter shows what this server allows: the limits per player, a new statue's time, and whether the
scroll's Teleport and Edit are on.

## Config

`config/afkanchors.json`, read by the server (clients learn the values on joining, for the book and the screens):

```json
{
  "maxChunkAnchorsPerPlayer": -1,
  "maxAfkAnchorsPerPlayer": -1,
  "defaultActiveHours": 8,
  "statueViewDistance": -1,
  "scrollTeleport": true,
  "scrollEdit": true,
  "scrollShowsAll": true
}
```

- `maxChunkAnchorsPerPlayer`, `maxAfkAnchorsPerPlayer` – how many of each one player may have; 0 or less means no
  limit. Placing one more is refused with a message.
- `defaultActiveHours` – how long a newly placed AFK Anchor keeps its statue awake (0 means forever, at most 720).
- `statueViewDistance` – how far a statue loads chunks, in chunks; -1 uses the server's view distance.
- `scrollTeleport`, `scrollEdit` – switch the scroll's two buttons on or off.
- `scrollShowsAll` – the scroll lists every player's anchors (`true`) or only the reader's own; operators always see
  all.

Statues count as players for the server's `max-players`.

<!-- listing:skip -->
## Building

Java 25, `./gradlew build` → `build/libs/afkanchors-<version>.jar`. Needs
[bcf-guide-book-lib](https://github.com/david-stefan-hermann/bcf-guide-book-lib) in the local Maven repository first:
`./gradlew publishToMavenLocal` in a checkout of it.

- `./gradlew runServer -PselfTest` places anchors, loads and unloads chunks, logs statues in and out (also in the
  Nether), checks spawning range, monsters, the tab list, expiry, the scroll, the recipes and the book's keys, and
  writes `run/afkanchors-selftest/summary.txt`.
- `tools/dev-screenshot.sh` takes screenshots in the dev client (`tools/scenes/` holds the setup commands).
- `python3 tools/make_textures.py [--preview]` draws the textures from vanilla's; `python3 tools/make_resources.py`
  writes the block states, models, loot tables, recipes and tags.
- The guide book's content is in `GuideBook.java` and the language files.
<!-- listing:end -->

## Credits

- The statue's fake connection follows [Carpet](https://github.com/gnembon/fabric-carpet)'s fake players (gnembon,
  MIT).

## License

MIT, see [LICENSE](LICENSE). By BaconCakeFactory.
