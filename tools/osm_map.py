#!/usr/bin/env python3
# Usage: python3 tools/osm_map.py tile1.osm [tile2.osm …] app/src/main/assets/aletsch_map.json
# The .osm files: extracts of the OpenStreetMap API that cover the box of the map (46.345–46.445 N, 7.985–8.155 E).
"""Builds the base map of the Aletsch Arena from OpenStreetMap extracts (© OpenStreetMap contributors, ODbL)."""
import xml.etree.ElementTree as ET, json, math, sys

FILES = sys.argv[1:-1]
OUT = sys.argv[-1]
LAT0, LON0 = 46.34, 7.97          # origin of the integer grid
UNIT = 1e-5                       # degrees per unit (about 1.1 m north, 0.77 m east)
BOX = (46.345, 7.985, 46.445, 8.155)   # the map: the ski area with its valleys

nodes = {}; ways = {}; rels = {}; ntags = {}
for f in FILES:
    for ev, el in ET.iterparse(f, events=('end',)):
        if el.tag == 'node':
            nid = int(el.get('id')); nodes[nid] = (float(el.get('lat')), float(el.get('lon')))
            t = {c.get('k'): c.get('v') for c in el if c.tag == 'tag'}
            if t: ntags[nid] = t
            el.clear()
        elif el.tag == 'way':
            ways[int(el.get('id'))] = ([int(c.get('ref')) for c in el if c.tag == 'nd'], {c.get('k'): c.get('v') for c in el if c.tag == 'tag'})
            el.clear()
        elif el.tag == 'relation':
            rels[int(el.get('id'))] = ([(c.get('type'), int(c.get('ref')), c.get('role')) for c in el if c.tag == 'member'],
                                       {c.get('k'): c.get('v') for c in el if c.tag == 'tag'})
            el.clear()

def pts(nds):
    return [nodes[n] for n in nds if n in nodes]

def inside(p, m=0.0):
    return BOX[0] - m <= p[0] <= BOX[2] + m and BOX[1] - m <= p[1] <= BOX[3] + m

def xy(p):   # metres, for simplifying
    return ((p[1] - 8.06) * 111320 * math.cos(math.radians(46.4)), (p[0] - 46.4) * 110540)

def dp(points, tol):
    """Douglas-Peucker in metres."""
    if len(points) < 3: return points
    P = [xy(p) for p in points]
    keep = [False] * len(points); keep[0] = keep[-1] = True
    stack = [(0, len(points) - 1)]
    while stack:
        a, b = stack.pop()
        ax, ay = P[a]; bx, by = P[b]; dx, dy = bx - ax, by - ay; L = math.hypot(dx, dy)
        best, bi = -1, -1
        for i in range(a + 1, b):
            px, py = P[i]
            d = abs(dy * (px - ax) - dx * (py - ay)) / L if L > 0 else math.hypot(px - ax, py - ay)
            if d > best: best, bi = d, i
        if best > tol:
            keep[bi] = True; stack += [(a, bi), (bi, b)]
    return [p for p, k in zip(points, keep) if k]

def area(ring):
    s = 0
    for (y1, x1), (y2, x2) in zip(ring, ring[1:] + ring[:1]): s += x1 * y2 - x2 * y1
    return s / 2

def enc(points):
    """Delta-coded integers: lat, lon of the first point, then the steps."""
    out = []; py = px = 0
    for (lat, lon) in points:
        y = round((lat - LAT0) / UNIT); x = round((lon - LON0) / UNIT)
        out += [y - py, x - px]; py, px = y, x
    return out

def join(segs):
    """Joins open ways into closed rings; leaves out what does not close."""
    segs = [s[:] for s in segs if len(s) >= 2]
    rings = []
    while segs:
        cur = segs.pop()
        changed = True
        while cur[0] != cur[-1] and changed:
            changed = False
            for i, s in enumerate(segs):
                if s[0] == cur[-1]: cur += s[1:]
                elif s[-1] == cur[-1]: cur += s[::-1][1:]
                elif s[-1] == cur[0]: cur = s[:-1] + cur
                elif s[0] == cur[0]: cur = s[::-1][:-1] + cur
                else: continue
                segs.pop(i); changed = True; break
        if cur[0] == cur[-1] and len(cur) >= 4: rings.append(cur)
    return rings

def kind_area(t):
    if t.get('landuse') == 'forest' or t.get('natural') == 'wood': return 'forest'
    if t.get('natural') == 'water' or t.get('landuse') == 'reservoir': return 'water'
    if t.get('natural') in ('bare_rock', 'scree'): return 'rock'
    if t.get('landuse') == 'residential': return 'village'
    if 'building' in t: return 'building'
    return None

def kind_line(t):
    if t.get('railway') in ('narrow_gauge', 'rail') and t.get('service') is None: return 'rail'
    h = t.get('highway')
    if h in ('primary', 'secondary', 'tertiary', 'unclassified', 'trunk'): return 'road'
    if h in ('residential', 'living_street'): return 'street'
    if t.get('waterway') == 'river': return 'river'
    if t.get('waterway') == 'stream': return 'stream'
    return None

TOL = {'forest': 4, 'water': 2, 'rock': 5, 'village': 4, 'building': 0.8, 'rail': 3, 'road': 3, 'street': 2, 'river': 4, 'stream': 4}
areas = {k: [] for k in ('forest', 'rock', 'water', 'village', 'building')}
lines = {k: [] for k in ('river', 'stream', 'street', 'road', 'rail')}
used = set()

def add_ring(kind, ring_nodes, outer=True):
    p = pts(ring_nodes)
    if len(p) < 4 or not any(inside(q, 0.002) for q in p): return
    p = dp(p, TOL[kind])
    if len(p) < 4: return
    ring = p[:-1] if p[0] == p[-1] else p
    a = area([xy(q) for q in ring])
    if kind == 'building' and abs(a) < 12: return
    if kind != 'building' and abs(a) < 400: return
    if (a > 0) != outer: ring = ring[::-1]
    areas[kind].append(enc(ring))

# Multipolygons first, so that their member ways are not drawn twice.
for rid, (members, t) in rels.items():
    if t.get('type') != 'multipolygon': continue
    k = kind_area(t)
    if not k: continue
    for role in ('outer', 'inner'):
        segs = [ways[r][0] for (typ, r, ro) in members if typ == 'way' and r in ways and (ro or 'outer') == role]
        for ring in join(segs): add_ring(k, ring, outer=(role == 'outer'))
    for (typ, r, ro) in members:
        if typ == 'way' and not ways.get(r, (None, {}))[1].get('landuse') and not ways.get(r, (None, {}))[1].get('natural'): used.add(r)

for wid, (nds, t) in ways.items():
    k = kind_area(t)
    if k and wid not in used and len(nds) >= 4 and nds[0] == nds[-1]:
        add_ring(k, nds)
        continue
    k = kind_line(t)
    if k:
        p = pts(nds)
        # cut at the edge of the map
        run = []
        for q in p + [None]:
            if q is not None and inside(q, 0.003): run.append(q)
            else:
                if len(run) >= 2: lines[k].append(enc(dp(run, TOL[k])))
                run = []

labels = []
for n, t in ntags.items():
    if 'name' not in t or n not in nodes or not inside(nodes[n]): continue
    if t.get('place') in ('village', 'hamlet', 'town'):
        labels.append({'t': t['name'], 'k': t['place'], 'p': [round(nodes[n][0], 5), round(nodes[n][1], 5)]})
    elif t.get('natural') == 'peak':
        labels.append({'t': t['name'], 'k': 'peak', 'e': int(float(t['ele'])) if t.get('ele') else None, 'p': [round(nodes[n][0], 5), round(nodes[n][1], 5)]})

out = {'source': 'OpenStreetMap contributors (ODbL), extract Dec 2026', 'origin': [LAT0, LON0], 'unit': UNIT,
       'box': list(BOX), 'areas': areas, 'lines': lines, 'labels': labels}
s = json.dumps(out, separators=(',', ':'), ensure_ascii=False)
open(OUT, 'w').write(s)
print(len(s), 'bytes')
for k, v in areas.items(): print('area', k, len(v), sum(len(r) for r in v) // 2, 'points')
for k, v in lines.items(): print('line', k, len(v), sum(len(r) for r in v) // 2, 'points')
print(len(labels), 'labels', [l['t'] for l in labels])
