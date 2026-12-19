#!/usr/bin/env python3
"""
Builds the terrain of the Aletsch Arena for the app: elevation and slope on a 10 m grid in the map's metres, and where
not to ride (protected areas, water, houses, data gaps).

Usage: python3 tools/terrain.py <dir of swissALTI3D 2 m tiles> <protected.json> app/src/main/assets/aletsch_map.json \
       app/src/main/assets/aletsch_terrain.bin app/src/main/assets/aletsch_protected.json [preview.png]

- swissALTI3D 2 m (© swisstopo), the tiles of data.geo.admin.ch, ch.swisstopo.swissalti3d, *_2_2056_5728.tif
- protected.json: geo.admin.ch identify of ch.bafu.wrz-wildruhezonen_portal, ch.pronatura.naturschutzgebiete,
  ch.bafu.bundesinventare-jagdbanngebiete (© BAFU, © Pro Natura) as GeoJSON
- aletsch_map.json: the base map of tools/osm_map.py (© OpenStreetMap contributors, ODbL)
"""
import glob, json, math, os, struct, sys
import numpy as np
from PIL import Image, ImageDraw

TILES, PROT, BASE, OUT, OUT_PROT = sys.argv[1:6]
PREVIEW = sys.argv[6] if len(sys.argv) > 6 else None

# The map's metres (app: map/MapData.kt, Proj): x east, y south, around 46.40 N, 8.06 E; metres of a degree on WGS84 there.
LAT0, LON0 = 46.40, 8.06
_P = math.radians(LAT0)
KX = 111412.84 * math.cos(_P) - 93.5 * math.cos(3 * _P) + 0.118 * math.cos(5 * _P)
KY = 111132.954 - 559.822 * math.cos(2 * _P) + 1.175 * math.cos(4 * _P)
CELL = 10.0

def lv95(lat, lon):
    """WGS84 to LV95, swisstopo's approximate formulas (about 1 m)."""
    p = (lat * 3600 - 169028.66) / 10000
    l = (lon * 3600 - 26782.5) / 10000
    e = 2600072.37 + 211455.93 * l - 10938.51 * l * p - 0.36 * l * p ** 2 - 44.54 * l ** 3
    n = 1200147.07 + 308807.95 * p + 3745.25 * l ** 2 + 76.63 * p ** 2 - 194.56 * l ** 2 * p + 119.79 * p ** 3
    return e, n

# 1. The tiles: the mean elevation of each 10 m cell.
files = sorted(glob.glob(os.path.join(TILES, '*_2_2056_5728.tif')))
keys = [os.path.basename(f).split('_')[2] for f in files]
ekm = [int(k.split('-')[0]) for k in keys]; nkm = [int(k.split('-')[1]) for k in keys]
E0, N1 = min(ekm) * 1000, (max(nkm) + 1) * 1000           # top left of the mosaic
cols = (max(ekm) + 1 - min(ekm)) * 100; rows = (max(nkm) + 1 - min(nkm)) * 100
elev = np.full((rows, cols), np.nan, np.float32)
for f, e_, n_ in zip(files, ekm, nkm):
    a = np.array(Image.open(f), dtype=np.float32)
    a[a < -1000] = np.nan
    r0 = (N1 - (n_ + 1) * 1000) // 10; c0 = (e_ * 1000 - E0) // 10
    elev[r0:r0 + 100, c0:c0 + 100] = a.reshape(100, 5, 100, 5).mean(axis=(1, 3))
print('mosaic', elev.shape, np.nanmin(elev), np.nanmax(elev))

# 2. The grid of the app: the box of the base map, 10 m cells.
base = json.load(open(BASE))
south, west, north, east = base['box']
x0 = math.floor((west - LON0) * KX); x1 = math.ceil((east - LON0) * KX)
y0 = math.floor((LAT0 - north) * KY); y1 = math.ceil((LAT0 - south) * KY)
W = int(math.ceil((x1 - x0) / CELL)); H = int(math.ceil((y1 - y0) / CELL))
xs = x0 + (np.arange(W) + 0.5) * CELL; ys = y0 + (np.arange(H) + 0.5) * CELL
X, Y = np.meshgrid(xs, ys)
lat = LAT0 - Y / KY; lon = LON0 + X / KX
E, N = lv95(lat, lon)
c = (E - E0) / 10 - 0.5; r = (N1 - N) / 10 - 0.5
c0 = np.floor(c).astype(int); r0 = np.floor(r).astype(int); fc = c - c0; fr = r - r0
ok = (c0 >= 0) & (r0 >= 0) & (c0 + 1 < cols) & (r0 + 1 < rows)
c0 = np.clip(c0, 0, cols - 2); r0 = np.clip(r0, 0, rows - 2)
def at(a, dr, dc): return a[r0 + dr, c0 + dc]
z = (at(elev, 0, 0) * (1 - fc) * (1 - fr) + at(elev, 0, 1) * fc * (1 - fr) + at(elev, 1, 0) * (1 - fc) * fr + at(elev, 1, 1) * fc * fr)
z[~ok] = np.nan
# Slope on the 10 m grid by Horn's method, as slope maps for avalanche terrain are made (snow smooths what is smaller).
zp = np.pad(z, 1, mode='edge')
a_, b_, c_ = zp[:-2, :-2], zp[:-2, 1:-1], zp[:-2, 2:]
d_, f_ = zp[1:-1, :-2], zp[1:-1, 2:]
g_, h_, i_ = zp[2:, :-2], zp[2:, 1:-1], zp[2:, 2:]
dzdx = ((c_ + 2 * f_ + i_) - (a_ + 2 * d_ + g_)) / (8 * CELL)
dzdy = ((g_ + 2 * h_ + i_) - (a_ + 2 * b_ + c_)) / (8 * CELL)
sl = np.degrees(np.arctan(np.hypot(dzdx, dzdy)))
nodata = np.isnan(z) | np.isnan(sl)
print('grid', W, H, 'no data', int(nodata.sum()))

# 3. Where not to ride, as masks on the grid.
def px(lat_, lon_): return ((lon_ - LON0) * KX - x0) / CELL, ((LAT0 - lat_) * KY - y0) / CELL
def mask(rings_by_poly, outline=False):
    im = Image.new('L', (W, H), 0); d = ImageDraw.Draw(im)
    for poly in rings_by_poly:
        for i, ring in enumerate(poly):
            pts = [px(la, lo) for (la, lo) in ring]
            if len(pts) >= 3: d.polygon(pts, fill=1 if i == 0 else 0, outline=(1 if outline and i == 0 else None))
    return np.array(im, dtype=bool)
def decode(a):
    out = []; y = x = 0
    for i in range(0, len(a), 2):
        y += a[i]; x += a[i + 1]; out.append((base['origin'][0] + y * base['unit'], base['origin'][1] + x * base['unit']))
    return out
forest = mask([[decode(r)] for r in base['areas']['forest']])
water = mask([[decode(r)] for r in base['areas']['water']], outline=True)
building = mask([[decode(r)] for r in base['areas']['building']], outline=True)
village = mask([[decode(r)] for r in base['areas']['village']])

prot = json.load(open(PROT))
zones = []
for f in prot['results']:
    g = f.get('geometry') or {}
    if g.get('type') not in ('Polygon', 'MultiPolygon'): continue
    polys = [g['coordinates']] if g['type'] == 'Polygon' else g['coordinates']
    p = f.get('properties', {})
    name = (p.get('wrz_name') or p.get('name') or p.get('label') or '').replace('  ', ' ')
    kind = {'ch.bafu.wrz-wildruhezonen_portal': 'Wildruhezone', 'ch.pronatura.naturschutzgebiete': 'Naturschutzgebiet',
            'ch.bafu.bundesinventare-jagdbanngebiete': 'Jagdbanngebiet'}.get(f['layerBodId'])
    if not kind: continue
    zones.append({'name': name.split(' (Nr.')[0], 'kind': kind, 'binding': p.get('bestimmung', 'R')[:1] == 'R' if kind == 'Wildruhezone' else True,
                  'polys': [[[(la, lo) for (lo, la) in ring] for ring in poly] for poly in polys]})
protected = mask([poly for z_ in zones for poly in z_['polys']])
print('zones', len(zones), [(z_['name'], z_['kind']) for z_ in zones])

# 4. The asset: header, then the elevation in decimetres above BASE metres as steps along each row (they pack small),
#    then the flags. The app works out the slope itself, the same way as above.
FOREST, WATER, BUILDING, PROTECTED, VILLAGE, NODATA = 1, 2, 4, 8, 16, 32
flags = (forest * FOREST | water * WATER | building * BUILDING | protected * PROTECTED | village * VILLAGE | nodata * NODATA).astype(np.uint8)
BASE = 500
dm = np.where(nodata, 0, np.round(np.nan_to_num(z) * 10) - BASE * 10).astype(np.int32)
assert dm.min() >= -32768 and dm.max() <= 32767
steps = np.diff(dm, axis=1, prepend=0)
assert np.abs(steps).max() < 32768
with open(OUT, 'wb') as o:
    o.write(b'ATRN'); o.write(struct.pack('<HHHfffH', 1, W, H, CELL, x0, y0, BASE))
    o.write(steps.astype('<i2').tobytes()); o.write(flags.tobytes())
print(OUT, os.path.getsize(OUT), 'bytes')

# The protected areas as lines for the map, delta-coded like the base map.
def enc(ring):
    out = []; py = px_ = 0
    for (la, lo) in ring:
        yy = round((la - base['origin'][0]) / base['unit']); xx = round((lo - base['origin'][1]) / base['unit'])
        out += [yy - py, xx - px_]; py, px_ = yy, xx
    return out
json.dump({'source': 'BAFU, Pro Natura via geo.admin.ch, Dez. 2026', 'origin': base['origin'], 'unit': base['unit'],
           'zones': [{'name': z_['name'], 'kind': z_['kind'], 'binding': z_['binding'], 'rings': [enc(ring) for poly in z_['polys'] for ring in poly[:1]]} for z_ in zones]},
          open(OUT_PROT, 'w'), ensure_ascii=False, separators=(',', ':'))
print(OUT_PROT, os.path.getsize(OUT_PROT), 'bytes')

if PREVIEW:
    # Hillshade with the slope classes of 30, 35, 40 and 45 degrees, the protected areas hatched red.
    zz = np.nan_to_num(z, nan=np.nanmean(z))
    gy, gx = np.gradient(zz, CELL)
    az, alt = math.radians(315), math.radians(45)
    slope = np.arctan(np.hypot(gx, gy)); aspect = np.arctan2(-gx, gy)
    shade = np.sin(alt) * np.cos(slope) + np.cos(alt) * np.sin(slope) * np.cos(az - aspect)
    rgb = np.dstack([np.clip(shade * 255, 0, 255)] * 3).astype(np.float32)
    for lo_, col in [(30, (240, 220, 0)), (35, (250, 150, 0)), (40, (230, 30, 30)), (45, (150, 40, 160))]:
        m = (sl >= lo_)
        rgb[m] = rgb[m] * 0.35 + np.array(col) * 0.65
    rgb[protected & ((np.indices((H, W)).sum(0) % 12) < 2)] = (200, 0, 0)
    rgb[water] = (120, 170, 220)
    Image.fromarray(rgb.astype(np.uint8)).save(PREVIEW)
    print('preview', PREVIEW)
