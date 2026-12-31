# Adaptive commander experiment 1

The headless simulator trained a rival for Forge 5.3 content `3be87c4d90d2`. The phone game still uses the original commander. The aim is to recognize a change in tactics while preserving Easy, Normal and Hard. All comparisons use the same existing timing, powers, income and combat rules for each scenario.

## Results

Each entry counts rival wins. All policies faced identical seeds, mission, difficulty, team size and opponent schedule within each row.

| Scenario | Cases | Original | Fixed opening | Adaptive |
|---|---:|---:|---:|---:|
| Fresh seeds across nine opponent styles | 378 | 85 (22.5%) | 115 (30.4%) | 146 (38.6%) |
| Subset scheduled to change once | 168 | 35 (20.8%) | 50 (29.8%) | 66 (39.3%) |
| New combinations with two changes | 189 | 55 (29.1%) | 62 (32.8%) | 60 (31.7%) |

The first comparison includes 95 cases where the adaptive rival alone beat the original's result and 34 where the reverse happened, counting draws as non-wins. Fixed opening means the trained opening weights used for the entire game. A separately optimized static policy could be stronger. With three allied pilots the fixed and adaptive versions both won 41 of 126 fresh cases. Against two changes the adaptive version gained 29 wins and lost 31 relative to fixed opening. This experiment gives little evidence of an advantage in that setting.

| Fresh seeds | Easy | Normal | Hard |
|---|---:|---:|---:|
| Original rival wins out of 126 | 24 | 27 | 34 |
| Adaptive rival wins out of 126 | 37 | 50 | 59 |

These mixed-style bots differ from the campaign calibration bots. Recalibrate against the standard campaign suite before rollout. Human win rates remain unknown.

## Decisions and training

The rival reevaluates on each normal decision tick. It prioritizes pressure if four enemy units are active, its core took damage recently, or opposing factory tiers exceed defensive gun tiers by two. A wave or hit keeps that response active for 12 seconds. Otherwise, three or more enemy gun tiers totaling at least twice the factory tiers trigger the fortified response. It falls back to opening weights when neither condition applies. It uses battlefield observations without reading opponent plans, wallets or reserves. Memory resets each match.

[Selected weights](playbook.csv) are percentages of existing preferences. Wave controls the strength threshold for deployment, walls the wall limit relative to guns, and air the production preference for flying units. Mission availability still applies.

| Response | Guns | Factories | Wave | Walls | Air |
|---|---:|---:|---:|---:|---:|
| Opening | 67 | 140 | 35 | 36 | 77 |
| Pressure | 102 | 134 | 139 | 156 | 130 |
| Fortified | 49 | 158 | 160 | 125 | 152 |

Six rounds each compare six candidates on the same 63 games, spanning 21 maps and three difficulties. Pilot counts rotate across rounds. The highest wins minus losses survives, with ties favoring the earlier candidate. Four challengers mutate the incumbent by up to 45 points per weight, bounded to 35–190. A fifth explores around a rush, bunker and siege template. This trains the response weights offline. The conditions selecting them are hand-written.

The 2,268 training games included standard, rush, bunker, air and siege preferences, plus transitions in both directions between rush and bunker or air and siege at 60–120 seconds. The 1,134 validation games use fresh seeds with those styles. The 567 challenge games rotate through three new sequences at 45 and 90 seconds, with different starting roles in co-op. All challenge matches lasted beyond both switches. Preferences cannot force a tactic when the map lacks its units.

## Reproduce

Run from the repository root. The training log includes each winner and the paired validation CSV. Scores in the CSV are 1 for rival wins, -1 for allied wins and 0 otherwise.

```sh
./gradlew -q :headless:installDist
runner=headless/build/install/headless/bin/headless
"$runner" --train --save headless/build/candidate.csv > headless/build/training.log
"$runner" --challenge --playbook headless/build/candidate.csv
"$runner" --balance --playbook docs/ai/playbook.csv --seeds 12 --first-seed 15001
```

[Generation scores](generations.txt) · [Validation games](validation.csv) · [Challenge games](challenge.csv)

For the next experiment, train against role changes and repeated switches. Keep new sequences and seeds aside for evaluation. Compare against a separately trained static policy and count how often tactics actually change. Test decaying enemy composition memory and recent damage per wave as additional inputs. Keep the current phone defaults until repeated-switch and standard campaign checks support a change.
