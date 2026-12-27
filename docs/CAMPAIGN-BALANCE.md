# Campaign balance

The goal is for players to win roughly 80% of Easy games, 70% of Normal games and 60% of Hard games in each mode. These are tuning targets across repeated attempts. The game never selects a winner or changes difficulty during a match.

See the [illustrated campaign guide](CAMPAIGN-GUIDE.md) for opening plans and wave counters.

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

Each allied pilot waits 2–5 seconds to start, checks steering and build range every 7–9 ticks, and makes tactical decisions every 2.5–4 seconds. Each seat draws its own timing once per seed and keeps it across difficulties. Solo commands apply immediately. Co-op queues orders from both allies and the rival for three ticks (100 ms), the normal lockstep delay.

These stand-ins still read the whole battlefield, aim precisely, and can issue multiple orders in one decision. They do not reproduce touch errors, variable network delays, learning, communication or an agreed division of labor. Both allied bots use the same general strategy. They do not follow the guide or actively switch bridges. The results estimate performance for this model. Human win rates require playtests.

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
