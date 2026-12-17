#!/usr/bin/env python3
"""Draws the stand-in art in assets/art/standin/. Real art goes in assets/art/ and always wins over these."""
import math
import os

OUT = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), 'art', 'standin')
INK, LIGHT, MID, DARK, DEEP = '#10151C', '#D9DDE0', '#9AA5AE', '#5F6B76', '#343D47'
TEAM, TEAM2, FLUX, RICH, HAZ, WHITE = '#2F9BFF', '#1B5FA8', '#5CF2C2', '#C58BFF', '#F2C230', '#F4F7F9'


def s(v):
    return f'{v:.1f}'.rstrip('0').rstrip('.')


def st(fill, sw, op, line=INK):
    o = f' opacity="{op}"' if op != 1 else ''
    k = f' stroke="{line}" stroke-width="{sw}" stroke-linejoin="round" stroke-linecap="round"' if sw else ''
    return f'fill="{fill}"{k}{o}'


def R(x, y, w, h, fill, r=0, sw=4, op=1, rot=None):
    t = f' transform="rotate({rot} 64 64)"' if rot else ''
    return f'<rect x="{s(x)}" y="{s(y)}" width="{s(w)}" height="{s(h)}" rx="{s(r)}" {st(fill, sw, op)}{t}/>'


def C(x, y, r, fill, sw=4, op=1, line=INK):
    return f'<circle cx="{s(x)}" cy="{s(y)}" r="{s(r)}" {st(fill, sw, op, line)}/>'


def P(pts, fill, sw=4, op=1):
    return f'<polygon points="{" ".join(f"{s(x)},{s(y)}" for x, y in pts)}" {st(fill, sw, op)}/>'


def M(pts, fill, sw=4, op=1):
    """A polygon and its mirror image across the centre line."""
    return P(pts, fill, sw, op) + '\n    ' + P([(128 - x, y) for x, y in pts], fill, sw, op)


def L(x1, y1, x2, y2, c=INK, sw=3, op=1):
    o = f' opacity="{op}"' if op != 1 else ''
    return (f'<line x1="{s(x1)}" y1="{s(y1)}" x2="{s(x2)}" y2="{s(y2)}" stroke="{c}" stroke-width="{sw}" '
            f'stroke-linecap="round"{o}/>')


def ngon(n, r, a0=0.0, cx=64, cy=64):
    return [(cx + r * math.sin(math.radians(a0 + 360 * i / n)), cy - r * math.cos(math.radians(a0 + 360 * i / n)))
            for i in range(n)]


def star(n, r1, r2, a0=0.0):
    out = []
    for i in range(n * 2):
        out.append(ngon(n * 2, r1 if i % 2 == 0 else r2, a0)[i])
    return out


def cut(a, b, c):
    """A square from a to b with corners cut by c."""
    return [(a + c, a), (b - c, a), (b, a + c), (b, b - c), (b - c, b), (a + c, b), (a, b - c), (a, a + c)]


def bolts(a, r=3.5):
    return '\n    '.join(C(x, y, r, INK, 0) for x in (a, 128 - a) for y in (a, 128 - a))


def tracks(x, w, y0, y1):
    """A pair of treads with cleats."""
    out = []
    for left in (x, 128 - x - w):
        out.append(R(left, y0, w, y1 - y0, DEEP, 5))
        y = y0 + 8
        while y < y1 - 5:
            out.append(L(left + 4, y, left + w - 4, y, MID, 3))
            y += 10
    return out


ART = {
    # ---- structures ----
    'barrier': {'base': [P(cut(7, 121, 12), DARK), P(cut(21, 107, 9), MID), P([(36, 94), (94, 36), (94, 60), (60, 94)], TEAM, 3),
                         bolts(31, 4)]},
    'sentinel': {
        'base': [P(cut(8, 120, 26), DEEP), C(64, 64, 46, DARK),
                 *[P([(64 + x * 1.0, 64 + y * 1.0) for x, y in q], TEAM, 3) for q in
                   ([(-52, -26), (-26, -52), (-20, -38), (-38, -20)], [(52, -26), (26, -52), (20, -38), (38, -20)],
                    [(-52, 26), (-26, 52), (-20, 38), (-38, 20)], [(52, 26), (26, 52), (20, 38), (38, 20)])]],
        'turret': [R(48, 8, 11, 48, MID, 3), R(69, 8, 11, 48, MID, 3), R(46, 8, 15, 10, INK, 3, 0), R(67, 8, 15, 10, INK, 3, 0),
                   C(64, 64, 27, LIGHT), C(64, 66, 13, TEAM, 3)]},
    'scatter': {
        'base': [P(cut(8, 120, 14), DARK), R(16, 40, 14, 48, TEAM, 4, 3), R(98, 40, 14, 48, TEAM, 4, 3),
                 *[C(x, y, 7, HAZ, 3) for x in (24, 104) for y in (25, 103)]],
        'turret': [C(64, 68, 35, LIGHT), R(42, 14, 44, 54, MID, 8), R(38, 10, 52, 17, DARK, 6), R(52, 13, 24, 8, INK, 4, 0),
                   R(45, 74, 38, 14, TEAM, 5, 3)]},
    'lance': {
        'base': [P(ngon(6, 59, 0), DEEP), P(ngon(6, 44, 0), DARK), P(ngon(6, 59, 0)[1:3] + ngon(6, 44, 0)[1:3][::-1], TEAM, 3),
                 P(ngon(6, 59, 0)[4:6] + ngon(6, 44, 0)[4:6][::-1], TEAM, 3)],
        'turret': [R(40, 62, 48, 40, LIGHT, 8), R(48, 92, 32, 14, TEAM, 5, 3), R(52, 2, 24, 76, MID, 5), R(48, 2, 32, 10, DARK, 3)],
        'glow': [R(60, 14, 8, 62, FLUX, 4, 0)]},
    'drag_field': {
        'base': [C(64, 64, 57, DEEP), C(64, 64, 45, DARK, 3), *[C(x, y, 9, TEAM, 3) for x, y in ngon(4, 50, 45)]],
        'rotor': [*[P([(64 + r * math.sin(math.radians(a + d)), 64 - r * math.cos(math.radians(a + d)))
                       for r, d in ((16, -20), (41, 10), (41, 48), (30, 48), (18, 26))], LIGHT, 3) for a in (0, 90, 180, 270)]],
        'glow': [C(64, 64, 15, FLUX, 3), C(64, 64, 52, 'none', 3, 0.8, FLUX)]},
    'interceptor': {
        'base': [P(cut(8, 120, 20), DARK), C(64, 64, 45, DEEP, 3)],
        'turret': [R(28, 26, 72, 70, LIGHT, 10), R(28, 84, 72, 14, TEAM, 5, 3), R(28, 60, 72, 7, MID, 0, 0),
                   *[C(x, y, 12, DEEP, 3) for x in (47, 81) for y in (43, 43)],
                   *[C(x, 43, 6, HAZ, 0) for x in (47, 81)], *[C(x, 72, 8, DEEP, 3) for x in (47, 81)],
                   P([(52, 26), (64, 10), (76, 26)], MID)]},
    'fabricator': {
        'base': [R(8, 8, 112, 112, DARK, 8), R(8, 8, 22, 112, TEAM, 6), R(98, 8, 22, 112, TEAM, 6), R(34, 26, 60, 76, DEEP, 4),
                 *[L(40, y, 88, y, DARK, 3) for y in (42, 56, 70, 84)], R(38, 106, 52, 9, HAZ, 2, 3),
                 *[L(x, 107, x + 6, 114, INK, 4) for x in (46, 60, 74)]],
        'arm': [R(30, 54, 68, 12, LIGHT, 3), R(52, 46, 24, 28, MID, 4), C(64, 60, 6, HAZ, 3)],
        'glow': [R(42, 13, 44, 8, FLUX, 4, 2)]},
    'refinery': {
        'base': [P(cut(8, 120, 30), DARK), P([(40, 10), (88, 10), (80, 26), (48, 26)], TEAM, 3),
                 P([(40, 118), (88, 118), (80, 102), (48, 102)], TEAM, 3), C(64, 64, 41, MID), C(64, 64, 32, INK, 0)],
        'glow': [C(64, 64, 17, FLUX, 0), C(64, 64, 25, FLUX, 0, 0.35)],
        'rotor': [P([(64 + r * math.sin(math.radians(a + d)), 64 - r * math.cos(math.radians(a + d)))
                     for r, d in ((40, -16), (16, 0), (40, 16))], LIGHT, 3) for a in range(0, 360, 60)]},
    # ---- units ----
    'skimmer': {
        'glow': [P([(54, 88), (74, 88), (64, 104)], FLUX, 0)],
        'body': [M([(58, 62), (34, 88), (40, 96), (58, 86)], TEAM), P([(64, 26), (80, 72), (76, 92), (52, 92), (48, 72)], LIGHT),
                 P([(64, 44), (71, 68), (57, 68)], DEEP, 0)]},
    'bulwark': {
        'treads': tracks(22, 16, 38, 110),
        'body': [R(34, 48, 60, 56, MID, 8), R(44, 66, 40, 28, TEAM, 5, 3),
                 P([(18, 46), (28, 20), (100, 20), (110, 46), (96, 54), (32, 54)], LIGHT), L(36, 36, 92, 36, TEAM, 8)]},
    'breaker': {
        'treads': tracks(8, 24, 40, 122),
        'drill': [P([(64, 2), (90, 44), (38, 44)], HAZ), L(56, 17, 72, 22, INK, 4), L(49, 29, 79, 36, INK, 4)],
        'body': [R(26, 42, 76, 74, DARK, 8), R(36, 52, 56, 26, LIGHT, 5), R(36, 86, 56, 22, TEAM, 5, 3), R(48, 58, 32, 10, DEEP, 3, 0)]},
    'wisp': {
        'body': [M([(58, 54), (26, 36), (24, 48), (44, 76), (58, 78)], TEAM), M([(58, 82), (46, 98), (56, 98)], TEAM2, 3),
                 P([(64, 26), (73, 52), (70, 98), (58, 98), (55, 52)], LIGHT)],
        'rotor': [*[P([(64 + r * math.sin(math.radians(a + d)), 64 - r * math.cos(math.radians(a + d)))
                       for r, d in ((4, 0), (27, -9), (27, 9))], DEEP, 0, 0.85) for a in (0, 120, 240)], C(64, 64, 7, WHITE, 3)]},
    'disruptor': {
        'body': [*[R(x, y, 14, 24, DEEP, 5) for x in (28, 86) for y in (32, 74)], P(cut(36, 92, 12), MID),
                 R(42, 78, 44, 12, TEAM, 4, 3), R(42, 40, 44, 10, TEAM, 4, 3)],
        'rotor': [C(64, 64, 24, 'none', 7, 1, INK), C(64, 64, 24, 'none', 3, 1, LIGHT),
                  *[L(64, 64, x, y, LIGHT, 5) for x, y in ngon(3, 34)], *[C(x, y, 5, HAZ, 3) for x, y in ngon(3, 34)]],
        'glow': [C(64, 64, 10, FLUX, 3)]},
    'aegis': {
        'treads': tracks(22, 16, 28, 104),
        'body': [P(cut(30, 98, 16), TEAM), C(64, 64, 29, LIGHT), C(64, 64, 18, MID, 3)],
        'glow': [C(64, 64, 12, FLUX, 3), C(64, 64, 38, 'none', 4, 0.7, FLUX)]},
    # ---- the rest ----
    'core': {
        'base': [P(cut(4, 124, 30), DEEP), *[R(52, 5, 24, 26, TEAM, 4, 3, 1, a or None) for a in (0, 90, 180, 270)],
                 C(64, 64, 45, DARK), C(64, 64, 34, INK, 0), *[C(x, y, 4, HAZ, 2) for x, y in ngon(4, 52, 45)]],
        'rotor': [P([(64 + r * math.sin(math.radians(a + d)), 64 - r * math.cos(math.radians(a + d)))
                     for r, d in ((43, -20), (27, -13), (27, 13), (43, 20))], LIGHT, 3) for a in range(0, 360, 60)],
        'glow': [C(64, 64, 24, FLUX, 0, 0.35), P(ngon(6, 18, 0), FLUX, 3), P(ngon(6, 9, 0), WHITE, 0)]},
    'ship': {
        'engines': [P([(27, 100), (41, 100), (34, 124)], FLUX, 0), P([(87, 100), (101, 100), (94, 124)], FLUX, 0)],
        'body': [R(24, 48, 20, 54, MID, 7), R(84, 48, 20, 54, MID, 7), R(24, 48, 20, 14, DEEP, 6, 3), R(84, 48, 20, 14, DEEP, 6, 3),
                 P([(64, 8), (84, 32), (88, 84), (76, 104), (52, 104), (40, 84), (44, 32)], LIGHT),
                 P([(44, 66), (84, 66), (87, 84), (76, 102), (52, 102), (41, 84)], TEAM),
                 P([(64, 22), (75, 38), (73, 56), (55, 56), (53, 38)], WHITE), C(64, 86, 10, HAZ), C(64, 86, 4, INK, 0)],
        'glow': [C(34, 55, 4, FLUX, 0), C(94, 55, 4, FLUX, 0)]},
    'ore': {
        'rock': [P([(26, 88), (36, 66), (64, 60), (94, 68), (102, 90), (84, 104), (44, 104)], DEEP)],
        'glow': [P([(40, 86), (34, 50), (46, 38), (56, 54), (56, 86)], FLUX), P([(74, 90), (76, 56), (88, 46), (96, 60), (90, 88)], FLUX),
                 P([(50, 94), (48, 44), (64, 20), (80, 46), (78, 94)], FLUX), P([(64, 20), (64, 94), (50, 94), (48, 44)], WHITE, 0, 0.45)]},
    'ore_rich': {
        'rock': [P(star(8, 58, 42, 10), DEEP)],
        'glow': [P(star(6, 48, 24), RICH), P(star(6, 25, 13), WHITE, 0, 0.6)]},
    'relay': {
        'base': [P(ngon(8, 50, 22.5), DARK), P(ngon(8, 34, 22.5), LIGHT, 3), P([(40, 58), (56, 44), (56, 53), (88, 53), (88, 63), (40, 63)], DEEP, 0),
                 P([(88, 72), (72, 86), (72, 77), (40, 77), (40, 67), (88, 67)], DEEP, 0)],
        'glow': [C(x, y, 5, FLUX, 2) for x, y in ngon(4, 43, 0)]},
    'bridge': {
        'base': [R(0, 0, 128, 128, DARK, 0, 0), *[R(2, y, 124, 28, MID, 3, 3) for y in (2, 34, 66, 98)],
                 *[C(x, y, 3, INK, 0) for x in (12, 116) for y in (16, 48, 80, 112)]]},
}

if __name__ == '__main__':
    os.makedirs(OUT, exist_ok=True)
    for name, groups in ART.items():
        body = '\n'.join(f'  <g id="{g}">\n    ' + '\n    '.join(parts) + '\n  </g>' for g, parts in groups.items())
        with open(os.path.join(OUT, f'{name}.svg'), 'w') as f:
            f.write(f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 128 128">\n{body}\n</svg>\n')
    print(len(ART), 'stand-ins')
