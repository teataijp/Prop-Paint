"""Where the few meshes and the one text of Grandma's House go. The scale of each piece brings it to its true size at 1 block = 10 cm."""
def m(name, x, y, z, yaw=0, scale=1, **motion):
    e = {'mesh': 'grandma/' + name, 'pos': [x, y, z], 'yaw': yaw}
    if scale != 1: e['scale'] = scale
    if motion: e['motion'] = motion
    return e
SCENERY = [
    m('cat', 19.6, 12.08, 65, -90, .8, type='bob', height=.04, seconds=4.6), m('lampshade', 15.5, 23.7, 72.5, 0, .85), m('pendant', 35, 32, 59),
    m('teapot', 26.5, 15.02, 29, 0, .62), m('teacup', 23.6, 15.02, 30.6, 30), m('teacup', 29.6, 15.02, 30.6, -30), m('egg_cup', 25.6, 15.02, 31.1), m('kettle', 33.5, 17.02, 14.6, 0, .9), m('pendant', 35, 32, 27),
    m('sewing_machine', 71.5, 15.02, 16.2, 0, .52), m('scissors', 75.6, 15.02, 17, 0, .33), m('yarn', 67.6, 8.02, 22, 0, .6), m('pendant', 72, 32, 26),
    m('pendulum', 61.6, 23.9, 50.5, -90, .78, type='swing', axis='z', degrees=8, seconds=2), m('dial', 64.02, 27.5, 50.5, -90), m('knob', 68.4, 17.6, 75.97, 180), m('portrait', 83.98, 18, 49, 90, 1.3), m('pendant', 72, 32, 64),
    m('duck', 101.5, 12.72, 20, 120, .36, type='bob', height=.05, seconds=3.2), m('pendant', 103, 32, 28),
    m('slipper', 97.0, 8.02, 67.2, 180, .62) , m('slipper', 98.6, 8.02, 67.2, 180, .62), m('lampshade', 117.5, 14.6, 44.5, 0, .5), m('alarm_clock', 116, 14.02, 43.2, 90, .5), m('pendant', 92, 32, 58)]
TEXTS = [{'text': t, 'pos': [51.93, y, 50], 'yaw': 90, 'size': 1.6, 'style': 'marker', 'color': c, 'outline': '#2b2440', 'depth': .12, 'both_sides': False} for t, y, c in (('HOME', 27.6, '#c0392f'), ('SWEET', 25.5, '#1f8a86'), ('HOME', 23.4, '#c0392f'))]
def placed(): return {'scenery': SCENERY, 'texts': TEXTS}
