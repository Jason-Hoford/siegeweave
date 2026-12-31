# Strategic memory experiment

The simulator trained on Forge 5.3 content `3be87c4d90d2`. Forge 5.4 uses the winning checkpoint as the default campaign rival on Android and in headless games. See the [recalibrated campaign](../../CAMPAIGN-BALANCE.md) for current results. The learned parameters are shared across Easy, Normal and Hard. Each difficulty has its own income and timing settings.

## What changes during play

Each rival owns a 90-second rolling history. At decision time it reads core health, its own cumulative launches, active enemy troop counts and enemy factory and gun tiers. It cannot see the opponent's upcoming commands. It uses the first matching response below. The conditions are programmed, while evolution adjusts the response weights, pressure threshold and short memory duration.

1. Pressure follows two or more active enemies, damage to the home core or two tiers of factory growth in the past 40 seconds. A factory lead of two tiers over guns also counts.
2. Stalled attacks mean at least five launches in the older portion of the 90-second window and no net enemy core damage across the window.
3. A breakthrough means the rival damaged the enemy core in the last 40 seconds without losing home core health.
4. A fortified opponent has at least three gun tiers and twice as many gun tiers as factory tiers.
5. Otherwise use opening weights.

Core damage is a proxy. It cannot distinguish damage from a specific wave or late-game core drain. The AI remembers observations within a match, and does not learn permanently from a person.

[Winner](winner.csv) stores the following five rows in order, followed by 40 seconds and the threshold of 2. The values are percentages of existing tactical targets. A higher wave value waits for a larger reserve. The wall value scales the cap relative to guns. Air scales production preference where the mission permits aircraft.

| Situation | Guns | Factories | Wave | Walls | Air |
|---|---:|---:|---:|---:|---:|
| Opening | 163 | 200 | 124 | 98 | 104 |
| Pressure | 59 | 122 | 200 | 150 | 186 |
| Fortified | 63 | 172 | 98 | 108 | 159 |
| Stalled | 34 | 200 | 172 | 200 | 70 |
| Breakthrough | 31 | 200 | 70 | 73 | 110 |

## Method

Each of 50 generations used 200 new scenarios shared by five candidates. This is 50,000 training games across 10,000 scenarios. The first 189 in each generation cover every mission, difficulty and team size. Eleven repeat combinations with fresh seeds. Four mutations compete with the incumbent by wins minus losses. Ties favor earlier candidates. Wider mutations and regular restarts from the initial weights explore alternatives. Score differences across generations are affected by the sample and should not be read as a learning curve.

Opposing pilots independently change weight sets after 20–35 seconds, then every 25–50 seconds, among six styles. All 50,000 games had at least four changes per pilot. Three games ended in draws. The new rival changed weight sets 4.59 times per training game on average. A weight change affects preferences and need not result in a different command.

The evaluation uses three new seeds per mission, difficulty and pilot count for each of two suites. Each scenario is replayed with all four commanders. The fresh suite uses familiar styles in unseen sequences. The novel suite uses four different weight sets and alternates 16 and 65 second phases after the first switch. The same-weights control discards the history each decision. This also disables responses that depend on past events. The earlier adaptive commander already retains pressure for 12 seconds.

## Held-out rival wins

| Opponents | Cases per rival | Original | Earlier adaptive | New weights without history | New weights with history |
|---|---:|---:|---:|---:|---:|
| Fresh sequences | 567 | 144 (25.4%) | 165 (29.1%) | 271 (47.8%) | 278 (49.0%) |
| Unfamiliar styles and timing | 567 | 122 (21.5%) | 165 (29.1%) | 242 (42.7%) | 270 (47.6%) |
| Combined | 1,134 | 266 (23.5%) | 330 (29.1%) | 513 (45.2%) | 548 (48.3%) |

The main improvement came from weight selection. Memory added 1.2 percentage points on fresh sequences and 4.9 on unfamiliar styles. Approximate 95% intervals across mission means are ±4.3 and ±4.4 points respectively. These are sensitivity checks for differences between maps. The same maps were used for training and evaluation. The experiment does not measure performance against people or new maps.

Against the earlier adaptive rival, 18 maps improved, including Twin Foundries (6 to 37 wins in 54 cases). Prioritize Inside Out (28 to 14), Split Decision (15 to 7) and The Bend (15 to 14) for regression analysis. The memory contribution also varied by difficulty. On Normal the new weights won 184 times without history and 183 with history, while on Easy they won 123 and 147 respectively. The 40-second pressure response can obscure other cues. Test shorter recall on maps with sustained waves and measure the time spent in each state before changing the phone game.

[All checkpoints and raw games](checkpoints.zip) include every candidate, the content identifier and the validation data. Training policy 0 is the incumbent. Policies 1–4 are mutations. In both evaluation files, 0 is the original commander, 1 the earlier adaptive one, 2 the new weights without history and 3 the full model. Scores are +1 for rival wins, −1 for allied wins and zero for a draw or timeout. Responses count weight changes for the new model only.

## Run locally

Run from the repository root. The trainer resumes completed generations in a matching directory. Use a fresh directory after code changes. The directory signature covers content and the earlier playbook, not source revisions.

```sh
./gradlew -q :headless:installDist
runner=headless/build/install/headless/bin/headless
"$runner" --memory-train headless/build/memory50k
python3 docs/ai/memory/summarize.py headless/build/memory50k
"$runner" --memory docs/ai/memory/winner.csv --mission 12 --players 3 --difficulty hard --paced --seeds 1 --detail
```


## Forge 5.3 campaign check before recalibration

These are allied bot wins, so smaller numbers mean a stronger rival. Each cell covers four seeds per map (1200000–1200003), 84 matches per team size. The original and full models used identical scenarios, for 1,512 games in addition to the training and switching suites. This small sample checks whether the original difficulty budgets still fit.

| Pilots | Difficulty | Original | With memory |
|---|---|---:|---:|
| 1 | easy | 74 (88.1%) | 59 (70.2%) |
| 1 | normal | 62 (73.8%) | 42 (50.0%) |
| 1 | hard | 61 (72.6%) | 33 (39.3%) |
| 2 | easy | 71 (84.5%) | 63 (75.0%) |
| 2 | normal | 59 (70.2%) | 49 (58.3%) |
| 2 | hard | 51 (60.7%) | 42 (50.0%) |
| 3 | easy | 73 (86.9%) | 57 (67.9%) |
| 3 | normal | 64 (76.2%) | 44 (52.4%) |
| 3 | hard | 63 (75.0%) | 33 (39.3%) |
