"""Summarize paired rival wins and audit the switches and match counts. Standard library only."""
import csv
import statistics
import sys
from collections import defaultdict
from pathlib import Path


def read(path, policies, n):
    with path.open() as f:
        rows = list(csv.DictReader(f))
    assert len(rows) == n * policies
    pairs = defaultdict(dict)
    for r in rows:
        case = (r['seed'], r['mission'], r['difficulty'], r['pilots'])
        policy = int(r['policy'])
        assert policy not in pairs[case]
        pairs[case][policy] = int(r['score']) == 1
    assert len(pairs) == n
    assert all(set(x) == set(range(policies)) for x in pairs.values())
    return rows, pairs


def comparison(label, pairs):
    n = len(pairs)
    wins = [sum(x[j] for x in pairs.values()) for j in range(4)]
    print('|', label, '|', n, '|', ' | '.join(f'{w} ({w/n:.1%})' for w in wins), '|')


def audit(label, rows):
    switches = [int(r['minSwitches']) for r in rows]
    changes = [int(r['responses']) for r in rows if label == 'Training' or r['policy'] == '3']
    print(label, 'games', len(rows), 'min switches', min(switches),
          'games below two switches', sum(n < 2 for n in switches),
          'mean response changes', round(statistics.mean(changes), 2),
          'draws/timeouts', sum(r['score'] == '0' for r in rows))


def main(root):
    games = []
    for path in sorted(root.glob('generation-*.csv')):
        games.extend(read(path, 5, 200)[0])
    if games:
        audit('Training', games)
    for label in ('fresh', 'novel'):
        file = root / (label + '.csv')
        if not file.exists():
            continue
        rows, pairs = read(file, 4, 567)
        audit(label, rows)
        comparison(label, pairs)
        for idx in [2, 3]:
            for k in sorted({case[idx] for case in pairs}):
                comparison(k, {case: x for case, x in pairs.items() if case[idx] == k})
        for j in range(3):
            gains = sum(x[3] and not x[j] for x in pairs.values())
            losses = sum(x[j] and not x[3] for x in pairs.values())
            # Balanced design, 27 paired cases per map. Approximate t interval across 21 map means.
            maps = defaultdict(list)
            for case, x in pairs.items():
                maps[case[1]].append(x[3] - x[j])
            assert len(maps) == 21 and all(len(v) == 27 for v in maps.values())
            delta = [statistics.mean(v) for v in maps.values()]
            margin = 2.086 * statistics.stdev(delta) / len(maps)**0.5
            print('vs', j, 'gains', gains, 'losses', losses,
                  'delta %.1f +/- %.1f pp' % (100*statistics.mean(delta), 100*margin))


if __name__ == '__main__':
    main(Path(sys.argv[1]))
