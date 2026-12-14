# Schrödinger's Fish Crate

A RuneLite plugin that shows how many raw fish are left in each Sailing fish crate in your inventory, as a
number on the crate's icon.

**Status: in development.** The project is set up; the counting is not written yet.

## What it will do

- A full crate shows 10. A setting can hide that.
- A partly emptied crate shows the fish left, 1 to 9, as long as the plugin watched every fish come out.
- A partly emptied crate the plugin has not watched the whole time shows "?". That includes any crate that has
  been in the cargo hold or a bank.
- All six deep-sea fish are covered: giant krill, haddock, yellowfin, halibut, bluefin and marlin.

The game does not tell the client how many fish a crate holds, so the plugin reads the game's chat line
("You empty the crate and receive 6 raw bluefin.") and keeps its own count per account.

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
