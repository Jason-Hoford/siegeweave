# Siegeweave

> **Forge playtest** · [Screenshots, build instructions and test notes](FORGE.md)
>
> This branch refreshes the presentation of the Android game. Build `:app:assembleForge` to install
> **Siegeweave Forge** alongside Siegeweave with independent saves. The original rules and campaign are intact.

![Forge running First Outpost on Android](docs/forge/outpost.webp)

A swarm-and-maze strategy game for Android, for one or two players, in the spirit of *Comet Crash*. Fly a ship, tow
minerals to refineries, build towers that bend the enemy's road, let fabricators fill a reserve, then launch the
swarm at the rival's core. Play alone against the rival, or with a friend on a second phone sharing one base.

The design is in [`Siegeweave_Development_Plan.md`](Siegeweave_Development_Plan.md); where the game differs from it
is listed in [`CLAUDE.md`](CLAUDE.md). The engine follows Red Signal's.

## Build and run

You need a JDK (17 or newer), the Android SDK, Node.js and Python 3. `local.properties` holds three paths:
`sdk.dir`, `androidx.repo` (a local Maven repository with the RemoteCompose player) and `rc.tool` (`rc.mjs`, the
RemoteCompose compiler). Red Signal's README says how to make the last two.

    ./gradlew build                      # everything, with tests, lint and format checks
    ./gradlew :app:installDebug          # put it on a phone or emulator

Extras for `adb shell am start -n io.github.hoford.siegeweave/.app.MainActivity`:

| Extra | Does |
|---|---|
| `--ei mission 7` | starts that mission at once |
| `--es difficulty easy` | `easy`, `normal` or `hard` |
| `--ez autoplay true` | a bot plays your ship |
| `--ei speed 4` | 1 to 4, solo only |
| `--ez unlock true` | opens every mission |
| `--es coop host --ei tcp 27183` | debug builds: hosts over TCP instead of Bluetooth |
| `--es coop join --ei tcp 27183 --es tcpHost 10.0.2.2` | debug builds: joins over TCP |

## How to play

- Left thumb: put it down anywhere on the left and fly.
- **GRAB** a mineral when you are over one, fly it to a refinery, and it pays.
- Tap something in the build bar, then tap or drag on the map. Your ship flies over and builds.
- Tap a structure for its card: upgrade, recycle, or choose what a fabricator makes.
- **LAUNCH** opens the reserve: leave units out, then send 25%, 50% or all.
- Drag the right side to look round, pinch to zoom, hold to ping the map for your partner.

Dots show the route each side's swarm will take. You can bend it but never close it.

## Changing things

- Numbers: `content/*.json`. Maps: the `grid` in `content/missions/*.json`.
- Art: SVGs in `assets/art/Siegeweave_SVG_Assets`, then `python3 assets/tools/build_art.py` (and `build_icon.py` for
  the launcher icon). `assets/art/ART_BRIEF.md` says what each file must contain.
- Sounds: `assets/tools/gen_sfx.py`. Panels and menus: `ui-rc/tools/build-docs.mjs`.
- Balance: `./gradlew -q :headless:installDist && headless/build/install/headless/bin/headless --players 2 --seeds 8`
