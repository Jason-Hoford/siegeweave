"""Read one Siegeweave SVG into a flat list of drawable elements, and turn
elements into RemoteCompose JSON draw commands.

The art set (assets/art) is flat SVG: rect, circle, ellipse, line, polyline, polygon and
path, inside one or two <g> wrappers that set the shared outline style. Every element is
kept in document order, because draw order is the art's layering.

    python3 svg2rc.py dump ../art/standin/ship.svg     # print the indexed element list

`build_art.py` animates the top-level groups by name.
"""
import math
import re
import sys
import xml.etree.ElementTree as ET

SVG_NS = '{http://www.w3.org/2000/svg}'
INHERITED = ('fill', 'stroke', 'stroke-width', 'stroke-linejoin', 'stroke-linecap',
             'fill-opacity', 'stroke-opacity')
SHAPES = ('rect', 'circle', 'ellipse', 'line', 'polyline', 'polygon', 'path')


# ---- parsing ---------------------------------------------------------------------------
def load(svg_path):
    """Return the SVG's elements in draw order, each a dict with its tag, geometry
    attributes and fully resolved style."""
    root = ET.parse(svg_path).getroot()
    out = []

    def walk(node, style, opacity, group_ids):
        for child in node:
            tag = child.tag.replace(SVG_NS, '')
            if tag in ('title', 'metadata', 'desc'):
                continue
            st = dict(style)
            for k in INHERITED:
                if k in child.attrib:
                    st[k] = child.attrib[k]
            op = opacity * float(child.attrib.get('opacity', 1))
            if tag == 'g':
                gid = child.attrib.get('id')
                walk(child, st, op, group_ids + ([gid] if gid else []))
            elif tag in SHAPES:
                out.append(dict(index=len(out), tag=tag, attrs=dict(child.attrib), style=st,
                                opacity=op, groups=group_ids,
                                owner=child.attrib.get('class') == 'owner'
                                or child.attrib.get('id') == 'owner'))

    walk(root, {'fill': 'black', 'stroke': 'none', 'stroke-width': '1'}, 1.0, [])
    return out


def describe(el):
    """One-line summary, for `dump`."""
    a, st = el['attrs'], el['style']
    geo = {
        'rect': lambda: f"x={a['x']} y={a['y']} w={a['width']} h={a['height']}",
        'circle': lambda: f"c=({a['cx']},{a['cy']}) r={a['r']}",
        'ellipse': lambda: f"c=({a['cx']},{a['cy']}) r=({a['rx']},{a['ry']})",
        'line': lambda: f"({a['x1']},{a['y1']})-({a['x2']},{a['y2']})",
        'polyline': lambda: a['points'],
        'polygon': lambda: a['points'],
        'path': lambda: a['d'],
    }[el['tag']]()
    extra = []
    if el['opacity'] != 1:
        extra.append(f"op={el['opacity']:g}")
    if 'fill-opacity' in st:
        extra.append(f"fop={st['fill-opacity']}")
    if 'transform' in a:
        extra.append(a['transform'])
    if el['owner']:
        extra.append('OWNER')
    if el['groups']:
        extra.append('g=' + '/'.join(el['groups']))
    return (f"{el['index']:3d} {el['tag']:8s} fill={st['fill']:8s} "
            f"stroke={st['stroke']}:{st['stroke-width']}  {geo}  {' '.join(extra)}")


# ---- geometry --------------------------------------------------------------------------
def _num(s):
    return float(s)


def _points(s):
    vals = [float(v) for v in re.split(r'[\s,]+', s.strip()) if v]
    return list(zip(vals[0::2], vals[1::2]))


def _fmt(v):
    v = round(v, 2)
    return str(int(v)) if v == int(v) else str(v)


def _arc_to_cubics(x1, y1, rx, ry, phi, large, sweep, x2, y2):
    """SVG elliptical arc to cubic Beziers (the SVG spec's endpoint-to-centre method).
    Arcs are converted here rather than passed through, because not every RemoteCompose
    path parser is known to accept the A command."""
    if rx == 0 or ry == 0:
        return [(x2, y2, x2, y2, x2, y2)]
    phi = math.radians(phi)
    cp, sp = math.cos(phi), math.sin(phi)
    dx, dy = (x1 - x2) / 2, (y1 - y2) / 2
    x1p, y1p = cp * dx + sp * dy, -sp * dx + cp * dy
    rx, ry = abs(rx), abs(ry)
    lam = (x1p / rx) ** 2 + (y1p / ry) ** 2
    if lam > 1:
        rx, ry = rx * math.sqrt(lam), ry * math.sqrt(lam)
    num = rx * rx * ry * ry - rx * rx * y1p * y1p - ry * ry * x1p * x1p
    den = rx * rx * y1p * y1p + ry * ry * x1p * x1p
    co = math.sqrt(max(0.0, num / den)) * (-1 if large == sweep else 1)
    cxp, cyp = co * rx * y1p / ry, -co * ry * x1p / rx
    cx = cp * cxp - sp * cyp + (x1 + x2) / 2
    cy = sp * cxp + cp * cyp + (y1 + y2) / 2

    def ang(ux, uy, vx, vy):
        a = math.atan2(ux * vy - uy * vx, ux * vx + uy * vy)
        return a

    t1 = ang(1, 0, (x1p - cxp) / rx, (y1p - cyp) / ry)
    dt = ang((x1p - cxp) / rx, (y1p - cyp) / ry, (-x1p - cxp) / rx, (-y1p - cyp) / ry)
    if not sweep and dt > 0:
        dt -= 2 * math.pi
    elif sweep and dt < 0:
        dt += 2 * math.pi
    n = max(1, math.ceil(abs(dt) / (math.pi / 2)))
    d = dt / n
    k = 4 / 3 * math.tan(d / 4)
    segs = []
    for i in range(n):
        a1, a2 = t1 + i * d, t1 + (i + 1) * d
        e1x, e1y = math.cos(a1) - k * math.sin(a1), math.sin(a1) + k * math.cos(a1)
        e2x, e2y = math.cos(a2) + k * math.sin(a2), math.sin(a2) - k * math.cos(a2)
        ex, ey = math.cos(a2), math.sin(a2)
        pts = []
        for px, py in ((e1x, e1y), (e2x, e2y), (ex, ey)):
            px, py = px * rx, py * ry
            pts += [cp * px - sp * py + cx, sp * px + cp * py + cy]
        segs.append(tuple(pts))
    return segs


def normalize_path(d):
    """Rewrite an SVG path with only absolute M, L, Q, C and Z commands."""
    toks = re.findall(r'[MmLlHhVvQqCcAaZz]|-?\d*\.?\d+(?:e-?\d+)?', d)
    out, i, cmd = [], 0, None
    x = y = sx = sy = 0.0

    def take(n):
        nonlocal i
        vals = [float(v) for v in toks[i:i + n]]
        i += n
        return vals

    while i < len(toks):
        if re.match(r'[A-Za-z]', toks[i]):
            cmd = toks[i]
            i += 1
        rel = cmd.islower()
        c = cmd.upper()
        ox, oy = (x, y) if rel else (0.0, 0.0)
        if c == 'Z':
            out.append('Z')
            x, y = sx, sy
            continue
        if c == 'M':
            px, py = take(2)
            x, y = px + ox, py + oy
            sx, sy = x, y
            out.append(f'M{_fmt(x)},{_fmt(y)}')
            cmd = 'l' if rel else 'L'
        elif c == 'L':
            px, py = take(2)
            x, y = px + ox, py + oy
            out.append(f'L{_fmt(x)},{_fmt(y)}')
        elif c == 'H':
            (px,) = take(1)
            x = px + (x if rel else 0)
            out.append(f'L{_fmt(x)},{_fmt(y)}')
        elif c == 'V':
            (py,) = take(1)
            y = py + (y if rel else 0)
            out.append(f'L{_fmt(x)},{_fmt(y)}')
        elif c == 'Q':
            a, b, px, py = take(4)
            out.append(f'Q{_fmt(a + ox)},{_fmt(b + oy)} {_fmt(px + ox)},{_fmt(py + oy)}')
            x, y = px + ox, py + oy
        elif c == 'C':
            a, b, e, f, px, py = take(6)
            out.append(f'C{_fmt(a + ox)},{_fmt(b + oy)} {_fmt(e + ox)},{_fmt(f + oy)} '
                       f'{_fmt(px + ox)},{_fmt(py + oy)}')
            x, y = px + ox, py + oy
        elif c == 'A':
            rx, ry, phi, large, sweep, px, py = take(7)
            nx, ny = px + ox, py + oy
            for s in _arc_to_cubics(x, y, rx, ry, phi, int(large), int(sweep), nx, ny):
                out.append('C' + ' '.join(f'{_fmt(s[j])},{_fmt(s[j + 1])}' for j in (0, 2, 4)))
            x, y = nx, ny
        else:
            raise ValueError(f'unsupported path command {cmd} in {d}')
    return ' '.join(out)


# ---- colour ----------------------------------------------------------------------------
def argb(color):
    """'#RRGGBB' to RemoteCompose '#FFRRGGBB'."""
    c = color.strip()
    if c.lower() in ('white',):
        c = '#FFFFFF'
    if c.lower() in ('black',):
        c = '#000000'
    if not re.fullmatch(r'#[0-9A-Fa-f]{6}', c):
        raise ValueError(f'unsupported colour {color}')
    return '#FF' + c[1:].upper()


# ---- emitting --------------------------------------------------------------------------
def shape_commands(el):
    """The draw command(s) for one element's geometry, plus an optional (angle, px, py)
    rotation that must wrap them (SVG `transform="rotate(...)"`)."""
    a, tag = el['attrs'], el['tag']
    rot = None
    if 'transform' in a:
        m = re.fullmatch(r'\s*rotate\(\s*([-\d.]+)[\s,]+([-\d.]+)[\s,]+([-\d.]+)\s*\)\s*',
                         a['transform'])
        if not m:
            raise ValueError(f"unsupported transform {a['transform']}")
        rot = tuple(float(v) for v in m.groups())
    if tag == 'rect':
        x, y, w, h = (_num(a[k]) for k in ('x', 'y', 'width', 'height'))
        r = _num(a.get('rx', a.get('ry', 0)))
        box = dict(left=x, top=y, right=x + w, bottom=y + h)
        cmd = {'drawRoundRect': dict(box, rx=r, ry=r)} if r else {'drawRect': box}
    elif tag == 'circle':
        cmd = {'drawCircle': dict(cx=_num(a['cx']), cy=_num(a['cy']), radius=_num(a['r']))}
    elif tag == 'ellipse':
        cx, cy, rx, ry = (_num(a[k]) for k in ('cx', 'cy', 'rx', 'ry'))
        cmd = {'drawOval': dict(left=cx - rx, top=cy - ry, right=cx + rx, bottom=cy + ry)}
    elif tag == 'line':
        cmd = {'drawLine': dict(x1=_num(a['x1']), y1=_num(a['y1']),
                                x2=_num(a['x2']), y2=_num(a['y2']))}
    elif tag in ('polyline', 'polygon'):
        pts = _points(a['points'])
        d = 'M' + ' L'.join(f'{_fmt(px)},{_fmt(py)}' for px, py in pts)
        cmd = {'drawPath': {'path': d + (' Z' if tag == 'polygon' else '')}}
    elif tag == 'path':
        cmd = {'drawPath': {'path': normalize_path(a['d'])}}
    else:
        raise ValueError(tag)
    return cmd, rot


def is_open(el):
    """Open shapes (polyline, line, paths without Z) are never filled by the art."""
    if el['tag'] in ('line', 'polyline'):
        return True
    return el['tag'] == 'path' and 'z' not in el['attrs']['d'].lower()


def paint_ops(color, style, alpha, width=None):
    ops = [{'color': argb(color)}, {'style': style}]
    if style == 'stroke':
        ops += [{'strokeWidth': width}, {'strokeJoin': 'round'}, {'strokeCap': 'round'}]
    ops.append({'alpha': alpha})
    return {'paint': {'ops': ops}}


def alpha_expr(base, mul):
    """Combine a literal opacity with an optional expression multiplier."""
    base = round(base, 3)
    if not mul:
        return base
    if base == 1:
        return mul
    return f'{base} * ({mul})'


def element_commands(el, alpha_mul=None, flash=None, owner_var=None, p1=None, p2=None):
    """RemoteCompose commands that draw one element: fill, then outline.

    alpha_mul  expression multiplied into every alpha (part fades, death fade)
    flash      if set, draw a white silhouette at this alpha instead of the art
    owner_var  for owner-coloured elements: crossfade P1 and P2 colours by this 0..1 var
    """
    st = el['style']
    cmd, rot = shape_commands(el)
    body = []
    fill, stroke = st.get('fill', 'none'), st.get('stroke', 'none')
    fop = el['opacity'] * float(st.get('fill-opacity', 1))
    sop = el['opacity'] * float(st.get('stroke-opacity', 1))
    width = float(st.get('stroke-width', 1))

    def coloured(color, style, op):
        """One draw, or two when the colour is the owner colour and owner_var is set."""
        if owner_var and el['owner'] and p1 and color.upper() == p1.upper():
            m1 = f'(1 - @{owner_var})' if not alpha_mul else f'(1 - @{owner_var}) * ({alpha_mul})'
            m2 = f'@{owner_var}' if not alpha_mul else f'@{owner_var} * ({alpha_mul})'
            return [paint_ops(color, style, alpha_expr(op, m1), width), cmd,
                    paint_ops(p2, style, alpha_expr(op, m2), width), cmd]
        return [paint_ops(color, style, alpha_expr(op, alpha_mul), width), cmd]

    if flash is not None:
        # Silhouette pass for the hit flash: solid fills only, faint glows skipped so the
        # flash reads as the robot's body rather than a white blob.
        if fill != 'none' and not is_open(el) and fop >= 0.5:
            body += [paint_ops('#FFFFFF', 'fill', alpha_expr(1, flash)), cmd]
        elif fill == 'none' and stroke != 'none' and sop >= 0.5 and is_open(el):
            body += [paint_ops('#FFFFFF', 'stroke', alpha_expr(1, flash), width), cmd]
    else:
        if fill != 'none' and not is_open(el):
            body += coloured(fill, 'fill', fop)
        if stroke != 'none' and width > 0:
            body += coloured(stroke, 'stroke', sop)
    if rot and body:
        ang, px, py = rot
        return [{'save': [{'rotate': {'angle': ang, 'pivotX': px, 'pivotY': py}}] + body}]
    return body


if __name__ == '__main__':
    if len(sys.argv) >= 3 and sys.argv[1] == 'dump':
        for path in sys.argv[2:]:
            print(f'== {path}')
            for el in load(path):
                print(describe(el))
    else:
        print(__doc__)
