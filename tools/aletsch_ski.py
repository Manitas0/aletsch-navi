#!/usr/bin/env python3
"""
Builds the ski data of the app from open data and checks every way of the network against the terrain.

Usage: python3 tools/aletsch_ski.py <OSM .osm files (glob)> <swissALTI3D 2 m tiles> <official dir> <out json>

- OpenStreetMap (© OpenStreetMap contributors, ODbL): pistes, lifts, railway.
- swissALTI3D 2 m (© swisstopo): heights, to check that every run goes downhill.
- official dir: geo.admin.ch identify results as GeoJSON: ch.astra.winterwanderwege (winter walks, © ASTRA/SchweizMobil),
  ch.bav.seilbahnen-bundeskonzession (stations of the cable cars, © BAV).
- The network (places, edges) is read from app/src/main/java/de/aletschnavi/app/nav/Network.kt.

Writes: all pistes with their official numbers, the lifts, the winter walks, and the exact line of every edge of the
network (runs along the pistes, walks along the official winter walks, the train along the railway). Prints the time of
each run and walk from its line, and fails when an edge has no way down or its minutes in Network.kt are off.
"""
import glob, json, math, os, re, sys, collections, itertools
import xml.etree.ElementTree as ET
import numpy as np
from PIL import Image
import networkx as nx

OSM_GLOB, DEM_DIR, OFFICIAL, OUT = sys.argv[1:5]
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
NETWORK_KT = os.path.join(ROOT, 'app/src/main/java/de/aletschnavi/app/nav/Network.kt')

# ---------------------------------------------------------------- geometry
def lv95(lat, lon):
    """WGS84 to LV95, swisstopo's approximate formulas (about 1 m)."""
    p = (lat * 3600 - 169028.66) / 10000; l = (lon * 3600 - 26782.5) / 10000
    e = 2600072.37 + 211455.93 * l - 10938.51 * l * p - 0.36 * l * p ** 2 - 44.54 * l ** 3
    n = 1200147.07 + 308807.95 * p + 3745.25 * l ** 2 + 76.63 * p ** 2 - 194.56 * l ** 2 * p + 119.79 * p ** 3
    return e, n
def dist(a, b):
    ea, na = lv95(*a); eb, nb = lv95(*b); return math.hypot(ea - eb, na - nb)
def length(pts): return sum(dist(a, b) for a, b in zip(pts, pts[1:]))
def simplify(pts, tol=1.0):
    """Douglas-Peucker in metres, keeping the ends."""
    if len(pts) < 3: return pts
    E = [lv95(*p) for p in pts]
    keep = [False] * len(pts); keep[0] = keep[-1] = True
    stack = [(0, len(pts) - 1)]
    while stack:
        i, j = stack.pop(); (x1, y1), (x2, y2) = E[i], E[j]; dx, dy = x2 - x1, y2 - y1; L2 = dx * dx + dy * dy
        best, k = -1, -1
        for m in range(i + 1, j):
            x, y = E[m]
            t = 0 if L2 == 0 else max(0, min(1, ((x - x1) * dx + (y - y1) * dy) / L2))
            d = math.hypot(x - x1 - t * dx, y - y1 - t * dy)
            if d > best: best, k = d, m
        if best > tol: keep[k] = True; stack += [(i, k), (k, j)]
    return [p for p, f in zip(pts, keep) if f]

class DEM:
    def __init__(self, d):
        self.files = {tuple(map(int, os.path.basename(f).split('_')[2].split('-'))): f for f in glob.glob(os.path.join(d, '*_2_2056_5728.tif'))}
        self.cache = {}
    def zen(self, E, N):
        k = (int(E // 1000), int(N // 1000))
        if k not in self.cache:
            f = self.files.get(k)
            a = None if f is None else np.array(Image.open(f), dtype=np.float32)
            if a is not None: a[a < -1000] = np.nan
            self.cache[k] = a
        a = self.cache[k]
        if a is None: return float('nan')
        x = (E - k[0] * 1000 - 1) / 2.0; y = ((k[1] + 1) * 1000 - N - 1) / 2.0
        x0 = min(max(int(math.floor(x)), 0), 498); y0 = min(max(int(math.floor(y)), 0), 498)
        fx = min(max(x - x0, 0), 1); fy = min(max(y - y0, 0), 1); v = a[y0:y0 + 2, x0:x0 + 2]
        return float(v[0, 0] * (1 - fx) * (1 - fy) + v[0, 1] * fx * (1 - fy) + v[1, 0] * (1 - fx) * fy + v[1, 1] * fx * fy)
    def z(self, lat, lon): return self.zen(*lv95(lat, lon))
    def profile(self, pts, step=10.0):
        zs = []
        for a, b in zip(pts, pts[1:]):
            (e0, n0), (e1, n1) = lv95(*a), lv95(*b); k = max(1, int(math.hypot(e1 - e0, n1 - n0) // step))
            zs += [self.zen(e0 + (e1 - e0) * i / k, n0 + (n1 - n0) * i / k) for i in range(k)]
        return zs + [self.z(*pts[-1])]

# ---------------------------------------------------------------- the network of the app
SRC = open(NETWORK_KT, encoding='utf-8').read()
PLACES = {}
for m in re.finditer(r'Place\("(\w+)", listOf\(([^)]*)\), p\(([^)]*)\)(, hub = true)?\)', SRC):
    c = [float(x) for x in m.group(3).split(',')]
    PLACES[m.group(1)] = dict(names=[s.strip().strip('"') for s in m.group(2).split(',')], pts=[(c[i], c[i + 1]) for i in range(0, len(c), 2)], hub=bool(m.group(4)))
MAP = ''.join(re.findall(r'"([^"]*)"', SRC[SRC.index('const val MAP'):SRC.index('/** Winter walks')]))
EDGES = []
for e in [x.strip() for x in MAP.split(';') if x.strip()]:
    ids, way, mins = e.split(' '); a, b = re.split(r'<>|>', way)
    kind = 'TRAIN' if ids == '=' else 'WALK' if ids.startswith('~') else 'LIFT' if ids[0].isupper() else 'RUN'
    one = dict(kind=kind, ids=ids, groups=[g.split(',') for g in ids.split('/')], a=a, b=b, min=int(mins))
    EDGES += [one, dict(one, a=b, b=a)] if '<>' in way else [one]
def key(e): return f"{e['ids']} {e['a']}>{e['b']}"
SKIROUTES = {'1a', '1b', '16', '57', '79', '80', '83', '83a', '83b', '83c'}

# ---------------------------------------------------------------- OpenStreetMap
def load_osm():
    nodes, ways = {}, {}
    for f in sorted(glob.glob(OSM_GLOB)):
        for ev, el in ET.iterparse(f, events=('end',)):
            if el.tag == 'node': nodes[int(el.get('id'))] = (float(el.get('lat')), float(el.get('lon'))); el.clear()
            elif el.tag == 'way':
                ways[int(el.get('id'))] = ([int(c.get('ref')) for c in el if c.tag == 'nd'], {c.get('k'): c.get('v') for c in el if c.tag == 'tag'}); el.clear()
            elif el.tag == 'relation': el.clear()
    return nodes, ways
NODES, WAYS = load_osm()
dem = DEM(DEM_DIR)

# Official numbers where OpenStreetMap has none or another one, from the piste map 2026/27 of the Aletsch Arena:
# way id -> numbers, or (way id, piece between junctions) -> numbers.
FIX = {
    1157639424: ['21'], 1157639423: ['21'], (332047391, 0): ['21'],          # Biel: 21, not 54 (54 is Aletsch 2 below)
    102454612: ['15'], (102454613, 1): ['15'],                                # Blauseehang below the Blausee chairlift
    30841559: ['71b'], 473997351: ['18'], 332036894: ['18a'], 467634268: ['41c'],
    1147444735: ['42b'], 102454578: ['42'], 1508003043: ['44'], 467634272: ['76'], 1508000647: ['76a'],
    908204591: ['79'], (1253731766, 0): ['47a'], 1508000649: ['76a'],
}
SKIP_NAMES = ('Skiline', 'Funcross', 'Funslope', 'frühere', 'Blausee Trail')
def refs_of(t):
    r = t.get('ref') or t.get('piste:ref') or ''
    m = re.match(r'(\d+[a-z]?)(\s|$)', t.get('name', '') or '')
    if not r and m: r = m.group(1)
    return [x.strip() for x in r.split(';') if x.strip()]
def aletsch(pts):
    """The Aletsch Arena, without Belalp in the west and Bellwald in the east."""
    return sum(p[1] > 8.0 for p in pts) >= len(pts) * 0.5 and not all(p[1] > 8.148 for p in pts)
PISTE_WAYS = {}
for wid, (nds, t) in WAYS.items():
    if t.get('piste:type') != 'downhill' or t.get('area') == 'yes': continue
    if any(s in (t.get('name', '') or '') for s in SKIP_NAMES): continue
    nds = [n for n in nds if n in NODES]
    if len(nds) < 2 or not aletsch([NODES[n] for n in nds]): continue
    PISTE_WAYS[wid] = dict(nds=nds, tags=t, refs=refs_of(t), diff=t.get('piste:difficulty', ''),
                           tunnel=t.get('tunnel') == 'yes' or 'Tunnel' in (t.get('name', '') or ''))
Z = {}
for w in PISTE_WAYS.values():
    for n in w['nds']:
        if n not in Z: Z[n] = dem.z(*NODES[n])

# pieces between junctions
use = collections.Counter(n for w in PISTE_WAYS.values() for n in w['nds'])
JUNCTION = {n for n, c in use.items() if c > 1} | {w['nds'][i] for w in PISTE_WAYS.values() for i in (0, -1)}
SEGS = []
for wid, w in PISTE_WAYS.items():
    nds = w['nds']; cut = [0] + [i for i in range(1, len(nds) - 1) if nds[i] in JUNCTION] + [len(nds) - 1]
    for k, (a, b) in enumerate(zip(cut, cut[1:])):
        nodes = nds[a:b + 1]; pts = [NODES[n] for n in nodes]
        zs = dem.profile(pts)
        SEGS.append(dict(way=wid, k=k, nodes=nodes, refs=FIX.get((wid, k)) or FIX.get(wid) or w['refs'], diff=w['diff'],
                         tunnel=w['tunnel'], len=length(pts), up_f=max(zs) - zs[0], up_b=max(zs) - zs[-1], drop=zs[0] - zs[-1]))
def base(r): return re.sub(r'[a-z]+$', '', r)
# Ends of pistes that OpenStreetMap leaves a few metres short of the next piste (40 m at most): joined, downhill only.
GAPS = []
_ends = {w['nds'][i] for w in PISTE_WAYS.values() for i in (0, -1)}
_ends = {n for n in _ends if use[n] == 1}
_way_of = collections.defaultdict(set)
for wid, w in PISTE_WAYS.items():
    for n in w['nds']: _way_of[n].add(wid)
for u in _ends:
    best = None
    for v in Z:
        if v == u or _way_of[v] & _way_of[u]: continue
        if abs(NODES[v][0] - NODES[u][0]) > 0.0005 or abs(NODES[v][1] - NODES[u][1]) > 0.0007: continue
        d = dist(NODES[u], NODES[v])
        if d <= 40 and (best is None or d < best[1]): best = (v, d)
    if best:
        v, d = best
        if Z[v] <= Z[u] + 2: GAPS.append((u, v, d))
        if Z[u] <= Z[v] + 2: GAPS.append((v, u, d))

KNOWN = {r for s in SEGS for r in s['refs']}
def matches(own, ref):
    """A piece belongs to piste [ref]: by its number, or by the number without its letter where OSM has none with it."""
    return ref in own or (ref not in KNOWN and base(ref) in own)
def run_graph(choice):
    """
    The pistes of one choice: the way must ride each chosen piste in its order (a layer for each). Pieces of the chosen
    pistes cost half their length (the way keeps to them), pieces with no number 1.4 times, other pistes twice. Where
    OpenStreetMap knows a chosen piste by no piece, it is left out.
    """
    want = [c for c in choice if c in KNOWN or base(c) in KNOWN]
    k = len(want)
    G = nx.MultiDiGraph()
    def add(u, v, cost, **kw):
        for i in range(k + 1):
            G.add_edge((u, i), (v, i), cost=cost * (0.5 if any(matches(kw['own'], c) for c in want) else 1.4 if not kw['own'] else 2.0), **kw)
            if i < k and matches(kw['own'], want[i]): G.add_edge((u, i), (v, i + 1), cost=cost * 0.5, **kw)
    for i, s in enumerate(SEGS):
        if s['tunnel'] or s['up_f'] <= (40 if s['diff'] in ('freeride', 'expert') else 25):   # OSM draws pistes downhill: a bump is no wall
            add(s['nodes'][0], s['nodes'][-1], s['len'] + 30 * max(0, s['up_f'] - 3), seg=i, fwd=True, own=set(s['refs']))
        if not s['tunnel'] and s['drop'] <= 2 and s['up_b'] <= 4:   # against it only where it does not climb
            add(s['nodes'][-1], s['nodes'][0], s['len'] * 1.3 + 30 * s['up_b'], seg=i, fwd=False, own=set(s['refs']))
    for u, v, d in GAPS:
        for i in range(k + 1): G.add_edge((u, i), (v, i), cost=3 * d, seg=None, gap=True, own=set())
    return G, k
def near_nodes(pt, r):
    return [(n, d) for n in Z if abs(NODES[n][0] - pt[0]) < r / 100000 and abs(NODES[n][1] - pt[1]) < r / 70000 for d in [dist(pt, NODES[n])] if d <= r]

PLACE_Z = {k: [dem.z(*q) for q in p['pts']] for k, p in PLACES.items()}
def run_path(e, choice, R=120):
    G, k = run_graph(choice)
    for q, zq in zip(PLACES[e['a']]['pts'], PLACE_Z[e['a']]):
        for n, d in near_nodes(q, R):
            if Z[n] <= zq + 8: G.add_edge(('S',), (n, 0), cost=3 * d, seg=None, pt=q)
    for q, zq in zip(PLACES[e['b']]['pts'], PLACE_Z[e['b']]):
        for n, d in near_nodes(q, R):
            if zq <= Z[n] + 8: G.add_edge((n, k), ('T',), cost=3 * d, seg=None, pt=q)
    path = nx.shortest_path(G, ('S',), ('T',), weight='cost')
    pts, pieces = [], []
    for u, v in zip(path, path[1:]):
        d = min(G[u][v].values(), key=lambda x: x['cost'])
        if d['seg'] is None:
            line = [NODES[u[0]], NODES[v[0]]] if d.get('gap') else [d['pt'], NODES[v[0]]] if u == ('S',) else [NODES[u[0]], d['pt']]
            pieces.append(([], 'link', length(line)))
        else:
            s = SEGS[d['seg']]; nodes = s['nodes'] if d['fwd'] else s['nodes'][::-1]
            line = [NODES[n] for n in nodes]; pieces.append((s['refs'], s['diff'], s['len']))
        pts += line if not pts else line[1:]
    return pts, pieces

def run_minutes(pieces):
    t = 0.0
    for refs, diff, L in pieces:
        v = 250 if '79' in refs else 180 if (set(refs) & SKIROUTES or diff in ('freeride', 'expert')) else 230 if diff == 'advanced' else 250
        t += L / v
    return max(2, round(t))

# ---------------------------------------------------------------- winter walks: the official ones of SchweizMobil
TRAILS = []
for f in json.load(open(os.path.join(OFFICIAL, 'ch.astra.winterwanderwege.json'))):
    pts = []
    for part in f['geometry']['coordinates']:
        for c in part:
            p = (round(c[1], 6), round(c[0], 6))
            if not pts or pts[-1] != p: pts.append(p)
    TRAILS.append(dict(name=f['properties']['namer'], nr=f['properties']['nrr'], minutes=f['properties']['zeitstzir'], pts=pts))
def din(L, up, down):
    """Minutes on foot (DIN 33466, as SchweizMobil times its winter walks): 4 km/h, 300 m up and 500 m down an hour."""
    h = L / 4000 * 60; v = up / 300 * 60 + down / 500 * 60
    return max(h, v) + min(h, v) / 2
def climb(pts):
    zs = dem.profile(pts, 20.0); zs = [z for z in zs if z == z]
    up = sum(max(0, b - a) for a, b in zip(zs, zs[1:])); down = sum(max(0, a - b) for a, b in zip(zs, zs[1:]))
    return up, down
def walk_path(e):
    best = None
    for tr in TRAILS:
        P = tr['pts']
        for qa in PLACES[e['a']]['pts']:
            ia = min(range(len(P)), key=lambda i: dist(P[i], qa))
            for qb in PLACES[e['b']]['pts']:
                ib = min(range(len(P)), key=lambda i: dist(P[i], qb))
                if ia == ib: continue
                cost = dist(P[ia], qa) + dist(P[ib], qb)
                if best is None or cost < best[0]:
                    sec = P[min(ia, ib):max(ia, ib) + 1]
                    best = (cost, tr['name'], [qa] + (sec if ia < ib else sec[::-1]) + [qb])
    return best

# ---------------------------------------------------------------- the railway in the valley
RAIL = nx.Graph()
for wid, (nds, t) in WAYS.items():
    if t.get('railway') in ('rail', 'narrow_gauge') and t.get('service') not in ('yard', 'siding', 'spur'):
        nds = [n for n in nds if n in NODES]
        for u, v in zip(nds, nds[1:]): RAIL.add_edge(u, v, len=dist(NODES[u], NODES[v]))
def rail_path(e):
    def nearest(q): return min(RAIL.nodes, key=lambda n: dist(NODES[n], q))
    qa = PLACES[e['a']]['pts'][-1]; qb = PLACES[e['b']]['pts'][-1]     # the last point of a station is its stop of the train
    path = nx.shortest_path(RAIL, nearest(qa), nearest(qb), weight='len')
    return [qa] + [NODES[n] for n in path] + [qb]

# ---------------------------------------------------------------- lifts: OpenStreetMap, with the stations of BAV where it has them
OSM_CODE = {'A2': None, 'R2': 'R1', 'Z1': 'Z'}   # OSM refs that differ from the status page
LIFT_LINES = {}
for wid, (nds, t) in WAYS.items():
    if 'aerialway' not in t or t['aerialway'] in ('station', 'pylon', 'goods', 'zip_line'): continue
    pts = [NODES[n] for n in nds if n in NODES]
    if len(pts) < 2: continue
    name = t.get('name', ''); code = t.get('ref', '')
    if code == 'A2' and pts[0][0] < 46.3575: code = 'A1'                       # Mörel - Ried-Mörel is A1
    code = OSM_CODE.get(code, code) if code in OSM_CODE and code != 'A2' else code
    if not code:
        code = {'Riederfurka': 'B', 'Golmenegg': 'F', 'Bättmer-Hitta': 'Q1', 'Blätz': 'Y'}.get(name, '')
    LIFT_LINES.setdefault(code or f'?{wid}', dict(name=name, kind=t['aerialway'], pts=pts))
for wid, (nds, t) in WAYS.items():
    if t.get('railway') == 'funicular' and 'Alpmatten' in t.get('name', ''):
        pts = [NODES[n] for n in nds if n in NODES]
        q = LIFT_LINES.setdefault('Q', dict(name='Schräglift Alpmatten', kind='funicular', pts=[]))
        for p in pts:
            if p not in q['pts']: q['pts'].append(p)
if 'Q' in LIFT_LINES: LIFT_LINES['Q']['pts'].sort(key=lambda p: p[0])
# The Moosfluh gondola runs in two sections since its renewal, with a station at Blausee (BAV 72.157 and 72.158).
if 'E' in LIFT_LINES: LIFT_LINES['E']['pts'] = [(46.38119, 8.03970), (46.39008, 8.04493), (46.39034, 8.04506), (46.39584, 8.04831)]
# Stations of the cable cars with a federal licence (BAV): the ends of the lines move onto them.
BAV = [f for f in json.load(open(os.path.join(OFFICIAL, 'ch.bav.seilbahnen-bundeskonzession.json'))) if 'stationstyp' in f['properties']]
STATIONS = [(f['geometry']['coordinates'][1], f['geometry']['coordinates'][0]) for f in BAV]
for code, l in LIFT_LINES.items():
    for i in (0, -1):
        s = min(STATIONS, key=lambda q: dist(q, l['pts'][i]))
        if dist(s, l['pts'][i]) < 30: l['pts'][i] = s
def lift_path(e):
    code = next((c for c in e['groups'][0] if c in LIFT_LINES), None)
    if code is None: return None
    P = LIFT_LINES[code]['pts']
    ia = min(range(len(P)), key=lambda i: min(dist(P[i], q) for q in PLACES[e['a']]['pts']))
    ib = min(range(len(P)), key=lambda i: min(dist(P[i], q) for q in PLACES[e['b']]['pts']))
    sec = P[min(ia, ib):max(ia, ib) + 1]
    return sec if ia < ib else sec[::-1]

# ---------------------------------------------------------------- all edges
def r5(p): return [round(p[0], 6), round(p[1], 6)]
out_edges, bad, PATHS, COMPUTED = [], [], [], []
print('edge                                       line m   min (Network.kt)  how')
for e in EDGES:
    k = key(e)
    if e['kind'] == 'RUN':
        variants, seen, mins, how = [], {}, [], []
        for choice in itertools.islice(itertools.product(*e['groups']), 32):
            try: pts, pieces = run_path(e, list(choice))
            except nx.NetworkXNoPath: bad.append(f'{k} {choice}: no way down'); continue
            za, zb = dem.z(*pts[0]), dem.z(*pts[-1])
            if zb >= za: bad.append(f'{k}: ends higher ({za:.0f} -> {zb:.0f})')
            named = [c for c in choice if any(c in p[0] or base(c) in {base(r) for r in p[0]} for p in pieces)]
            sig = tuple(map(tuple, pts))
            if sig not in seen:
                seen[sig] = len(PATHS); PATHS.append([r5(p) for p in simplify(pts, 1.0)])
                mins.append(run_minutes(pieces))
                how.append(f"[{','.join(choice)}] {length(pts):.0f} m {run_minutes(pieces)}': " + ' > '.join(f"{','.join(p[0]) or '-'}:{p[2]:.0f}" for p in pieces if p[1] != 'link'))
            variants.append([list(choice), seen[sig]])
        if not variants: continue
        L = length([tuple(p) for p in PATHS[variants[0][1]]]); m = round(sum(mins) / len(mins))
        how = '\n      '.join(how)
    elif e['kind'] == 'WALK':
        cost, name, pts = walk_path(e)
        up, down = climb(pts); L = length(pts); m = round(din(L, up, down)); how = f'{name} (+{up:.0f} -{down:.0f} m)'
        if cost > 150: bad.append(f'{k}: {cost:.0f} m off the trail')
    elif e['kind'] == 'TRAIN':
        pts = rail_path(e); L = length(pts); m = e['min']; how = 'railway'
    else:
        pts = lift_path(e)
        if pts is None: bad.append(k + ': no line'); continue
        L = length(pts); m = e['min']; how = 'lift'
        for end, place in ((pts[0], e['a']), (pts[-1], e['b'])):
            d = min(dist(end, q) for q in PLACES[place]['pts'])
            if d > 30: bad.append(f'{k}: station {d:.0f} m from {place}')
    COMPUTED.append((e, m))
    flag = '' if m == e['min'] else f'   <-- {m}'
    if e['kind'] in ('RUN', 'WALK') and m != e['min']: bad.append(f'{k}: {e["min"]} min in Network.kt, {m} from its line')
    print(f'{k:42} {L:6.0f} {e["min"]:4}{flag}  {how}')
    if e['kind'] == 'RUN': out_edges.append(dict(e=k, v=variants))
    else: PATHS.append([r5(p) for p in simplify(pts, 1.0)]); out_edges.append(dict(e=k, v=[[[], len(PATHS) - 1]]))

pistes = []
for wid, w in sorted(PISTE_WAYS.items()):
    segs = [s for s in SEGS if s['way'] == wid]
    # pieces with other numbers than the way (FIX by piece) are written on their own
    groups = []
    for s in segs:
        if groups and groups[-1][0] == s['refs']: groups[-1][1].extend(s['nodes'][1:])
        else: groups.append((s['refs'], list(s['nodes'])))
    for refs, nodes in groups:
        pistes.append(dict(refs=refs, diff=w['diff'], pts=[r5(p) for p in simplify([NODES[n] for n in nodes], 1.0)]))
# The lifts of the status page by their code; other lifts in the box only where swissTLM3D has them too (the cable cars of
# Belalp, Bellwald and Fieschertal), named as there; children's carpets and lifts gone since are left out.
CODES = set('A1 A2 A3 B C D1 D2 E F G H1 H2 H3 I1 J1 J2 K L1 L2 M N O P Q Q1 R1 S1 S2 T1 T2 U W X Y Z'.split())
TLM = json.load(open(os.path.join(OFFICIAL, 'ch.swisstopo.swisstlm3d-uebrigerverkehr.json')))
def tlm_name(pts):
    for f in TLM:
        cs = [(c[1], c[0]) for part in f['geometry']['coordinates'] for c in part]
        ends = (cs[0], cs[-1])
        if min(dist(pts[0], ends[0]) + dist(pts[-1], ends[1]), dist(pts[0], ends[1]) + dist(pts[-1], ends[0])) < 60: return f['properties']['name'] or ''
    return None
lifts = {c: dict(name=l['name'], kind=l['kind'], pts=[r5(p) for p in l['pts']]) for c, l in sorted(LIFT_LINES.items()) if c in CODES}
others = []
for c, l in sorted(LIFT_LINES.items()):
    if c in CODES: continue
    n = tlm_name(l['pts'])
    if n is not None: others.append(dict(name=l['name'] or n, pts=[r5(p) for p in l['pts']]))
# The official winter walks share their ways: each piece of way once, joined into lines (for the map).
def walk_network():
    k = lambda p: (round(p[0], 5), round(p[1], 5))
    adj, pieces = collections.defaultdict(set), set()
    for t in TRAILS:
        ps = [k(p) for p in t['pts']]
        for a, b in zip(ps, ps[1:]):
            if a != b: pieces.add((min(a, b), max(a, b))); adj[a].add(b); adj[b].add(a)
    used, lines = set(), []
    def follow(a, b):
        line = [a, b]; used.add((min(a, b), max(a, b)))
        while len(adj[b]) == 2:
            n = next(x for x in adj[b] if x != line[-2])
            if (min(b, n), max(b, n)) in used: break
            used.add((min(b, n), max(b, n))); line.append(n); b = n
        return line
    for a in list(adj):
        if len(adj[a]) != 2:
            for b in adj[a]:
                if (min(a, b), max(a, b)) not in used: lines.append(follow(a, b))
    for a, b in sorted(pieces):
        if (a, b) not in used: lines.append(follow(a, b))
    return lines
walks = [dict(name='', pts=[r5(p) for p in simplify(line, 1.0)]) for line in walk_network()]
json.dump(dict(source='OpenStreetMap contributors (ODbL), swisstopo, ASTRA/SchweizMobil, BAV; Dec 2026',
               pistes=pistes, lifts=lifts, others=others, walks=walks, edges=out_edges, paths=PATHS), open(OUT, 'w'), ensure_ascii=False, separators=(',', ':'))
print(f'\n{len(pistes)} pistes, {len(lifts)} lifts (+{len(others)} others: {[o["name"] for o in others]}), {len(walks)} walks, {len(out_edges)} edges -> {OUT} ({os.path.getsize(OUT) // 1024} KB)')
if os.environ.get('WRITE_MINUTES'):
    new = {key(e): m for e, m in COMPUTED}
    def fix(match):
        ids, way, mins = match.group(1), match.group(2), match.group(3)
        a, b = re.split(r'<>|>', way)
        m = new.get(f'{ids} {a}>{b}')
        return f'{ids} {way} {m if m is not None and "<>" not in way else mins}'
    body = SRC[SRC.index('const val MAP'):SRC.index('/** Winter walks')]
    body2 = re.sub(r'([^\s";]+) (\w+(?:<>|>)\w+) (\d+)', fix, body)
    open(NETWORK_KT, 'w', encoding='utf-8').write(SRC.replace(body, body2))
    print('minutes written to Network.kt')
    bad = [b for b in bad if 'min in Network.kt' not in b]
if bad:
    print('\nPROBLEMS'); [print('  ' + b) for b in bad]; sys.exit(1)
