#!/usr/bin/env python3
"""Original sounds of the remains module and the two sample taunts, synthesised from nothing. Needs numpy and ffmpeg with libvorbis.
Usage: python3 tools/assets/remains.py   (writes src/main/resources/assets/paintedprophunt_remains and samples/taunts)"""
import os, subprocess, struct, zlib
import numpy as np

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
RES = os.path.join(ROOT, 'src/main/resources/assets')
SR = 44100

def t(sec): return np.arange(int(SR * sec)) / SR
def env(x, a, d): return np.minimum(1, x / a) * np.exp(-np.maximum(0, x - a) / d)
def sweep(freq): return np.sin(2 * np.pi * np.cumsum(freq) / SR)
def band(x, lo, hi):
    f = np.fft.rfftfreq(len(x), 1 / SR); s = np.fft.rfft(x)
    s *= 1 / (1 + (lo / np.maximum(f, 1)) ** 4) / (1 + (f / hi) ** 4)
    return np.fft.irfft(s, len(x))
def put(out, x, at, gain=1.0):
    i = int(at * SR); n = min(len(x), len(out) - i); out[i:i + n] += x[:n] * gain
def save(path, x, peak=0.89):
    x = np.tanh(x * 1.3); x = x / np.max(np.abs(x)) * peak
    fade = int(SR * 0.012); x[-fade:] *= np.linspace(1, 0, fade)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    subprocess.run(['ffmpeg', '-v', 'error', '-y', '-f', 's16le', '-ar', str(SR), '-ac', '1', '-i', '-', '-c:a', 'libvorbis', '-q:a', '4',
                    '-map_metadata', '-1', '-fflags', '+bitexact', '-flags:a', '+bitexact', path], input=(x * 32767).astype('<i2').tobytes(), check=True)

def burst(seed):
    """Cork pop, wet splat, and a handful of paper chips raining down."""
    r = np.random.default_rng(seed); out = np.zeros(int(SR * 1.05)); k = 0.92 + 0.08 * seed
    x = t(0.02); put(out, band(r.standard_normal(len(x)), 900, 9000) * env(x, 0.0004, 0.004), 0, 1.1)                # snap
    x = t(0.17); put(out, sweep(150 * k + 620 * k * np.exp(-x / 0.022)) * env(x, 0.001, 0.045), 0.001, 1.25)           # cork
    x = t(0.30); put(out, sweep(52 + 60 * np.exp(-x / 0.05)) * env(x, 0.002, 0.08), 0.002, 0.9)                        # weight
    x = t(0.42); wob = 0.55 + 0.45 * np.sin(2 * np.pi * (31 + 6 * seed) * x + 3 * np.sin(2 * np.pi * 7 * x))
    put(out, band(r.standard_normal(len(x)), 280, 2300) * env(x, 0.006, 0.085) * wob, 0.018, 1.0)                      # splat
    for _ in range(4):                                                                                                # drops
        x = t(0.07); f = r.uniform(500, 1100); put(out, sweep(f + f * 0.9 * x / 0.07) * env(x, 0.002, 0.016), r.uniform(0.10, 0.34), r.uniform(0.12, 0.28))
    for _ in range(26):                                                                                               # chips
        x = t(0.028); lo = r.uniform(1500, 4200); at = 0.12 + r.gamma(2.0, 0.13)
        if at < 0.98: put(out, band(r.standard_normal(len(x)), lo, lo * 2.2) * env(x, 0.0006, r.uniform(0.003, 0.008)), at, r.uniform(0.10, 0.34) * np.exp(-at * 1.2))
    return out

def thud(seed):
    """A limp body meeting the floor: low thump, cloth, one bony knock."""
    r = np.random.default_rng(40 + seed); out = np.zeros(int(SR * 0.42)); k = 1 + 0.12 * seed
    x = t(0.24); put(out, sweep(58 * k + 85 * np.exp(-x / 0.02)) * env(x, 0.002, 0.055), 0, 1.2)
    x = t(0.30); put(out, band(r.standard_normal(len(x)), 120, 900) * env(x, 0.003, 0.045), 0, 0.9)
    x = t(0.05); put(out, sweep(np.full(len(x), 410 * k)) * env(x, 0.001, 0.009), 0.03 + 0.02 * seed, 0.35)
    return out

def raspberry():
    r = np.random.default_rng(7); x = t(1.1)
    f = 74 + 26 * np.exp(-x / 0.12) - 22 * x + 5 * np.sin(2 * np.pi * 5.5 * x) + band(r.standard_normal(len(x)), 1, 14) * 40
    flap = np.maximum(0, sweep(f)) ** 5
    y = band(flap * (0.7 + 0.5 * r.standard_normal(len(x))) + flap * 0.8, 90, 3200)
    return y * np.minimum(1, x / 0.02) * np.minimum(1, (1.1 - x) / 0.16)

def boing():
    x = t(1.3); wob = np.exp(-x / 0.42)
    f = 175 + 90 * wob * np.sin(2 * np.pi * (15 - 4 * x) * x) + 120 * np.exp(-x / 0.03)
    p = 2 * np.pi * np.cumsum(f) / SR
    return (np.sin(p) + 0.45 * np.sin(2 * p) + 0.3 * np.sin(3.01 * p) * wob + 0.12 * np.sin(5.02 * p) * wob) * env(x, 0.003, 0.34)

def white_png(path, n=8):
    raw = b''.join(b'\0' + b'\xff' * (4 * n) for _ in range(n))
    c = lambda k, d: struct.pack('>I', len(d)) + k + d + struct.pack('>I', zlib.crc32(k + d))
    os.makedirs(os.path.dirname(path), exist_ok=True)
    open(path, 'wb').write(b'\x89PNG\r\n\x1a\n' + c(b'IHDR', struct.pack('>IIBBBBB', n, n, 8, 6, 0, 0, 0)) + c(b'IDAT', zlib.compress(raw)) + c(b'IEND', b''))

if __name__ == '__main__':
    for i in range(3): save(f'{RES}/paintedprophunt_remains/sounds/burst{i + 1}.ogg', burst(i))
    for i in range(2): save(f'{RES}/paintedprophunt_remains/sounds/thud{i + 1}.ogg', thud(i))
    save(f'{ROOT}/samples/taunts/boing.ogg', boing(), 0.8)
    save(f'{ROOT}/samples/taunts/raspberry.ogg', raspberry(), 0.8)
    white_png(f'{RES}/paintedprophunt_remains/textures/particle/chip.png')
