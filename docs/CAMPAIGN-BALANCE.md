# Campaign balance

The goal is for players to win roughly 80% of Easy games, 70% of Normal games and 60% of Hard games in each mode. These are tuning targets across repeated attempts. The game never selects a winner or changes difficulty during a match.

See the [illustrated campaign guide](CAMPAIGN-GUIDE.md) for opening plans and wave counters.

## Forge 5.4 strategic memory

The campaign rival now uses the [trained strategy](ai/memory/README.md) on all three difficulties. It tracks recent play within each match. Difficulty sets income and timing. The opening delays remain 8, 6 and 4 seconds. We tuned rival income separately by team size and adjusted individual missions where the same team size had unusually high or low win rates across difficulties.

Three tuning runs used 7,560 simulations with overlapping seeds from 1400000 through 1400015. The table below uses 4,536 separate verification matches on content `7fa314554729`. Each cell covers 24 fresh seeds on each of the 21 missions. These are paced allied bot wins with powers enabled. Human results may differ.

| Team | Easy | Normal | Hard |
|---|---:|---:|---:|
| Solo | 387/504 (76.8%) | 363/504 (72.0%) | 273/504 (54.2%) |
| Two players | 400/504 (79.4%) | 350/504 (69.4%) | 319/504 (63.3%) |
| Three players | 422/504 (83.7%) | 368/504 (73.0%) | 317/504 (62.9%) |
| Overall | 1209/1512 (80.0%) | 1081/1512 (71.5%) | 909/1512 (60.1%) |

Reproduce the verification run from the repository root with the default rival. Add `--baseline` to run the original commander with the new budgets.

```sh
./gradlew -q :headless:installDist
headless/build/install/headless/bin/headless --balance --first-seed 1600000 --seeds 24
```

[Per-mission wins and power use](ai/memory/forge54-balance.txt)

## Forge 5.3 pilot powers

Each pilot has one charge every 90 seconds. Different powers can work together, while an active power cannot be extended. The rival gets one charge even against three players. Bots choose on their usual decision ticks. They consider enemy formations near home, exposed guns, wounded troops and the size of their marching army. Players can deliberately time combinations that the bots may miss.

| Pilots | Difficulty | Original | Powers only | Tuned | Verification |
|---|---|---:|---:|---:|---:|
| 1 | Easy | 201/252 (79.8%) | 205/252 (81.3%) | 205/252 (81.3%) | 281/336 (83.6%) |
| 1 | Normal | 191/252 (75.8%) | 184/252 (73.0%) | 181/252 (71.8%) | 238/336 (70.8%) |
| 1 | Hard | 172/252 (68.3%) | 165/252 (65.5%) | 149/252 (59.1%) | 191/336 (56.8%) |
| 2 | Easy | 211/252 (83.7%) | 218/252 (86.5%) | 198/252 (78.6%) | 277/336 (82.4%) |
| 2 | Normal | 182/252 (72.2%) | 183/252 (72.6%) | 183/252 (72.6%) | 236/336 (70.2%) |
| 2 | Hard | 150/252 (59.5%) | 158/252 (62.7%) | 158/252 (62.7%) | 217/336 (64.6%) |
| 3 | Easy | 210/252 (83.3%) | 216/252 (85.7%) | 209/252 (82.9%) | 260/336 (77.4%) |
| 3 | Normal | 188/252 (74.6%) | 196/252 (77.8%) | 175/252 (69.4%) | 230/336 (68.5%) |
| 3 | Hard | 138/252 (54.8%) | 144/252 (57.1%) | 144/252 (57.1%) | 201/336 (59.8%) |

The first three columns of results use seeds 8101–8112, 12 games per mission. Original used the working 5.2 budgets with powers absent. Powers only changed the commands available to both sides. The tuned column combines the chosen budgets, reusing unchanged cells. I tested rival budget changes across the campaign and three additional choices for two-player Easy. The chosen multipliers for starting Flux and passive income are 0.94 / 1.05 / 1.16 solo, 1.11 / 1.14 / 1.23 for two pilots and 1.16 / 1.24 / 1.29 for three. Ore payouts and reaction times stayed the same.

Verification used seeds 9301–9316. Two-player Easy initially reached 297/336, so I retuned that budget on the first seeds and reran its 336 verification games. That row influenced tuning. All other verification cells were held out. The comparisons and reruns covered 10,920 games. At 336 games, a rate near 70% has roughly five percentage points of sampling uncertainty either way. Real players may use abilities more or less effectively.

### Verification wins by mission

Each cell counts wins out of 16 attempts. E, N and H stand for Easy, Normal and Hard. The per-map samples are small. Check Black Sun on three-player Normal and The Bend on solo Hard during human playtests.

| Mission | Solo E | N | H | Duo E | N | H | Trio E | N | H |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| 1. First Outpost | 15 | 11 | 8 | 13 | 8 | 8 | 12 | 12 | 11 |
| 2. The Bend | 15 | 10 | 4 | 16 | 11 | 9 | 12 | 7 | 8 |
| 3. Counterstrike | 12 | 11 | 14 | 14 | 9 | 12 | 13 | 11 | 9 |
| 4. Crosswind | 12 | 13 | 12 | 9 | 13 | 11 | 11 | 10 | 13 |
| 5. The Divide | 15 | 13 | 8 | 15 | 13 | 8 | 14 | 12 | 10 |
| 6. Needle Eye | 14 | 11 | 9 | 12 | 11 | 11 | 12 | 10 | 10 |
| 7. Folded Coast | 14 | 13 | 9 | 11 | 13 | 9 | 10 | 13 | 6 |
| 8. Halo Clinic | 12 | 11 | 12 | 15 | 8 | 13 | 11 | 9 | 12 |
| 9. Relay Junction | 14 | 12 | 9 | 12 | 11 | 9 | 11 | 11 | 9 |
| 10. Molten Hour | 14 | 10 | 4 | 15 | 9 | 11 | 13 | 11 | 8 |
| 11. Inside Out | 14 | 9 | 9 | 11 | 8 | 10 | 13 | 5 | 11 |
| 12. Split Decision | 13 | 10 | 7 | 13 | 10 | 11 | 12 | 12 | 10 |
| 13. Lost Satellites | 15 | 15 | 12 | 13 | 15 | 9 | 11 | 16 | 10 |
| 14. Clockwork Reef | 11 | 11 | 11 | 14 | 11 | 10 | 11 | 9 | 9 |
| 15. Ashfall | 15 | 11 | 9 | 14 | 12 | 9 | 16 | 14 | 5 |
| 16. Twin Foundries | 13 | 9 | 8 | 15 | 14 | 11 | 16 | 12 | 9 |
| 17. Twin Vortices | 11 | 12 | 8 | 12 | 14 | 10 | 11 | 13 | 8 |
| 18. Piano Teeth | 13 | 12 | 9 | 15 | 11 | 12 | 14 | 13 | 10 |
| 19. Switchyard | 15 | 11 | 7 | 15 | 14 | 11 | 14 | 14 | 11 |
| 20. Glass Serpent | 11 | 12 | 14 | 13 | 10 | 12 | 15 | 12 | 13 |
| 21. Black Sun | 13 | 11 | 8 | 10 | 11 | 11 | 8 | 4 | 9 |

Run the following after building the headless distribution. Add `--no-powers` to disable both sides’ powers while retaining the current budgets. The simulator reports successful activations by ability and side.

```sh
headless/build/install/headless/bin/headless --balance --seeds 16 --first-seed 9301
```

## Forge 5.2 three-player co-op

All three pilots share one budget. The rival now has a separate three-player multiplier for starting Flux and passive income. Easy uses 1.13, Normal 1.20 and Hard 1.29, multiplied by the mission's `trioIncome` (or `coopIncome` where omitted). Fourteen maps override the two-player value. Solo and two-player budgets are unchanged. All phones in a room need the same content hash.

The baseline includes the three-player Hard commander’s 1.6-second decision interval. Both runs used allied seats 0, 1 and 3, rival seat 2, and a three-tick command delay. Each difficulty covered all 21 missions with equal weight. The tuning sample used seeds 1001–1036. After selecting the budgets, the independent run used seeds 5001–5012. The simulator ran 8,316 matches including alternative budgets. These results measure bot play. Human teams can divide mining, defense and production differently.

| Sample | Easy | Normal | Hard |
|---|---:|---:|---:|
| Original | 674/756 (89.2%) | 573/756 (75.8%) | 471/756 (62.3%) |
| Tuned | 629/756 (83.2%) | 535/756 (70.8%) | 453/756 (59.9%) |
| Independent | 207/252 (82.1%) | 189/252 (75.0%) | 149/252 (59.1%) |

Each cell gives allied wins before → after on the same 36 seeds. The last three columns show wins on 12 fresh seeds.

| Mission | Easy | Normal | Hard | Fresh Easy | Fresh Normal | Fresh Hard |
|---|---:|---:|---:|---:|---:|---:|
| 1. First Outpost | 30 → 30 | 21 → 30 | 15 → 18 | 9 | 8 | 7 |
| 2. The Bend | 35 → 32 | 16 → 23 | 19 → 16 | 9 | 6 | 9 |
| 3. Counterstrike | 29 → 24 | 20 → 28 | 20 → 25 | 7 | 10 | 8 |
| 4. Crosswind | 30 → 29 | 26 → 30 | 18 → 21 | 8 | 11 | 7 |
| 5. The Divide | 34 → 34 | 30 → 26 | 27 → 23 | 12 | 11 | 6 |
| 6. Needle Eye | 32 → 30 | 28 → 27 | 19 → 25 | 12 | 11 | 7 |
| 7. Folded Coast | 32 → 31 | 30 → 25 | 17 → 18 | 10 | 9 | 6 |
| 8. Halo Clinic | 30 → 26 | 29 → 17 | 30 → 22 | 8 | 9 | 10 |
| 9. Relay Junction | 33 → 35 | 28 → 21 | 21 → 26 | 10 | 9 | 7 |
| 10. Molten Hour | 30 → 31 | 23 → 24 | 19 → 18 | 12 | 10 | 7 |
| 11. Inside Out | 31 → 33 | 24 → 28 | 28 → 27 | 8 | 7 | 6 |
| 12. Split Decision | 32 → 27 | 26 → 26 | 21 → 19 | 12 | 10 | 6 |
| 13. Lost Satellites | 32 → 30 | 34 → 22 | 21 → 21 | 8 | 10 | 8 |
| 14. Clockwork Reef | 33 → 25 | 36 → 22 | 30 → 18 | 7 | 8 | 7 |
| 15. Ashfall | 36 → 36 | 32 → 32 | 26 → 22 | 11 | 8 | 5 |
| 16. Twin Foundries | 34 → 28 | 32 → 22 | 25 → 18 | 11 | 7 | 7 |
| 17. Twin Vortices | 31 → 33 | 28 → 29 | 22 → 24 | 11 | 11 | 4 |
| 18. Piano Teeth | 34 → 30 | 25 → 27 | 26 → 22 | 10 | 10 | 7 |
| 19. Switchyard | 35 → 30 | 30 → 31 | 11 → 18 | 11 | 8 | 6 |
| 20. Glass Serpent | 30 → 29 | 24 → 24 | 28 → 27 | 10 | 6 | 11 |
| 21. Black Sun | 31 → 26 | 31 → 21 | 28 → 25 | 11 | 10 | 8 |

No matches timed out. Normal finished five percentage points above target in the independent sample. Prioritize Halo Clinic and Glass Serpent for human playtests. On both maps the bots won more often on Hard than on Normal in both samples. A single game moves a 12-game result by 8.3 percentage points.

To repeat the tuned and independent samples, add `--players 3` to each campaign command below.

## Results for Forge 5.0

Five rounds of parallel simulations covered 15,540 matches while tuning the rule-based commander and map budgets. I ran 4,536 matches across all 21 maps, then another 648 to compare rival budgets on Needle Eye, Inside Out and Lost Satellites. The table uses the games for the chosen settings, so it is a tuning sample. Each cell below covers 36 games with seeds 1001–1036. These seeds overlapped the older seven-map benchmark. Each campaign percentage covers 756 games with equal weight per mission. A draw or timeout counts as a non-win.

| Mission | Solo Easy | Solo Normal | Solo Hard | Co-op Easy | Co-op Normal | Co-op Hard |
|---|---:|---:|---:|---:|---:|---:|
| 1. First Outpost | 97.2% | 94.4% | 58.3% | 58.3% | 69.4% | 61.1% |
| 2. The Bend | 97.2% | 63.9% | 61.1% | 88.9% | 52.8% | 66.7% |
| 3. Counterstrike | 88.9% | 83.3% | 61.1% | 66.7% | 69.4% | 63.9% |
| 4. Crosswind | 86.1% | 77.8% | 66.7% | 86.1% | 52.8% | 63.9% |
| 5. The Divide | 83.3% | 66.7% | 69.4% | 91.7% | 75.0% | 63.9% |
| 6. Needle Eye | 88.9% | 75.0% | 61.1% | 88.9% | 75.0% | 58.3% |
| 7. Folded Coast | 86.1% | 66.7% | 52.8% | 83.3% | 75.0% | 52.8% |
| **First Light** | 89.7% | 75.4% | 61.5% | 80.6% | 67.1% | 61.5% |
| 8. Halo Clinic | 66.7% | 66.7% | 63.9% | 77.8% | 63.9% | 80.6% |
| 9. Relay Junction | 75.0% | 75.0% | 44.4% | 97.2% | 75.0% | 52.8% |
| 10. Molten Hour | 86.1% | 72.2% | 50.0% | 88.9% | 69.4% | 55.6% |
| 11. Inside Out | 80.6% | 75.0% | 63.9% | 86.1% | 69.4% | 72.2% |
| 12. Split Decision | 83.3% | 77.8% | 55.6% | 91.7% | 75.0% | 69.4% |
| 13. Lost Satellites | 86.1% | 75.0% | 55.6% | 83.3% | 86.1% | 55.6% |
| 14. Clockwork Reef | 77.8% | 72.2% | 75.0% | 69.4% | 77.8% | 55.6% |
| **Rift Circuit** | 79.4% | 73.4% | 58.3% | 84.9% | 73.8% | 63.1% |
| 15. Ashfall | 75.0% | 86.1% | 77.8% | 100.0% | 75.0% | 61.1% |
| 16. Twin Foundries | 72.2% | 55.6% | 55.6% | 86.1% | 80.6% | 63.9% |
| 17. Twin Vortices | 72.2% | 58.3% | 80.6% | 80.6% | 77.8% | 75.0% |
| 18. Piano Teeth | 83.3% | 72.2% | 52.8% | 83.3% | 61.1% | 63.9% |
| 19. Switchyard | 91.7% | 63.9% | 61.1% | 94.4% | 91.7% | 41.7% |
| 20. Glass Serpent | 80.6% | 75.0% | 61.1% | 83.3% | 72.2% | 52.8% |
| 21. Black Sun | 86.1% | 55.6% | 77.8% | 80.6% | 63.9% | 69.4% |
| **Ashen Stars** | 80.2% | 66.7% | 66.7% | 86.9% | 74.6% | 61.1% |
| **All missions** | 83.1% | 71.8% | 62.2% | 84.1% | 71.8% | 61.9% |
| **Independent sample** | 86.9% | 75.4% | 62.3% | 87.7% | 75.0% | 64.3% |

The last row uses 1,512 additional games with the finished APK settings, 12 fresh seeds per mission (5001–5012) and 252 matches per column. I left the settings unchanged after this check. Across all tuning and verification rounds the simulator ran 22,236 matches.

For playtesting, check Switchyard on co-op Hard and Relay Junction on solo Hard. Both came in below 50% in the 36-game sample. On Twin Vortices and Black Sun, solo Normal proved tougher than Hard in that sample. Keep track of early losses separately from failed late attacks.

At 36 games per cell, one result changes the rate by 2.8 percentage points. Around 70%, sampling uncertainty alone is roughly 15 points either way at 95% confidence. Changing the rival budget can also change build order, route and troop mix. Individual missions can reverse the difficulty order.

## What changes in the game

| Rival pilot | Easy | Normal | Hard |
|---|---:|---:|---:|
| Wait before issuing orders | 8 s | 6 s | 4 s |
| Time between tactical decisions | 3 s | 2.5 s | 2 s |
| Steering and build checks at 30 ticks/s | 9 ticks | 8 ticks | 7 ticks |

Previously the rival checked steering and building every four ticks. Normal and Hard made tactical decisions every 1.5 and 1.1 seconds. The opening wait gives players time to orient themselves. Existing buildings still work immediately, including both enemy factories on Twin Foundries. The rival now uses the same base attack threshold across difficulties so Easy no longer asks for the smallest first wave. Mission aggression still affects the size of that wave.

Starting Flux and passive income use the difficulty multiplier times the mission multiplier for the selected team size. The game rounds down in thousandths before applying the share. Two pilots share a wallet, but can tow two separate loads. The Divide gives a second hauler access to rich ore, so its co-op multiplier is larger. Identical ore and refinery tiers still pay both teams equally. The commander weighs Darts against slow fields, Menders against dense gun lines and Embers against poor air coverage. It can wait for a cooling crossing if its reserve has room. Both sides use the same unit abilities.

## What the stand-ins measure

Each allied pilot waits 2–5 seconds to start, checks steering and build range every 7–9 ticks, and makes tactical decisions every 2.5–4 seconds. Each seat draws its own timing once per seed and keeps it across difficulties. Solo commands apply immediately. Co-op queues orders from all allies and the rival for three ticks (100 ms), the normal lockstep delay.

These stand-ins still read the whole battlefield, aim precisely, and can issue multiple orders in one decision. They do not reproduce touch errors, variable network delays, learning, communication or an agreed division of labor. All allied bots use the same general strategy. They do not follow the guide or actively switch bridges. The results estimate performance for this model. Human win rates require playtests.

## Run locally

From the project root, build the desktop simulator and run the campaign without an emulator.

```sh
./gradlew -q :headless:installDist
headless/build/install/headless/bin/headless --balance --seeds 36 --first-seed 1001
headless/build/install/headless/bin/headless --balance --seeds 12 --first-seed 5001
```

The runner prints one line per mode and difficulty. The 21 counts follow mission order. Use a different first seed for a new sample. To inspect a particular match, include the seed and request details.

```sh
headless/build/install/headless/bin/headless --paced --mission 3 --difficulty hard --players 2 --first-seed 1001 --seeds 1 --detail
```

For human validation, record the mission, difficulty, team size, control method, experience, attempt number, outcome and first major setback. Count each co-op match once. Compare first attempts separately from retries. A team that consistently loses before building its first defense needs a different adjustment from one that survives but cannot break the rival's defenses.
