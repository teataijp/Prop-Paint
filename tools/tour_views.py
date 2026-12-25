"""Writes the design views of every map for the real-client tours: tour_views.py   (src/dev/resources/tour_views/<map>.txt, first line: the first hider's spawn; then name, eye, target, field of view)"""
import importlib, json, os, sys
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__))); sys.path[:0] = [ROOT + '/tools/assets', ROOT + '/tools/mesh', ROOT + '/tools/preview', ROOT + '/tools']
OUT = ROOT + '/src/dev/resources/tour_views'; os.makedirs(OUT, exist_ok=True)
for name, mod in dict(closing_time='map_closing_time', detention='map_detention', grandmas_house='grandma_rooms', museum='map_museum', last_ride='map_ride').items():
    if not os.path.exists('%s/tools/assets/%s.py' % (ROOT, mod)): continue
    m = importlib.import_module(mod); views = m.VIEWS
    with open('%s/%s.txt' % (OUT, name), 'w') as f:
        f.write('spawn %s %s %s\n' % tuple(json.load(open('%s/src/main/resources/data/paintedprophunt/paintedprophunt_maps/%s/map.json' % (ROOT, name)))['spawns']['hiders'][0]['pos']))
        for k, v in views.items():
            if len(v) >= 6 and all(isinstance(x, (int, float)) for x in v[:6]): f.write(' '.join([k] + ['%.2f' % x for x in (list(v) + [70])[:7]]) + '\n')
    print(name, len(views))
