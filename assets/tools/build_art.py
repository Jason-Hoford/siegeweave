#!/usr/bin/env python3
"""Build every SVG into a RemoteCompose document.

    python3 assets/tools/build_art.py            # all
    python3 assets/tools/build_art.py ship core  # some
    python3 assets/tools/build_art.py --sheet    # all, and a contact sheet to look at

The art is assets/art/Siegeweave_SVG_Assets/<name>.svg; a stand-in from assets/art/standin/ fills any gap. The output is
assets/rc/<name>.rc.json (source) and <name>.rc (compiled),
and assets/rc/parts.json: still drawings (icons, logo, title scene, thumbnails) that the UI documents embed.

Motion comes from the names of the SVG's top-level groups (see MOTION). Documents take their state from the host:

  phase        0..1, where in its loop the animation is. Baked sprites are drawn at a few phases.
  team         0 ally blue, 1 rival orange
  showBase     0 or 1: draw everything but the turret and its glow (guns only)
  showTurret   0 or 1: draw the turret and its glow (guns only)
  pilot        0..1: tints the ship's white canopy for the second pilot
  thrust       0..1: the ship's engine flames, which are added here behind the drawing
  hit          0..1: white flash (ship and core)
"""
import json
import os
import re
import subprocess
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import svg2rc  # noqa: E402

ASSETS = os.path.dirname(HERE)
ART = os.path.join(ASSETS, 'art', 'Siegeweave_SVG_Assets')
STANDIN = os.path.join(ASSETS, 'art', 'standin')
OUT = os.path.join(ASSETS, 'rc')
GITHUB = os.path.dirname(os.path.dirname(os.path.dirname(ASSETS)))
RC_TOOL = os.environ.get('RC_TOOL', os.path.join(GITHUB, 'RemoteCompose-Examples', 'tools', 'rc.mjs'))
RC_RENDER = os.environ.get('RC_RENDER', os.path.join(
    GITHUB, 'remotecompose-experiments', 'players', 'typescript', 'render.mjs'))

GUNS = ['sentinel', 'scatter', 'lance', 'interceptor']
STRUCTURES = ['barrier', 'sentinel', 'scatter', 'lance', 'drag_field', 'interceptor', 'fabricator', 'refinery']
UNITS = ['skimmer', 'bulwark', 'breaker', 'wisp', 'disruptor', 'aegis', 'dart', 'drone', 'ember']
LIVE = ['core', 'ship']
NAMES = STRUCTURES + UNITS + LIVE + ['ore', 'ore_rich', 'relay', 'bridge']

TEAM_COLOURS = {'#2F9BFF': '#FF8A1F', '#1B5FA8': '#B3540A'}
CANOPY, SECOND_PILOT = '#F4F7F9', '#FFE14D'
WAVE = 'sin(@phase * 6.2832)'

with open(os.path.join(ART, 'asset_manifest.json')) as manifest:
    PIVOTS = {k[:-4]: v.get('suggestedPartPivots', {}) for k, v in json.load(manifest)['assets'].items()}


def motion(name, group):
    """A group's transforms (in the document's 128-unit space) and alpha."""
    px, py = PIVOTS.get(name, {}).get(group, [64, 64])
    if group == 'rotor':
        return [{'rotate': {'angle': '@phase * 360', 'pivotX': px, 'pivotY': py}}], None
    if group == 'arm':
        return [{'rotate': {'angle': f'{WAVE} * 28', 'pivotX': px, 'pivotY': py}}], None
    return MOTION.get(group, ([], None))


# The groups that move the same way whatever they are on.
MOTION = {
    'treads': ([{'translate': {'dx': 0, 'dy': f'{WAVE} * 1.5'}}], None),
    'drill': ([{'translate': {'dx': 0, 'dy': f'{WAVE} * 4'}}], None),
    'glow': ([], f'0.78 + 0.22 * {WAVE}'),
}

# Engine flames, which the game needs to show thrust: below each nacelle's nozzle.
FLAMES = [
    {'save': [
        {'paint': {'ops': [{'color': colour}, {'style': 'fill'}, {'alpha': f'@thrust * {alpha}'}]}},
        *[{'drawPath': {'path': f'M{x - w},100 L{x + w},100 L{x},{tip} Z'}} for x in (27.5, 100.5)],
    ]}
    for colour, alpha, w, tip in (('#FF5CF2C2', 0.55, 7, 127), ('#FFF4F7F9', 0.8, 3.5, 115))
]


def source(name):
    real = os.path.join(ART, f'{name}.svg')
    return real if os.path.exists(real) else os.path.join(STANDIN, f'{name}.svg')


def times(*terms):
    terms = [t for t in terms if t]
    if len(terms) < 2:
        return terms[0] if terms else None
    return ' * '.join(t if t.startswith('@') and ' ' not in t else f'({t})' for t in terms)


def element(el, alpha, flash):
    """Draw commands for one element, with its team or canopy colours crossfaded by the host's variables."""
    if flash:
        return svg2rc.element_commands(el, flash=flash)
    st = el['style']
    out = []
    for colours, var in ((TEAM_COLOURS, 'team'), ({CANOPY: SECOND_PILOT}, 'pilot')):
        hit = [k for k in ('fill', 'stroke') if st.get(k, 'none').upper() in colours]
        if not hit or (var == 'pilot' and not el['pilot']):
            continue
        other = dict(el, style=dict(st, **{k: colours[st[k].upper()] for k in hit}))
        # The second colour goes over the first, so the edges never show a seam; but a see-through shape has to
        # fade out as the other fades in.
        under = alpha if el['opacity'] == 1 else times(f'(1 - @{var})', alpha)
        out = svg2rc.element_commands(el, alpha_mul=under)
        return out + svg2rc.element_commands(other, alpha_mul=times(f'@{var}', alpha))
    return svg2rc.element_commands(el, alpha_mul=alpha)


def build(name):
    els = svg2rc.load(source(name))
    for el in els:
        el['pilot'] = name == 'ship'
    gun = name in GUNS
    variables = {'phase': 0.0, 'team': 0.0}
    if gun:
        variables.update(showBase=1.0, showTurret=1.0)
    if name == 'ship':
        variables.update(pilot=0.0, thrust=0.0)
    if name in LIVE:
        variables['hit'] = 0.0
    has_turret = any('turret' in e['groups'] for e in els)

    def draw(flash):
        out, run, current = [], [], None

        def flush():
            if run:
                moves = motion(name, current)[0]
                out.append({'save': moves + run}) if moves else out.extend(run)

        for el in els:
            group = el['groups'][0] if el['groups'] else ''
            if group != current:
                flush()
                run, current = [], group
            if flash:
                alpha = '@hit * 0.8'
                if group == 'glow':
                    continue
                run += element(el, None, alpha)
            else:
                layer = None
                if gun:
                    layer = '@showTurret' if group in ('turret', 'glow') and has_turret else '@showBase'
                run += element(el, times(layer, motion(name, group)[1]), None)
        flush()
        return out

    commands = [{'scale': {'sx': 'width / 128', 'sy': 'height / 128', 'pivotX': 0, 'pivotY': 0}}]
    if name == 'ship':
        commands += FLAMES
    commands += draw(False)
    if name in LIVE:
        commands.append({'conditionalOperations': {'condition': 'gt', 'v1': '@hit', 'v2': 0.0, 'commands': draw(True)}})
    return {
        'header': {'apiLevel': 7, 'width': 128, 'height': 128, 'profiles': 513, 'orderedResources': True,
                   'contentDescription': name.replace('_', ' ')},
        'root': [{'global': [
            {'resources': {'variables': [{k: {'value': v, 'export': True}} for k, v in variables.items()]}},
            {'canvas': {'modifiers': ['fillMaxSize'], 'commands': commands}}]}],
    }


def still(path):
    """One drawing as plain commands in its own units, for a UI document to place and scale."""
    with open(path) as f:
        box = re.search(r'viewBox="0 0 ([\d.]+) ([\d.]+)"', f.read())
    commands = [c for el in svg2rc.load(path) for c in svg2rc.element_commands(el)]
    return {'width': float(box[1]), 'height': float(box[2]), 'commands': commands}


def parts():
    names = [f[:-4] for f in sorted(os.listdir(ART)) if f.startswith('ic_') and f.endswith('.svg')]
    names += ['logo', 'title_art']
    out = {n: still(os.path.join(ART, f'{n}.svg')) for n in names if os.path.exists(os.path.join(ART, f'{n}.svg'))}
    out.update({n: still(source(n)) for n in STRUCTURES + UNITS + ['ore']})
    with open(os.path.join(OUT, 'parts.json'), 'w') as f:
        json.dump(out, f, separators=(',', ':'))
        f.write('\n')
    print(f'parts.json: {len(out)} still drawings')


def run(args, cwd=None):
    r = subprocess.run(['node'] + args, capture_output=True, text=True, cwd=cwd)
    if r.returncode:
        raise SystemExit(f'{" ".join(args)} failed:\n{r.stdout}\n{r.stderr}')
    return r.stdout


def compile_doc(doc, base):
    with open(base + '.rc.json', 'w') as f:
        json.dump(doc, f, indent=1)
        f.write('\n')
    res = json.loads(run([RC_TOOL, 'compile', base + '.rc.json', base + '.rc']))
    if not res.get('valid'):
        raise SystemExit(f'{base}: {json.dumps(res.get("errors"), indent=1)}')
    return res


def sheet(names, path, tmp):
    """Every document as ally and rival, large and at unit size, on the colour of the ground."""
    from PIL import Image, ImageDraw
    cell, cols = 150, 10
    rows = -(-len(names) // cols)
    out = Image.new('RGBA', (cols * cell, rows * cell * 2 + rows * 14), (30, 38, 48, 255))
    pen = ImageDraw.Draw(out)
    for i, name in enumerate(names):
        x, y = i % cols * cell, i // cols * (cell * 2 + 14)
        for team in (0, 1):
            doc = build(name)
            for entry in doc['root'][0]['global'][0]['resources']['variables']:
                for k, v in entry.items():
                    v['value'] = {'team': float(team), 'phase': 0.1 + 0.25 * team, 'thrust': 1.0, 'pilot': float(team)}.get(k, v['value'])
            base = os.path.join(tmp, f'{name}_{team}')
            compile_doc(doc, base)
            run([RC_RENDER, base + '.rc', base + '.png', '--width', '256', '--height', '256', '--time', '0'],
                cwd=os.path.dirname(RC_RENDER))
            im = Image.open(base + '.png').convert('RGBA')
            big, small = im.resize((112, 112), Image.LANCZOS), im.resize((32, 32), Image.LANCZOS)
            out.alpha_composite(big, (x + 2, y + team * cell + 4))
            out.alpha_composite(small, (x + 114, y + team * cell + 44))
        pen.text((x + 6, y + 2 * cell - 8), name, fill=(200, 210, 220, 255))
    out.save(path)


def main():
    args = [a for a in sys.argv[1:] if not a.startswith('--')]
    os.makedirs(OUT, exist_ok=True)
    for name in args or NAMES:
        res = compile_doc(build(name), os.path.join(OUT, name))
        real = not source(name).startswith(STANDIN)
        print(f'{name:12s} {"art" if real else "stand-in":8s} ops={res["operationCount"]:4d} bytes={res["bytes"]}')
    parts()
    if '--sheet' in sys.argv:
        tmp = os.path.join(os.environ.get('TMPDIR', '/tmp'), 'siegeweave_art')
        os.makedirs(tmp, exist_ok=True)
        path = os.path.join(tmp, 'sheet.png')
        sheet(args or NAMES, path, tmp)
        print(path)


if __name__ == '__main__':
    main()
