"""Where the meshes, letters and raindrops of Grandma's House go."""
def m(name, x, y, z, yaw=0, scale=1, pitch=0, **motion):
    e = {'mesh': 'grandma/' + name, 'pos': [x, y, z], 'yaw': yaw}
    if pitch: e['pitch'] = pitch
    if scale != 1: e['scale'] = scale
    if motion: e['motion'] = motion
    return e
def t(text, x, y, z, yaw, size, color, outline='#2b2440', style='marker', **k): return {'text': text, 'pos': [x, y, z], 'yaw': yaw, 'size': size, 'style': style, 'color': color, 'outline': outline, 'depth': .14, **k}
SCENERY = [
    # living room
    m('cat_bed', 19.5, 8, 42.7), m('cat', 19.5, 8.35, 42.7, -80, type='bob', height=.05, seconds=4.6), m('rocking_chair', 19.4, 8.06, 63.4, 140, type='swing', axis='x', degrees=2.6, seconds=3.4, pivot=[0, 12, 0]), m('chair_feet', 19.4, 8, 63.4, 90),
    m('teapot', 29.0, 12, 49.7, 0), m('teacup', 27.0, 12, 51.6, 40, .9), m('teacup', 31.9, 12, 48.2, 120, .9), m('spectacles', 32.6, 14, 51.6, 170, .8), m('lampshade', 45.5, 16.2, 56.5), m('yarn_red', 36.4, 8.06, 52.6, 200), m('needles', 36.4, 9.0, 52.6, 40), m('yarn_mustard', 26.6, 8, 44.6, 90, .9), m('yarn_teal', 25.4, 13, 58.4, 80, .8),
    m('bunting', 16.45, 23.2, 47.2, 90), m('track', 45.5, 8.06, 65.5), m('train', 45.5, 8.06, 65.5, type='spin', degrees_per_second=-26), m('pendant_mustard', 30.5, 24, 53.5), m('portrait_2', 45.5, 15, 39.02, 0), m('portrait_0', 34.5, 19.4, 39.02, 0, .85),
    m('doily', 24.0, 14.02, 58.0), m('doily', 40.0, 14.02, 58.0), m('doily', 35.5, 19.08, 41.6, 0, 1.3), m('doily', 29.0, 12.02, 49.7, 0, 1.5),
    # hall
    m('doily', 55.6, 12.03, 65.3, 0, .9),     m('pendulum', 58.4, 25.9, 44.5, -90, type='swing', axis='z', degrees=8, seconds=2), m('clock_face', 61.04, 30.5, 44.5, -90), m('clock_crown', 60.5, 35, 44.5, -90, .8), m('bunting', 61.5, 22.7, 39.3), m('yarn_red', 57.6, 8, 60.0, 20, .9), m('portrait_1', 73.98, 17, 57.5, 90), m('portrait_2', 73.98, 21.5, 52.5, 90, .8), m('portrait_0', 54.02, 14, 64.5, -90), m('knob', 63.0, 13.2, 70.95, 180, 1.1),
    m('pendant_red', 66.5, 24.8, 60.5, scale=1.1), m('pendant_red', 57.5, 24.8, 55.5, scale=1.1),
    # kitchen
    m('kettle', 14.4, 13, 29.2, 90), m('bowl', 23.2, 13, 28.4, 0), m('rolling_pin', 25.5, 13, 25.8, 0, .9), m('pie', 17.6, 14, 12.1, 0, .8), m('pie', 27.6, 13, 27.4, 0), m('teacup', 13.6, 13, 21.6, 60), m('pendant_teal', 25.5, 22, 26.5), m('knob', 21.5, 13, 43.05, 0),
    # dining room
    m('doily', 60.8, 13.02, 13.1, 0, .95), m('doily', 65.4, 13.02, 13.1), m('gramophone', 65.4, 13, 13.0, 0), m('chandelier', 64, 16.9, 23), *[m('teacup', x, 13.05, z, y, .7) for x, z, y in ((62.4, 20.3, 30), (62.4, 26.4, 200), (66.3, 20.6, 140), (65.6, 18.6, 80))], m('portrait_0', 54.02, 13.5, 24.0, -90), m('portrait_1', 54.02, 14.5, 28.2, -90), m('portrait_2', 54.02, 13.5, 32.4, -90),
    # sewing room
    m('sewing_machine', 89.6, 13, 14.7), m('button_red', 94.5, 8.06, 22.7), m('button_teal', 97.0, 8.02, 20.3, 0, .8), m('button_mustard', 83.6, 8.06, 23.0, 0, 1.1), m('button_teal', 98.8, 11.1, 18.1, 0, .7), m('button_red', 101.0, 8.9, 20.2, 0, .8, 70), m('scissors', 97.6, 8.02, 26.6, 70, .9), m('dress_form', 99.4, 8, 24.6, 90), m('yarn_teal', 86.4, 8, 26.9, 0), m('yarn_mustard', 83.0, 14, 14.4, 100, .8), m('pendant_pink', 90, 22, 22.5),
    # bathroom
    m('duck', 98.9, 11.55, 40.6, 150, .95, type='bob', height=.1, seconds=3.2), m('pendant_teal', 88, 22, 41),
    # bedroom
    m('slipper', 83.4, 8.06, 54.6, 90), m('slipper', 83.9, 8.06, 57.0, 90), m('alarm_clock', 100.7, 13, 51.0, 20, .9), m('doily', 100.5, 13.02, 69.3, 0, 1.1), m('lampshade', 100.5, 14.3, 69.5, 0, .72), m('teacup', 99.2, 13, 69.0, 0, .8), m('yarn_red', 95.2, 8, 57.6, 130, .8), m('pendant_mustard', 92, 22, 60),
    # attic
    m('rocking_horse', 63.6, 24, 35.0, -90), m('portrait_1', 78.6, 24.2, 27.02, 0, .9), m('yarn_mustard', 85.3, 24, 33.2, 60), m('button_red', 91.5, 24.02, 36.0), m('dress_form', 76.4, 24, 41.0, 0), m('yarn_red', 98.4, 24, 41.0 - 1.2, 0, .8)]
TEXTS = [t('HOME', 17.05, 20.9, 53.5, -90, 1.15, '#c0392f', '#7a1f1a'), t('SWEET', 17.05, 19.7, 53.5, -90, 1.0, '#1f8a86', '#0f4d4b'), t('HOME', 17.05, 18.55, 53.5, -90, 1.15, '#c0392f', '#7a1f1a'),
         t('EAT SOMETHING', 23.5, 20.0, 35.95, 180, 1.05, '#c0392f'), t('MISC.', 73.5, 25.8, 30.05, 0, 1.0, '#f2ead6'), t('BUTTONS', 99.0, 17.0, 31.95, 180, .8, '#dfa22c')]
def rain():
    import map_grandma as M; out = []
    for wall, a0, a1, y0, y1 in M.WINDOWS:
        h = y1 - y0 + 1; n = max(1, -(-(a1 - a0 + 1) // h)); w = (a1 - a0 + 1) / n
        for i in range(n): c = a0 + w * (i + .5); out.append(m('raindrops', *{'north': (c, y0, 10.62), 'south': (c, y0, 72.38), 'west': (10.62, y0, c), 'east': (104.38, y0, c)}[wall], {'north': 0, 'south': 180, 'west': -90, 'east': 90}[wall], round(min(w, h) / 7, 3)))
    return out
def placed(): return {'scenery': SCENERY + rain(), 'texts': TEXTS}
