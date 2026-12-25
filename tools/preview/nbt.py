"""Minimal NBT reader and writer. Python values map to tags: bool/Byte, int, Long, Short, float (double), Float, str, list, dict, bytes, IntArray."""
import gzip, io, struct
class Byte(int): pass
class Short(int): pass
class Long(int): pass
class Float(float): pass
class IntArray(list): pass

def _tid(v):
    if isinstance(v, (bool, Byte)): return 1
    if isinstance(v, Short): return 2
    if isinstance(v, Long): return 4
    if isinstance(v, int): return 3
    if isinstance(v, Float): return 5
    if isinstance(v, float): return 6
    if isinstance(v, (bytes, bytearray)): return 7
    if isinstance(v, str): return 8
    if isinstance(v, IntArray): return 11
    if isinstance(v, (list, tuple)): return 9
    if isinstance(v, dict): return 10
    raise TypeError(type(v))

def _str(o, s):
    b = s.encode('utf8'); o.write(struct.pack('>H', len(b)) + b)

def _put(o, t, v):
    if t in (1, 2, 3, 4, 5, 6): o.write(struct.pack('>' + ' bhiqfd'[t], v))
    elif t == 7: o.write(struct.pack('>i', len(v)) + bytes(v))
    elif t == 8: _str(o, v)
    elif t == 9:
        e = _tid(v[0]) if v else 0
        if any(_tid(x) != e for x in v): raise TypeError('mixed list %r' % (v,))
        o.write(struct.pack('>bi', e, len(v)))
        for x in v: _put(o, e, x)
    elif t == 10:
        for k, x in v.items(): o.write(struct.pack('>b', _tid(x))); _str(o, k); _put(o, _tid(x), x)
        o.write(b'\0')
    elif t == 11: o.write(struct.pack('>i%di' % len(v), len(v), *v))

def dump(root, path):
    o = io.BytesIO(); o.write(b'\x0a\0\0'); _put(o, 10, root)
    # A fixed header time keeps regenerated files byte identical.
    with open(path, 'wb') as f:
        with gzip.GzipFile('', 'wb', 9, f, 0) as g: g.write(o.getvalue())

def _get(b, t):
    r = lambda f: struct.unpack('>' + f, b.read(struct.calcsize('>' + f)))
    if t in (1, 2, 3, 4, 5, 6): return (None, Byte, Short, int, Long, Float, float)[t](r(' bhiqfd'[t])[0])
    if t == 7: return b.read(r('i')[0])
    if t == 8: return b.read(r('H')[0]).decode('utf8')
    if t == 9: e, n = r('bi'); return [_get(b, e) for _ in range(n)]
    if t == 10:
        d = {}
        while (k := r('b')[0]): n = b.read(r('H')[0]).decode('utf8'); d[n] = _get(b, k)
        return d
    if t == 11: n = r('i')[0]; return IntArray(r('%di' % n))
    if t == 12: n = r('i')[0]; return list(map(Long, r('%dq' % n)))
    raise ValueError(t)

def load(path):
    raw = open(path, 'rb').read(); b = io.BytesIO(gzip.decompress(raw) if raw[:2] == b'\x1f\x8b' else raw); b.read(3); return _get(b, 10)
