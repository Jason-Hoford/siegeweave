# CLAUDE.md

Guidance for working in this repository. `README.md` has the commands, launch extras and controls.

## Modules

| Module | Holds | May depend on |
|---|---|---|
| `sim` | the rules, 30 ticks a second | nothing (tests may use `content`) |
| `content` | JSON catalogs and missions, and their loader | `sim` |
| `ai` | `Commander`, the rule-based rival and stand-in player | `sim` |
| `net` | lockstep session, messages, link, transports | `sim` |
| `render` | libGDX battlefield, camera, pilot, effects, sounds | `sim` |
| `ui-rc` | RemoteCompose documents and the bridge to them | `sim`, `render` |
| `app` | activity, screen flow, Bluetooth and TCP | all |
| `headless` | bot matches on the desktop, for balance | `sim`, `content`, `ai` |

## Rules

- `sim` is integer-only and deterministic: no floats, clocks, hash-ordered collections or outside randomness.
  `checkModuleRules` (part of `check`) enforces it. The same setup and commands must give the same state hash.
- Only commands cross the link. Nothing may change the simulation except a command through the `CommandFeed`.
  The rival thinks on the host only and its orders travel like a player's.
- Seats: 0 host or solo, 1 joiner, 2 rival. Teams: 0 allies, 1 rivals.
- RemoteCompose text is fixed when a document is compiled; only named floats change at run time. Labels come from
  the content JSON. A new variable goes in both `build-docs.mjs` and `MatchVariables`.
- The player does not redraw when a host value changes: call `invalidate()`.
- Cores, ships and minerals are live documents (`CharacterLayer`). Structures and units are documents too, drawn once
  at start-up into a sprite sheet (`SpriteBaker`), because there can be a thousand.
- Panels, cores and minerals are drawn through hardware layers (`RcPanel`, `CharacterLayer`). Without them every
  document is drawn again on every frame, which made the battlefield miss frames.
- `assets/rc` is built from the SVGs and checked in; run `build_art.py` after changing art.
- Run `./gradlew format` before `./gradlew build`; warnings are errors.

## Where the game differs from the plan

- Networking is deterministic lockstep (as in Red Signal), not host snapshots. Snapshots are used only to rejoin and
  to repair a desync.
- Surges also speed up fabricators, and after 15 minutes both cores start to fail, so every match ends.
- Missions can scale the rival's income (`rival.income`), which eases missions 1, 2 and 4.

## Emulator notes

The AVD `Medium_Phone_API_36.0` has one core; two at once hang. Start each with
`-read-only -no-snapshot -gpu host -cores 4 -memory 4096` and its own `-port`. For co-op, run
`adb -s emulator-5554 forward tcp:27183 tcp:27183` and join `10.0.2.2`. Wake the screen before `screencap`.

## Measuring on a phone

Use the release build signed with the debug key; a debug build has longer hitches. Start it with
`am start -f 0x10008000 -n ...`: after an update Android may reopen the app by itself, and a plain start then loses
the extras. The game logs `fps=` and `worstFrameMs=` every 5 seconds under the tag `Siegeweave`.

## Status (2026-12-16)

All seven missions, solo and two-phone co-op are built.

On a Pixel 10 and an unfolded Pixel Fold (the normal use), release build, with a bot playing: mission 1 at 1x and
mission 7 at 4x with up to 215 units hold 120 fps, worst frames after loading 17 ms and 28 ms. The screen stays awake
during play and may sleep when paused. An XREAL X4000 ran at 56-59 fps with frames up to 122 ms before the hardware
layers went in, in a debug build at 4x; it has not been measured since.

On the emulator:

- Solo, driven by touch: menus, stick, build, fabricator card, army panel, pause, GRAB and a paid tow. A bot match ran
  to the results screen. Mission 7 at 4x held 60 fps with few units on the field.
- Co-op over TCP between two emulators, bots on both ships: mission 1 ended on the same tick (13,914) with the same
  state hash and no desyncs, then a rematch started.
- The minified release build (debug key) runs a match.

Not tried: Bluetooth, two people playing by hand, sound, relay bridges by touch,
the touch controls on a real phone, more than about 200 units (the headless runs peak near 1,000), and a whole match played by a person.
Balance comes from bots only: the stand-in wins most Easy matches and few co-op Hard ones; solo Hard varies by mission.
