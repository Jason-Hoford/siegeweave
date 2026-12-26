# Siegeweave Forge

**[Download the Android APK (4.9 MB)](https://github.com/Jason-Hoford/siegeweave/releases/download/forge-v0.0.1-2/Siegeweave-Forge.apk)** · [Watch the 20-second comparison](https://github.com/Jason-Hoford/siegeweave/releases/download/forge-v0.0.1-1/Before-and-after.mp4) · [Gameplay at normal speed](https://github.com/Jason-Hoford/siegeweave/releases/download/forge-v0.0.1-1/Real-Time.mp4)

## Play together · build 2

Install the same APK on both phones. Choose **Host Game** on one and **Join Game** on the other. Start with **Wi-Fi** on the same trusted home network. Tap the room with the matching number, compare the six digits and accept on the host. If the list is empty, enter the address shown on the host, including the port.

**No router?** Choose **Bluetooth** on both. Allow nearby devices, let the host be visible and select the host’s phone. The host can renew visibility without leaving the waiting screen.

[Two-phone checklist and troubleshooting](docs/COOP-PLAYTEST.md) · [What changed and how we tested it](docs/COOP-TESTS.md)

<img src="docs/coop/connection.png" width="560" alt="Android connection choices for local Wi-Fi or nearby Bluetooth">

## Install and play solo

This visual fork of [hoford’s Siegeweave](https://github.com/hoford/siegeweave) keeps the original gameplay and animated artwork.
Open the APK on Android 8 or newer, then choose **Siegeweave Forge → Play Solo → First Outpost** in landscape.
This development-signed playtest installs alongside the original with separate progress.

[Release and checksum](https://github.com/Jason-Hoford/siegeweave/releases/tag/forge-v0.0.1-2) · [Screenshots, build instructions and test notes](FORGE.md)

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

## Xbox and PS4 controllers

Pair a Bluetooth Xbox controller or DualShock 4 in Android Settings. In a build from this checkout, move either stick in the menus to reveal the cyan cursor. The linked Forge build 2 APK predates controller support.

Open **Settings → Controller** from the title or pause menu. Select two buttons to swap their actions. Tap the flight or cursor control to invert its vertical axis independently. Changes save automatically. **Reset Defaults** restores normal vertical movement and these assignments.

| Xbox | PS4 | Default action |
| --- | --- | --- |
| Left stick | Left stick | Fly during play |
| Right stick | Right stick | Move the cursor |
| A | Cross | Tap at the cursor, including menus, build buttons and map tiles |
| B | Circle | Back or toggle pause during play |
| X | Square | Grab or drop a mineral |
| Y | Triangle | Open or close the launch panel |
| Menu | Options | Pause or resume |

For building, select a structure and then click a tile. Use touch for drag, pinch and long-press gestures. Android permission prompts and connection dialogs use the phone’s normal controls.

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
