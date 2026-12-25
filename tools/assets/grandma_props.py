"""Where the few meshes and the one text of Grandma's House go. The scale of each piece brings it to its true size at 1 block = 10 cm."""
def m(name, x, y, z, yaw=0, scale=1, **motion):
    e = {'mesh': 'grandma/' + name, 'pos': [x, y, z], 'yaw': yaw}
    if scale != 1: e['scale'] = scale
    if motion: e['motion'] = motion
    return e
SCENERY = [
    m('cat', 19.6, 12.06, 65, -90, .8, type='bob', height=.04, seconds=4.6), m('lampshade', 15.5, 23.012, 72.5, 0, .85), m('pendant', 35, 32, 59),
    m('teapot', 29.2, 15.012, 30.2, 0, .62), m('teacup', 21.6, 15.012, 30.6, 30), m('teacup', 26.0, 15.012, 30.8, -30), m('egg_cup', 23.6, 15.012, 31.1), m('kettle', 33.5, 17.012, 14.6, 0, .9), m('pendant', 35, 32, 27), m('portrait_2', 12.02, 19, 34, -90, 1.3),
    m('sewing_machine', 70.2, 15.012, 16.2, 0, .52), m('yarn', 33.4, 8.005, 71.0, 200, .6), m('yarn_teal', 33.0, 8.005, 67.6, 20, .6), m('teacup', 28.6, 11.012, 70.2, 40), m('pendant', 72, 32, 26),
    m('pendulum', 61.6, 23.785, 50.5, -90, .78, type='swing', axis='z', degrees=8, seconds=2), m('dial', 63.99, 27.5, 50.5, -90), m('knob', 68.4, 17.6, 75.985, 180), m('portrait', 83.98, 18, 49, 90, 1.3), m('pendant', 72, 32, 64),
    m('duck', 105.5, 14.004, 23.5, 90, .4), m('pendant', 103, 32, 28),
    m('slipper', 97.0, 8.012, 67.2, 180, .62) , m('slipper', 98.6, 8.012, 67.2, 180, .62), m('lampshade', 117.5, 14.012, 44.5, 0, .5), m('alarm_clock', 116, 14.012, 43.2, 90, .5), m('pendant', 92, 32, 58), m('portrait_1', 119.98, 23.5, 57, 90, 1.3)]
TEXTS = [{'text': t, 'pos': [51.93, y, 50], 'yaw': 90, 'size': 1.6, 'style': 'marker', 'color': c, 'outline': '#2b2440', 'depth': .12, 'both_sides': False} for t, y, c in (('HOME', 27.6, '#c0392f'), ('SWEET', 25.5, '#1f8a86'), ('HOME', 23.4, '#c0392f'))]
def placed(): return {'scenery': SCENERY, 'texts': TEXTS}
