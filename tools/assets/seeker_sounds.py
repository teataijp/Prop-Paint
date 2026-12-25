#!/usr/bin/env python3
"""Rifle sounds, synthesised from scratch and layered. Writes mono ogg files to assets/paintedprophunt/sounds/rifle. `seeker_sounds.py plot <png>` draws them."""
import os, subprocess, sys
import numpy as np
from scipy.signal import butter, sosfilt

SR = 44100
OUT = os.path.join(os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__)))), 'src/main/resources/assets/paintedprophunt/sounds/rifle')

def t(d): return np.arange(int(d * SR)) / SR
def noise(d, r): return r.standard_normal(int(d * SR))
def filt(x, lo=None, hi=None, order=2):
    if lo: x = sosfilt(butter(order, lo, 'high', fs=SR, output='sos'), x)
    if hi: x = sosfilt(butter(order, hi, 'low', fs=SR, output='sos'), x)
    return x
def env(d, attack, decay): x = t(d); return np.minimum(1, x / attack) * np.exp(-x / decay)
def sweep(f0, f1, d, tau): x = t(d); f = f1 + (f0 - f1) * np.exp(-x / tau); return np.sin(2 * np.pi * np.cumsum(f) / SR)
def modes(d, fs, decays, amps, r):
    x = t(d); return sum(a * np.sin(2 * np.pi * f * x + r.uniform(0, 6.28)) * np.exp(-x / k) for f, k, a in zip(fs, decays, amps))
def mix(d, *layers):
    y = np.zeros(int(d * SR))
    for at, gain, x in layers:
        i = int(at * SR); x = x[:len(y) - i].copy(); f = min(len(x), int(.02 * SR)); x[-f:] *= np.linspace(1, 0, f); y[i:i + len(x)] += gain * x
    return y
def done(y, peak, drive=0):
    if drive: y = np.tanh(y / np.abs(y).max() * drive)
    n = int(.004 * SR); y[-n * 4:] *= np.linspace(1, 0, n * 4); y -= y.mean(); return y / np.abs(y).max() * peak

def shot(r, k):
    """A cork pop on top of a real thump: crack, body, wooden knock, short room of the desk."""
    d = 1.15
    crack = filt(noise(d, r), 1800, 9000) * env(d, .0004, .016)
    blast = filt(noise(d, r), 120, 2600) * env(d, .001, .07)
    thump = sweep(190 * k, 46, d, .035) * env(d, .001, .12)
    pop = sweep(1250 * k, 380, d, .018) * env(d, .001, .03)
    knock = modes(d, [310 * k, 520 * k, 870], [.05, .035, .02], [1, .7, .4], r)
    y = mix(d, (0, .9, crack), (0, 1.1, blast), (0, 1.5, thump), (.001, .8, pop), (.004, .5, knock))
    tail = filt(noise(d, r), 200, 1700) * env(d, .02, .24) * .16
    y += tail
    for at, g, hi in ((.043, .28, 3000), (.081, .2, 2200), (.127, .15, 1700), (.19, .1, 1200), (.27, .06, 900)): y += mix(d, (at, g, filt(y[:int(.3 * SR)], None, hi)))
    return done(y, .93, 2.2)
def tick(r, f, d=.12, hard=1.):
    return filt(noise(d, r), 1500, 8000) * env(d, .0003, .004) * hard + modes(d, [f, f * 1.71, f * 2.63, f * 3.9], [.022, .016, .01, .006], [.8, .6, .4, .25], r) + sweep(260, 150, d, .01) * env(d, .001, .015) * .5
def slide(r, d, f0, f1):
    x = t(d); n = noise(d, r); a = filt(n, f0, f0 * 3); b = filt(n, f1, f1 * 3); m = x / d
    grit = 1 + .5 * np.sin(2 * np.pi * 63 * x + 3 * m) ** 3
    return (a * (1 - m) + b * m) * np.sin(np.pi * np.minimum(1, m * 1.02)) ** .7 * grit
def bolt_open(r):
    d = .42; return done(mix(d, (0, .75, tick(r, 1450)), (.13, .5, slide(r, .17, 900, 1700)), (.30, .95, tick(r, 1050, hard=1.2)), (.305, .35, tick(r, 2300))), .72)
def bolt_close(r):
    d = .56; return done(mix(d, (0, .5, slide(r, .25, 1700, 850)), (.24, .9, tick(r, 1180, hard=1.2)), (.385, .8, tick(r, 1650)), (.392, .4, tick(r, 760))), .75)
def chamber(r):
    """A wax crayon clicks into place."""
    d = .2; return done(mix(d, (0, .5, slide(r, .05, 700, 1300)), (.05, 1, tick(r, 820)), (.054, .5, sweep(520, 300, .1, .02) * env(.1, .001, .02))), .55)
def casing(r, k):
    """Hollow little stick tumbling: three bounces, each quicker and softer."""
    d = .55; one = lambda f, g: g * (modes(.14, [f, f * 2.41, f * 4.1], [.03, .014, .007], [1, .5, .3], r) + filt(noise(.14, r), 2500, 9000) * env(.14, .0003, .003) * .5)
    return done(mix(d, (0, 1, one(1720 * k, 1)), (.15 * k, 1, one(1960 * k, .55)), (.25 * k, 1, one(1850 * k, .35)), (.31 * k, 1, one(2080 * k, .2))), .5)
def dry(r):
    d = .16; return done(mix(d, (0, 1, tick(r, 1900, hard=.8)), (.028, .5, tick(r, 1250, hard=.5))), .5)
def equip(r):
    d = .62; cloth = filt(noise(.34, r), 350, 2400) * np.sin(np.pi * t(.34) / .34) ** 1.6
    return done(mix(d, (0, .45, cloth), (.24, .8, tick(r, 900)), (.25, .5, modes(.2, [240, 410], [.05, .03], [1, .6], r)), (.42, .6, tick(r, 1500))), .6)

def all_():
    R = np.random.default_rng
    return {'shot1': shot(R(1), 1), 'shot2': shot(R(2), .94), 'shot3': shot(R(3), 1.06), 'bolt_open': bolt_open(R(4)), 'bolt_close': bolt_close(R(5)), 'chamber': chamber(R(6)),
            'casing1': casing(R(7), 1), 'casing2': casing(R(8), 1.12), 'casing3': casing(R(9), .9), 'dry': dry(R(10)), 'equip': equip(R(11))}

if __name__ == '__main__':
    s = all_()
    if sys.argv[1:2] == ['plot']:
        import matplotlib; matplotlib.use('Agg'); import matplotlib.pyplot as plt
        f, a = plt.subplots(len(s), 2, figsize=(12, 18))
        for (n, y), (l, q) in zip(s.items(), a): l.plot(np.arange(len(y)) / SR, y, lw=.4); l.set_title(n, fontsize=7); q.specgram(y, 512, SR, noverlap=384)
        f.tight_layout(); f.savefig(sys.argv[2], dpi=70)
    os.makedirs(OUT, exist_ok=True)
    for n, y in s.items():
        subprocess.run(['ffmpeg', '-v', 'error', '-y', '-f', 's16le', '-ar', str(SR), '-ac', '1', '-i', '-', '-map_metadata', '-1', '-fflags', '+bitexact', '-c:a', 'libvorbis', '-q:a', '4', os.path.join(OUT, n + '.ogg')],
                       input=(y * 32767).astype('<i2').tobytes(), check=True)
        print(n, round(len(y) / SR, 2), 's peak', round(float(np.abs(y).max()), 2), 'rms', round(float(np.sqrt((y ** 2).mean())), 3))
