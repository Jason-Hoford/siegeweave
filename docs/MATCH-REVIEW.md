# Forge match review

Forge 5.4 automatically records solo and hosted matches, including all participating seats. For a two- or three-pilot session, only the host needs to reconnect for review. Tell the other players that the host records gameplay. No recording is uploaded automatically. Previous versions saved campaign progress only.

Files live under `/sdcard/Android/data/io.github.hoford.siegeweave.forge/files/matches/`. Copy them before uninstalling or clearing data. A checkpoint replaces the same file after tick one, every 30 simulated seconds, on app pause, on leaving and at match end. A sudden stop can lose the latest unsaved actions. Storage errors are logged and the game can continue. The timestamp and random suffix distinguish filenames. Files remain until removed or the app data is cleared.

## Collect over USB

Use the Android SDK and Python 3.9 or newer on the Mac. Connect the solo or host device and accept the USB debugging prompt. Run from the project directory, substituting the serial from the first command. Repeat `--pull SERIAL` for additional hosts. The default destination is `build/matches/downloads`. Choose a directory outside the build tree for a lasting archive.

```sh
~/Library/Android/sdk/platform-tools/adb devices -l
mkdir -p ~/SiegeweaveMatches
python3 tools/match_review.py ~/SiegeweaveMatches --pull SERIAL --profile ~/SiegeweaveMatches/play.csv > ~/SiegeweaveMatches/review.md
```

Run again without `--pull SERIAL` for offline review. The tool refreshes the desktop copy while keeping device files. It groups duplicate recordings by version, campaign hash, seed, mission, difficulty, team size and play mode, keeping the longest. A host launched in autoplay is classed as a demo. Use `--demo` to examine those separately. A guest using autoplay under a human host cannot be distinguished from a human guest. Use all-human rooms for personality research. Unfinished matches remain replayable and stay out of the profile.

## Interpret the report

The report includes wins, losses and draws per matchup, build openings, waves, delivery counts, power sequences and unit arrival rates. For example, compare how often Embers reach the core before choosing a commander who builds early anti-air. Arrival rates can penalize support units and troops still marching at the end. Gravity windows measure attacks on the casting team. Other power windows measure attacks by the casting team. Each count covers activations with a full ten seconds available on each side. Simultaneous powers and the decision to activate near the core affect the results.

The CSV pairs each side's behavior with the same game and outcome. It records the first three purchases, first launch time, typical wave size, defenses, factories, walls, upgrades, deliveries, air units, powers and reactions within 12 seconds of an incoming core hit. The last column includes walls as defenses. Pilot labels identify seats within a match only. P1 is host, P2 and P3 are guests. Compare repeated games with the same map, difficulty and team size before turning patterns into commander weights. Keep later sessions aside to test new strategies against unfamiliar play. The report does not train or modify the live AI.

## Verify a game

```sh
./gradlew --offline :headless:installDist
headless/build/install/headless/bin/headless --replay PATH_TO_FILE.sw.gz
```

The replay engine runs the saved orders without invoking any bots. It checks the campaign hash before starting and verifies tick count, outcome and final simulation hash. Keep matching rules and content for exact replay. To create a separate test example, use a fresh output path.

```sh
headless/build/install/headless/bin/headless --mission 21 --players 2 --difficulty normal --first-seed 39 --seeds 1 --paced --record example.sw.gz
```

## Format

Each `.sw.gz` file is a gzip-compressed UTF-8 table. Inspect with `gzip -dc FILE.sw.gz`. The SW1 header stores build, content hash, seed, mission, difficulty, players, mode, ticks per second and rival name. Unit and structure rows give the catalog order. Each cmd row stores the simulation tick, seat (0 host, 1 guest, 2 rival, 3 third pilot), acceptance or rejection, command and arguments. Wave counts follow the unit catalog. Applied orders include steering, building, recycling, upgrading, tethering, production, deployments, bridge switches and powers. Events identify core hits, buildings gained and lost, ship losses and ore deliveries. State rows every 15 seconds and at completion store tick, team, core health in thousandths, wallet, active troops, reserves, builds, structures lost, launches in units, kills, ore delivered, Flux mined and ships lost. The footer stores tick count, outcome and state hash. Recordings contain gameplay orders and events only. They omit screen captures, audio, device names, player names, network addresses, chat and planning sketches.
