#!/usr/bin/env python3
"""Pull Forge match journals and summarize play locally. Python 3.9+, standard library."""
import argparse
import csv
import gzip
import shutil
import subprocess
import sys
from collections import Counter, defaultdict
from pathlib import Path
from statistics import median

REMOTE = "/sdcard/Android/data/io.github.hoford.siegeweave.forge/files/matches"
SEATS = {"0": "P1", "1": "P2", "3": "P3", "2": "AI"}


def pull(serial, directory):
    adb = shutil.which("adb") or str(Path.home() / "Library/Android/sdk/platform-tools/adb")
    command = [adb, "-s", serial]
    directory.mkdir(parents=True, exist_ok=True)
    names = subprocess.check_output(command + ["shell", "ls", "-1", REMOTE], text=True)
    for name in names.splitlines():
        if not (name.startswith("match-") and name.endswith(".sw.gz") and Path(name).name == name):
            continue
        # Replace earlier checkpoints only after a successful copy.
        target = directory / name
        temp = target.with_suffix(".part")
        subprocess.run(command + ["pull", REMOTE + "/" + name, str(temp)], check=True,
                       stdout=sys.stderr)
        read(temp)
        temp.replace(target)


def read(path):
    with gzip.open(path, "rt", encoding="utf8") as stream:
        rows = [line.rstrip("\n").split("\t") for line in stream]
    meta = rows[0]
    if len(meta) != 10 or meta[0] != "SW1" or rows[-1][0] != "end":
        raise ValueError("missing header or footer")
    _, version, content, seed, mission, difficulty, players, mode, hz, rival = meta
    hz = int(hz)
    total, result = int(rows[-1][1]), rows[-1][2]
    if hz <= 0 or result not in ("ALLIES_WON", "RIVALS_WON", "DRAW", "RUNNING"):
        raise ValueError("bad match metadata")
    units, buildings = rows[1][1:], rows[2][1:]
    seats = [["0"], ["0", "1"], ["0", "1", "3"]][int(players)-1] + ["2"]
    pilots = {s: Counter() for s in seats}
    sides = [dict(build=[], waves=[], power=[], sent=Counter(), hit=Counter(), contact=[],
                  ore=0, upgrades=0, defense=0, factories=0, walls=0, rejections=0) for _ in range(2)]
    for row in rows[3:-1]:
        tag, tick, who = row[:3]
        t = int(tick)/hz
        if tag == "state":
            sides[int(who)]["stats"] = list(map(int, row[3:]))
        elif tag == "hit":
            side = sides[int(who)]
            side["hit"][units[int(row[3])]] += 1
            side["contact"].append(t)
        elif tag in ("cmd", "ore", "down"):
            pilot = pilots[who]
            side = sides[int(who == "2")]
            if tag == "ore":
                pilot["ore"] += 1
                side["ore"] += 1
            elif tag == "down":
                pilot["down"] += 1
            elif row[3] != "ok":
                side["rejections"] += 1
            else:
                action = row[4]
                pilot[action] += 1
                if action == "build":
                    kind = buildings[int(row[5])]
                    side["build"].append((t, kind))
                    if kind == "barrier":
                        side["walls"] += 1
                    elif kind == "fabricator":
                        side["factories"] += 1
                    elif kind != "refinery":
                        side["defense"] += 1
                elif action == "upgrade":
                    side["upgrades"] += 1
                elif action == "wave":
                    counts = [int(n) for n in row[5].split(",")]
                    if len(counts) != len(units):
                        raise ValueError("incompatible roster")
                    side["sent"].update({u:n for u,n in zip(units,counts) if n})
                    side["waves"].append((t, sum(counts)))
                elif action == "power":
                    side["power"].append((t, row[5], who))
    return dict(key=(content, seed, mission, difficulty, players, mode, version),
                name=path.name, version=version, mission=int(mission), rival=rival,
                difficulty=difficulty, players=players, demo=mode != "play",
                duration=total/hz, result=result, pilots=pilots, sides=sides)


def clock(t):
    return f"{int(t)//60}:{int(t)%60:02d}"


def common(counts, limit=4):
    return ", ".join(f"{name} ×{n}" for name,n in counts.most_common(limit)) or "none"


def export_style(selected, path):
    """Observed targets for future personality experiments, one row per team in each game."""
    with path.open("w", newline="", encoding="utf8") as out:
        writer = csv.writer(out)
        writer.writerow(["file", "source", "build", "mission", "difficulty", "pilots", "side",
                         "result", "seconds", "opening", "first_launch_s", "median_wave",
                         "defenses", "factories", "walls", "upgrades", "ore_loads", "air_sent",
                         "total_sent", "arrivals", "overdrive", "shield", "gravity", "emp",
                         "powers_after_core_hit", "defenses_after_core_hit"])
        for game in selected:
            for idx, s in enumerate(game["sides"]):
                contact = game["sides"][1-idx]["contact"]

                def under_attack(t):
                    return any(0 < t-hit <= 12 for hit in contact)

                waves = s["waves"]
                powers = Counter(k for _, k, _ in s["power"])
                writer.writerow([
                    game["name"], "demo" if game["demo"] else "play", game["version"],
                    game["mission"], game["difficulty"], game["players"], ("players", "rival")[idx],
                    game["result"], round(game["duration"], 2),
                    " ".join(b for _, b in s["build"][:3]), round(waves[0][0], 2) if waves else "",
                    median(n for _, n in waves) if waves else "", s["defense"], s["factories"],
                    s["walls"], s["upgrades"], s["ore"], s["sent"]["wisp"] + s["sent"]["ember"],
                    sum(s["sent"].values()), sum(s["hit"].values()),
                    *(powers[k] for k in ("OVERDRIVE", "SHIELD", "GRAVITY", "EMP")),
                    sum(under_attack(t) for t, _, _ in s["power"]),
                    sum(under_attack(t) for t, b in s["build"] if b not in ("refinery", "fabricator")),
                ])


def summarize(games, demo=False, profile=None):
    selected = [g for g in games if g["demo"] == demo and g["result"] != "RUNNING"]
    if profile:
        export_style(selected, profile)
    title = "Bot demonstration" if demo else "Player review"
    print(f"# Siegeweave · {title}\n")
    print(f"{len(selected)} completed matches included. {len(games)-len(selected)} other recordings excluded.\n")
    if not selected:
        return
    groups = defaultdict(list)
    for game in selected:
        groups[game["version"],game["players"],game["difficulty"],game["mission"],game["rival"]].append(game)
    print("## Where the rival held or broke\n")
    print("| Build | Pilots | Difficulty | Mission | Rival | Player wins | AI wins | Draws |")
    print("|---|---:|---|---:|---|---:|---:|---:|")
    for key, group in sorted(groups.items()):
        n = Counter(g["result"] for g in group)
        print("| " + " | ".join(map(str, (*key,n["ALLIES_WON"],n["RIVALS_WON"],n["DRAW"]))) + " |")
    print("\n## Play style and counters\n")
    print("These are observed habits. Mission rosters, team size and difficulty can affect the comparisons.")
    for idx, label in enumerate(["Players", "Rival"]):
        sides = [g["sides"][idx] for g in selected]
        starts = [s["waves"][0][0] for s in sides if s["waves"]]
        sizes = [n for s in sides for _,n in s["waves"]]
        builds = Counter(" → ".join(k for _,k in s["build"][:3]) for s in sides if s["build"])
        fleet = sum((s["sent"] for s in sides), Counter())
        hits = sum((s["hit"] for s in sides), Counter())
        power = Counter(k for s in sides for _,k,_ in s["power"])
        combos = Counter(a[1]+" + "+b[1] for s in sides for a,b in zip(s["power"],s["power"][1:])
                         if a[2] != b[2] and b[0]-a[0] <= 8)
        print(f"\n### {label}\n")
        print(f"- First three purchases by frequency — {common(builds, 3)}")
        print(f"- Powers — {common(power)}. Different pilots within eight seconds — {common(combos)}.")
        print(f"- Deliveries — {sum(s['ore'] for s in sides)}. Upgrades — {sum(s['upgrades'] for s in sides)}.")
        if starts:
            print(f"- Median first launch — {clock(median(starts))} ({len(starts)} with launches). Median wave — {median(sizes):g} troops.")
        print(f"- New defenses, factories and walls — " + " / ".join(str(sum(s[k] for s in sides)) for k in ("defense","factories","walls")))
        # Remote effects and simultaneous attacks make causal attribution unreliable.
        windows = defaultdict(Counter)
        for game, side in zip(selected, sides):
            for t, power_name, _ in side["power"]:
                if t < 10 or t + 10 > game["duration"]:
                    continue
                source = game["sides"][1-idx] if power_name == "GRAVITY" else side
                row = windows[power_name]
                row["uses"] += 1
                row["before"] += any(t-10 <= hit < t for hit in source["contact"])
                row["after"] += any(t <= hit < t+10 for hit in source["contact"])
        if windows:
            print("\n| Power | Uses | Core contact in prior 10s | Core contact in next 10s |")
            print("|---|---:|---:|---:|")
            for name, window in sorted(windows.items()):
                print(f"| {name} | {window['uses']} | {window['before']} | {window['after']} |")
            print("\nGravity tracks incoming attackers. Other powers track this side’s attackers. "
                  "These are overlapping windows with at least one hit. Other factors can also explain a hit.")
        if fleet:
            print("\n| Attacker | Launched | Reached opposing core | Share |")
            print("|---|---:|---:|---:|")
            for unit,total in fleet.most_common():
                print(f"| {unit} | {total} | {hits[unit]} | {hits[unit]/total:.1%} |")
            eligible = [u for u in fleet if fleet[u]>=20]
            if eligible:
                ranked = sorted(eligible,key=lambda u: hits[u]/fleet[u])
                defender = "rival" if not idx else "player"
                print(f"\nCheck {defender} defenses against **{ranked[-1]}** first. It had the highest arrival share among types launched at least 20 times.")
                if len(ranked)>1:
                    print(f"**{ranked[0]}** had the lowest share. Check its support role and how many were still marching at the end.")
    print("\n## Match notes\n")
    for g in selected:
        print(f"### Mission {g['mission']} · {g['rival']} · {g['result']} · {clock(g['duration'])}\n")
        print(f"File `{g['name']}`\n")
        for i,s in enumerate(g["sides"]):
            who = ("Players","Rival")[i]
            breach = clock(s["contact"][0]) if s["contact"] else "none"
            print(f"- {who} first reached the opposing core — {breach}. Flux mined — {s['stats'][9]}. Rejected orders — {s['rejections']}.")
            print("  - Opening — " + (", ".join(f"{clock(t)} {b}" for t,b in s["build"][:5]) or "none"))
            print("  - First waves — " + (", ".join(f"{clock(t)} ×{n}" for t,n in s["waves"][:5]) or "none"))
            print("  - Powers — " + (", ".join(f"{clock(t)} {SEATS[seat]} {k}" for t,k,seat in s["power"]) or "none"))
        for seat,p in g["pilots"].items():
            print(f"- {SEATS[seat]} — {p['build']} builds, {p['ore']} deliveries, {p['wave']} launches, {p['down']} ship losses.")
        print()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("directory", type=Path, nargs="?", default=Path("build/matches/downloads"))
    parser.add_argument("--pull", action="append", default=[], metavar="SERIAL")
    parser.add_argument("--demo", action="store_true", help="Review autoplay alone")
    parser.add_argument("--profile", type=Path, help="Write observed per-team habits as CSV")
    args = parser.parse_args()
    for serial in args.pull:
        pull(serial,args.directory)
    matches = {}
    for file in sorted(args.directory.glob("*.sw.gz")):
        try:
            game = read(file)
        except (ValueError, IndexError, KeyError, EOFError, OSError) as exc:
            print(f"Skipped {file.name} ({exc})", file=sys.stderr)
            continue
        old = matches.get(game["key"])
        if old is None or game["duration"] > old["duration"]:
            matches[game["key"]] = game
    summarize(list(matches.values()), args.demo, args.profile)


if __name__ == "__main__":
    main()
