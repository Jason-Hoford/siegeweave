#!/usr/bin/env python3
"""Turns launcher.svg into the app's adaptive icon: the plate as the background, the rest as the foreground."""
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import svg2rc  # noqa: E402

ASSETS = os.path.dirname(HERE)
RES = os.path.join(os.path.dirname(ASSETS), 'app', 'src', 'main', 'res', 'drawable')
HEAD = ('<?xml version="1.0" encoding="utf-8"?>\n<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
        '    android:width="108dp" android:height="108dp"\n    android:viewportWidth="108" android:viewportHeight="108">\n')


def outline(el):
    a = el['attrs']
    if el['tag'] == 'circle':
        x, y, r = (float(a[k]) for k in ('cx', 'cy', 'r'))
        return f'M{x - r},{y} a{r},{r} 0 1,0 {2 * r},0 a{r},{r} 0 1,0 {-2 * r},0 Z'
    if el['tag'] == 'rect':
        return 'M0,0 H108 V108 H0 Z'
    if el['tag'] == 'polygon':
        return 'M' + ' L'.join(f'{x},{y}' for x, y in svg2rc._points(a['points'])) + ' Z'
    return svg2rc.normalize_path(a['d'])


def path(el, colour=None):
    st = el['style']
    out = [f'    <path android:pathData="{outline(el)}"']
    if st['fill'] != 'none':
        out.append(f'        android:fillColor="{colour or st["fill"]}"')
    if st['stroke'] != 'none':
        out.append(f'        android:strokeColor="{colour or st["stroke"]}" android:strokeWidth="{st["stroke-width"]}"\n'
                   '        android:strokeLineJoin="round" android:strokeLineCap="round"')
    return '\n'.join(out) + ' />\n'


els = svg2rc.load(os.path.join(ASSETS, 'art', 'Siegeweave_SVG_Assets', 'launcher.svg'))
plate = els[1]
front = els[2:]
marks = [e for e in front if e['tag'] == 'path']
for name, body in (('background', path(plate)), ('foreground', ''.join(map(path, front))),
                   ('monochrome', ''.join(path(e, '#FFFFFFFF') for e in marks))):
    with open(os.path.join(RES, f'ic_launcher_{name}.xml'), 'w') as f:
        f.write(HEAD + body + '</vector>\n')
print('icon written')
