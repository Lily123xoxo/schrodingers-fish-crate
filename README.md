# Schrödinger's Fish Crate

A RuneLite plugin that shows how many raw fish are left inside a fish crate in your inventory, and some other nice stuff, like labelling your fish crates with what fish is actually inside them.

## What it does

- A full crate shows `10` (green by default). A setting can hide that.
- A partly emptied crate shows the fish left, `1` to `9` (white by default), as long as the plugin watched
  every fish come out.
- A partly emptied crate the plugin has not watched the whole time shows `?` (yellow by default). That
  includes any crate that has left the inventory (for example via a bank).
- Hovering a crate shows a tooltip (`Raw bluefin: 4 / 10`) coloured by state.
- Short colour-coded fish labels (`Kri`, `Had`, `Yel`, `Hal`, `Blu`, `Mar`) can be shown on crates in your
  inventory, bank, and cargo hold so different fish types are easy to tell apart at a glance.
- The number is drawn on unstacked crates in the inventory, including the inventory shown beside an open bank
  or cargo hold.
- All six deep-sea fish are covered: giant krill, haddock, yellowfin, halibut, bluefin and marlin.

The game does not tell the client how many fish a crate holds, so the plugin reads the game's chat line
("You empty the crate and receive 6 raw bluefin.") and keeps its own count per account.

## Settings

- **Show number on full fish crates** — toggle `'10'` on full crates.
- **Show tooltips** — toggle hover tooltips showing the fish type and remaining count.
- **Show fish labels** — toggle short colour-coded fish labels (`Kri`, `Had`, `Yel`, `Hal`, `Blu`, `Mar`) in inventory, bank, and cargo hold.
- **Number position** — Top left, Top right, Bottom left, or Bottom right.
- **Fish label position** — Top left, Top right, Bottom left, or Bottom right.
- **Font** — Small, Regular, or Bold.
- **Number style** — Shadow or Outline.
- **Colours** — separate colour pickers for **Full crates** (`10`), **Partial crates** (`1–9`), and **Unknown crates** (`?`).

## When a crate turns to "?"

The plugin would sooner show "?" than a wrong number. A crate's number is dropped when:

- the crate leaves the inventory;
- fish come out of a crate and the plugin cannot prove which one (for example, clicking two partial crates of
  the same fish in the same tick when neither empties completely);
- two identical partial crates move in the same tick;
- the game's chat line is one the plugin cannot read.

## Known limits

- Swapping two partly emptied crates of the same fish with each other in the inventory leaves their numbers on
  the wrong crates.
- Fish taken out on mobile, in another client, or with the plugin switched off are not counted.

## Building

Needs Java 11.

```
./gradlew build   # compile and run the tests
./gradlew run     # start a development copy of RuneLite with the plugin loaded
```

To log in to the development client with a Jagex account, see
[Using Jagex Accounts](https://github.com/runelite/runelite/wiki/Using-Jagex-Accounts).

## AI usage

All Java code and unit tests in this plugin were written with AI coding assistants (Claude Code and Google
Antigravity), directed and manually tested in game by the author. See [DEVELOPMENT.md](DEVELOPMENT.md) for
the full breakdown of who did what.
