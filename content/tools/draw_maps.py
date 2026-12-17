#!/usr/bin/env python3
"""First drafts of the mission files: terrain as blobs and bars, mirrored half a turn for fairness.

    python3 content/tools/draw_maps.py          # only missions that have no file yet
    python3 content/tools/draw_maps.py --force  # all of them, over any edits by hand

The JSON files are the source of truth once written; edit the grids there.
"""
import json
import math
import os
import random
import sys

OUT = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), 'missions')


class Map:
    def __init__(self, w, h, seed, mirror=True):
        self.w, self.h, self.mirror = w, h, mirror
        self.g = [['.'] * w for _ in range(h)]
        self.r = random.Random(seed)

    def put(self, x, y, c, only=None):
        for px, py, pc in ((x, y, c), (self.w - 1 - x, self.h - 1 - y, c)):
            if 0 <= px < self.w and 0 <= py < self.h and (only is None or self.g[py][px] in only):
                self.g[py][px] = pc
            if not self.mirror:
                break

    def blob(self, cx, cy, rx, ry, c='#'):
        """An ellipse with a ragged edge."""
        a, b = self.r.random() * 6.3, self.r.random() * 6.3
        for y in range(self.h):
            for x in range(self.w):
                dx, dy = (x - cx) / rx, (y - cy) / ry
                t = math.atan2(dy, dx)
                edge = 1 + 0.16 * math.sin(3 * t + a) + 0.1 * math.sin(5 * t + b)
                if dx * dx + dy * dy <= edge * edge:
                    self.put(x, y, c, '.')

    def bar(self, x0, y0, x1, y1, c='#'):
        for y in range(y0, y1 + 1):
            for x in range(x0, x1 + 1):
                self.put(x, y, c)

    def rim(self):
        """A ragged cliff round the edge."""
        for x in range(self.w):
            d = 1 + (self.r.random() < 0.35)
            for y in range(d):
                self.put(x, y, '#', '.')
        for y in range(self.h):
            d = 1 + (self.r.random() < 0.35)
            for x in range(d):
                self.put(x, y, '#', '.')

    def core(self, x, y):
        """Allied core with its top left at x, y and clear road round it; the rival's is opposite."""
        for j in range(-1, 3):
            for i in range(-1, 3):
                self.g[y + j][x + i] = '-'
                self.g[self.h - 1 - y - j][self.w - 1 - x - i] = '-'
        for j in (0, 1):
            for i in (0, 1):
                self.g[y + j][x + i] = 'A'
                self.g[self.h - 1 - y - j][self.w - 1 - x - i] = 'B'

    def ore(self, *spots, c='*'):
        for x, y in spots:
            self.put(x, y, c)

    def rows(self):
        return [''.join(r) for r in self.g]


def mission(number, name, briefing, m, structures, units, rival, ore, start=(), flux=None):
    d = dict(number=number, name=name, briefing=briefing, structures=structures, units=units,
             ore=ore, rival=rival)
    if flux:
        d['startingFlux'] = flux
    if start:
        d['start'] = list(start)
    d['grid'] = m.rows()
    return d


ALL = ['barrier', 'sentinel', 'scatter', 'lance', 'drag_field', 'interceptor', 'fabricator', 'refinery']


def one():
    m = Map(36, 22, 1)
    m.core(4, 10)
    m.rim()
    m.blob(13, 5, 2.6, 3.2)
    m.blob(17, 15, 2.2, 2.4)
    m.ore((8, 5), (9, 16), (16, 8))
    return mission(1, 'First Outpost',
                   ['Fly to a mineral, tap GRAB and tow it to your refinery for Flux.',
                    'Put Sentinels beside the road, then fill a reserve and launch it.'],
                   m, ['sentinel', 'fabricator', 'refinery'], ['skimmer'],
                   dict(name='Caretaker', economy=0.8, defense=0.7, attack=0.8), dict(every=9, cap=4),
                   start=[dict(type='refinery', team='ally', x=8, y=12),
                          dict(type='refinery', team='rival', x=27, y=9)])


def two():
    m = Map(42, 26, 2)
    m.core(4, 4)
    m.rim()
    m.bar(13, 1, 14, 15)
    m.blob(8, 19, 2.4, 1.8)
    m.blob(20, 20, 1.8, 1.6)
    m.ore((4, 12), (10, 9), (10, 22), (18, 5), (20, 11))
    return mission(2, 'The Bend',
                   ['Every structure is also a wall. Line them up and the swarm has to walk round.',
                    'A longer walk is more time under fire. Drag Fields stretch it further.'],
                   m, ['barrier', 'sentinel', 'drag_field', 'fabricator', 'refinery'], ['skimmer'],
                   dict(name='Architect', economy=1, defense=1.2, attack=0.8), dict(every=9, cap=5))


def three():
    m = Map(48, 30, 3)
    m.core(4, 14)
    m.rim()
    m.blob(14, 8, 2.4, 3.6)
    m.blob(14, 22, 2.6, 3)
    m.blob(23, 14, 1.8, 3.4)
    m.ore((6, 6), (7, 24), (12, 15), (20, 4), (20, 25), (19, 19))
    return mission(3, 'Counterstrike',
                   ['Bulwarks soak up fire for the Skimmers behind them.',
                    'Breakers smash straight through walls. Time your launch: the reserve is everything.'],
                   m, ['barrier', 'sentinel', 'scatter', 'drag_field', 'fabricator', 'refinery'],
                   ['skimmer', 'bulwark', 'breaker'],
                   dict(name='Raider', economy=1, defense=0.9, attack=1.2), dict(every=8, cap=6))


def four():
    m = Map(48, 30, 4)
    m.core(4, 5)
    m.rim()
    m.bar(16, 1, 17, 11)
    m.bar(10, 18, 18, 19)
    m.blob(24, 17, 2.2, 1.6)
    m.ore((5, 14), (11, 4), (6, 23), (13, 12), (21, 6), (20, 24), (22, 12))
    return mission(4, 'Crosswind',
                   ['Wisps fly straight over your maze. Only Interceptors, and Sentinels at level 3, can hit them.',
                    'A rival with no Interceptors is open from above.'],
                   m, [s for s in ALL if s != 'lance'], ['skimmer', 'bulwark', 'breaker', 'wisp'],
                   dict(name='Swarm', economy=1, defense=0.9, attack=1.1), dict(every=8, cap=6))


def five():
    m = Map(48, 30, 5)
    m.core(4, 14)
    m.rim()
    m.bar(17, 5, 18, 12)
    m.bar(17, 18, 18, 25)
    m.blob(10, 7, 2, 1.8)
    m.blob(10, 23, 2, 1.8)
    m.ore((6, 5), (6, 25), (13, 15))
    m.ore((23, 5), (21, 15), (23, 22), c='+')
    return mission(5, 'The Divide',
                   ['Rich minerals fall on the middle ground and pay double.',
                    'Put a refinery near them, and guns near that. Lances stop heavy armour; Disruptors jam guns.'],
                   m, ALL, ['skimmer', 'bulwark', 'breaker', 'wisp', 'disruptor'],
                   dict(name='Industrialist', economy=1.3, defense=1, attack=1), dict(every=7, cap=7))


def six():
    m = Map(48, 30, 6)
    m.core(4, 14)
    m.rim()
    # A chasm down the middle with two crossings; only one pair is up at a time.
    m.bar(22, 0, 25, 29, '=')
    for y in (6, 7, 8):
        for x in range(22, 26):
            m.g[y][x] = '1'
            m.g[29 - y][x] = '2'
    m.put(19, 14, 'R')
    m.blob(13, 8, 2, 2.4)
    m.blob(13, 21, 2, 2.4)
    m.ore((6, 5), (6, 25), (11, 14), (19, 4), (19, 25))
    return mission(6, 'Relay Junction',
                   ['Only one bridge is up at a time. Fly over a relay and tap SWITCH to swap them.',
                    'The swarm turns to the other crossing at once, and so does the rival\'s.'],
                   m, ALL, ['skimmer', 'bulwark', 'breaker', 'wisp', 'disruptor', 'aegis'],
                   dict(name='Tactician', economy=1, defense=1.1, attack=1.1), dict(every=8, cap=6))


def seven():
    m = Map(48, 30, 7)
    m.core(4, 24)
    m.rim()
    m.blob(13, 20, 2.6, 2.2)
    m.blob(8, 12, 2.2, 1.8)
    m.blob(20, 8, 2.2, 2.6)
    m.blob(23, 18, 1.6, 2.2)
    m.ore((5, 18), (14, 26), (4, 6), (14, 13), (19, 15))
    m.ore((21, 24), c='+')
    start = [dict(type='refinery', team='rival', x=38, y=5), dict(type='fabricator', team='rival', x=42, y=9),
             dict(type='fabricator', team='rival', x=37, y=2), dict(type='sentinel', team='rival', x=38, y=8),
             dict(type='sentinel', team='rival', x=36, y=6),
             dict(type='refinery', team='ally', x=8, y=23), dict(type='fabricator', team='ally', x=5, y=20)]
    return mission(7, 'Twin Foundries',
                   ['The rival starts with two foundries running. You start with Flux in hand.',
                    'It learns what your guns are weak to. Mix your defences and do not let it settle.'],
                   m, ALL, ['skimmer', 'bulwark', 'breaker', 'wisp', 'disruptor', 'aegis'],
                   dict(name='Foundry', economy=1.1, defense=1.1, attack=1.2), dict(every=7, cap=7), start, flux=420)


def dump(d):
    """JSON with short arrays on one line and one grid row a line."""
    out = []
    for k, v in d.items():
        if k in ('grid', 'briefing'):
            body = ',\n'.join('    ' + json.dumps(r) for r in v)
            out.append(f'  "{k}": [\n{body}\n  ]')
        elif k == 'start':
            body = ',\n'.join('    ' + json.dumps(r) for r in v)
            out.append(f'  "{k}": [\n{body}\n  ]')
        else:
            out.append(f'  "{k}": {json.dumps(v)}')
    return '{\n' + ',\n'.join(out) + '\n}\n'


os.makedirs(OUT, exist_ok=True)
for make in (one, two, three, four, five, six, seven):
    d = make()
    path = os.path.join(OUT, f'mission_{d["number"]:02d}.json')
    if os.path.exists(path) and '--force' not in sys.argv:
        continue
    with open(path, 'w') as f:
        f.write(dump(d))
    print(path)
    if '-v' in sys.argv:
        print('\n'.join(d['grid']))
