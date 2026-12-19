#!/usr/bin/env python3
"""
Sets for each place to eat in app/src/main/assets/aletsch_food.json the station it belongs to and how far it lies from it:
the nearest place of the network (Network.kt; no meeting point of runs), straight-line metres.
Usage: python3 tools/food_places.py
"""
import json, math, os, re
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SRC = open(os.path.join(ROOT, 'app/src/main/java/de/aletschnavi/app/nav/Network.kt'), encoding='utf-8').read()
PLACES = {}
for m in re.finditer(r'Place\("(\w+)", listOf\(([^)]*)\), p\(([^)]*)\)(, hub = true)?\)', SRC):
    if m.group(4): continue
    c = [float(x) for x in m.group(3).split(',')]
    PLACES[m.group(1)] = [(c[i], c[i + 1]) for i in range(0, len(c), 2)]
def dist(a, b):
    p1, p2 = math.radians(a[0]), math.radians(b[0]); dl = math.radians(b[1] - a[1])
    h = math.sin((p2 - p1) / 2) ** 2 + math.cos(p1) * math.cos(p2) * math.sin(dl / 2) ** 2
    return 2 * 6371000 * math.asin(math.sqrt(h))
path = os.path.join(ROOT, 'app/src/main/assets/aletsch_food.json')
d = json.load(open(path, encoding='utf-8'))
for f in d['food']:
    k, m = min(((k, min(dist((f['lat'], f['lon']), q) for q in pts)) for k, pts in PLACES.items()), key=lambda x: x[1])
    if (k, round(m)) != (f['place'], f['meters']): print(f"{f['name']}: {f['place']} {f['meters']} m -> {k} {round(m)} m")
    f['place'], f['meters'] = k, round(m)
json.dump(d, open(path, 'w', encoding='utf-8'), ensure_ascii=False, separators=(',', ':'))
