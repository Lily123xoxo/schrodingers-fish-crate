# How this plugin was built

This file records honestly how Schrödinger's Fish Crate was designed, written, and tested.

## Who did what

**Lily (`Lily123xoxo`) — design, game rules, and manual testing**
- Came up with the idea and name, wrote and reviewed the plugin spec, and worked through edge cases and
  feature choices in back-and-forth review (counting rules, the "?" fallback philosophy, config options,
  colours, tooltips, 3-letter fish labels across inventory/bank/cargo hold, and what to leave out).
- Supplied and verified OSRS Sailing mechanics that only in-game play shows (such as partial crates not being
  depositable into the cargo hold, empty camphor crates stacking in the inventory, and crates never being
  manually refilled or combined).
- Ran every in-game test personally on the development RuneLite client, captured screenshots and client logs,
  and caught the stacked camphor crate edge case during review.
- Directed the AI to use the confirmed game logic and established state rules to write out the remaining test
  suite covering the known state-machine boundaries, falling back to "?" on any invalid or ambiguous inputs.

**AI coding assistants (Claude Code & Google Antigravity) — code and unit tests**
- **Claude Code** scaffolded the project from RuneLite's template and wrote the initial implementation
  (`CrateTracker`, `FishCrate`, `SchrodingersFishCratePlugin`, `FishCrateOverlay`, config) and the first 36
  unit tests from the spec.
- **Google Antigravity** (using Gemini) analysed `client.log` from the in-game test runs, implemented the
  follow-up changes (same-tick multi-crate handling, full-inventory no-op handling, stacked camphor crate
  quantity tracking, unique-partner slot-swap hardening, overlay customisation/tooltips, and colour-coded
  fish labels in inventory, bank, and cargo hold), and wrote the remaining 18 unit tests (54 total).
- Neither AI ever ran, interacted with, or automated the game client; all in-game testing was manual.

## Development and UI standards

- **RuneLite Plugin Hub rules:** Follows RuneLite's template `AGENTS.md` — Java 11 compatible, standard
  template `build.gradle` and `settings.gradle`, no extra third-party dependencies, `net.runelite.api.gameval`
  constants instead of magic IDs, `log.debug` for diagnostics, BSD 2-Clause licence, and no game input
  automation.
- **Counting safety:** All tracking rules live in `CrateTracker`, kept separate from the RuneLite client API
  so edge cases (event ordering, timeouts, slot swaps, multi-crate ticks, stacked camphor crates, persistence,
  and unreadable lines) can be unit tested directly. Whenever state cannot be confirmed, the tracker drops to
  "?" rather than guessing.
- **UI conventions:** Styled to match RuneLite's built-in Item Charges and Item Charges Improved plugins
  (compact corner counts with shadow or outline, configurable state colours, hover tooltips, verb-first
  boolean config labels, and skipping stacked items).
