#!/usr/bin/env python3
"""Signature-only stand-ins for required mods that cannot be downloaded by hash in CI.

  make_stubs.py dump <mod.jar> <out.sig> <root/package/prefix>...   (developer machine that has the real jar)
  make_stubs.py jar  <in.sig> <out.jar>                             (CI)

A .sig file is plain text: names, access flags and descriptors of non-private members, no code, no assets. The generated
classes return 0/null/void, so they compile our adapters and satisfy the loader's dependency check, and nothing more.
"""
import io, re, struct, sys, zipfile

SKIP = re.compile(r'/(mixin|compat)/')

def read_class(b):
    p = 8; n, = struct.unpack_from('>H', b, p); p += 2; cp = [None] * n; i = 1
    while i < n:
        t = b[p]; p += 1
        if t == 1: l, = struct.unpack_from('>H', b, p); cp[i] = b[p+2:p+2+l].decode('utf8', 'replace'); p += 2 + l
        elif t in (3, 4): cp[i] = b[p:p+4]; p += 4
        elif t in (5, 6): p += 8; i += 1
        elif t in (7, 8, 16, 19, 20): cp[i] = struct.unpack_from('>H', b, p)[0]; p += 2
        elif t == 15: p += 3
        else: p += 4
        i += 1
    u2 = lambda: struct.unpack_from('>H', b, p)[0]
    acc = u2(); p += 2; name = cp[cp[u2()]]; p += 2; s = u2(); p += 2; sup = cp[cp[s]] if s else '-'
    c = u2(); p += 2; ifs = []
    for _ in range(c): ifs.append(cp[cp[u2()]]); p += 2
    def attrs():
        nonlocal p
        c = struct.unpack_from('>H', b, p)[0]; p += 2; out = {}
        for _ in range(c):
            nm, l = struct.unpack_from('>HI', b, p); p += 6; out[cp[nm]] = b[p:p+l]; p += l
        return out
    def sig(a): return cp[struct.unpack('>H', a['Signature'])[0]] if 'Signature' in a else '-'
    mem = []
    for kind in 'fm':
        c = u2(); p += 2
        for _ in range(c):
            a, nm, d = struct.unpack_from('>HHH', b, p); p += 6; at = attrs()
            if a & 0x1002 or cp[nm] == '<clinit>': continue        # private or synthetic
            mem.append((kind, a & ~0x20 if kind == 'm' else a, cp[nm], cp[d], sig(at)))
    at = attrs(); inner = []
    if 'InnerClasses' in at:
        d = at['InnerClasses']
        for k in range(struct.unpack('>H', d[:2])[0]):
            x, o, nm, f = struct.unpack_from('>HHHH', d, 2 + 8 * k)
            inner.append((cp[cp[x]], cp[cp[o]] if o else '-', cp[nm] if nm else '-', f))
    return dict(acc=acc, name=name, sup=sup, ifs=ifs, sig=sig(at), mem=mem, inner=inner)

def dump(jar, out, roots):
    z = zipfile.ZipFile(jar); names = {n[:-6]: n for n in z.namelist() if n.endswith('.class') and not n.startswith('META-INF')}
    todo = [n for n in names if any(n.startswith(r) for r in roots) and not SKIP.search(n)]; done = {}
    while todo:
        n = todo.pop()
        if n in done: continue
        c = done[n] = read_class(z.read(names[n]))
        refs = [c['sup'], *c['ifs'], *[i[0] for i in c['inner']], *[i[1] for i in c['inner']]]
        for m in c['mem']: refs += re.findall(r'L([\w/$]+)[;<]', m[3] + ' ' + m[4])
        todo += [r for r in refs if r in names and r not in done]
    toml = z.read('META-INF/neoforge.mods.toml').decode()
    first = lambda k: re.search(r'(?m)^\s*' + k + r'\s*=\s*"([^"]+)"', toml).group(1)
    with open(out, 'w', encoding='utf8') as f:
        f.write(f"mod\t{first('modId')}\t{first('version')}\n")
        for n in sorted(done):
            c = done[n]
            f.write(f"c\t{c['acc']}\t{n}\t{c['sup']}\t{','.join(c['ifs']) or '-'}\t{c['sig']}\n")
            for i in c['inner']: f.write('i\t' + '\t'.join(map(str, i)) + '\n')
            for m in c['mem']: f.write('\t'.join(map(str, m)) + '\n')
    print(f'{out}: {len(done)} classes')

class Writer:
    def __init__(s): s.pool = []; s.idx = {}
    def add(s, key, data):
        if key not in s.idx: s.pool.append(data); s.idx[key] = len(s.pool)
        return s.idx[key]
    def utf(s, v): e = v.encode('utf8'); return s.add(('u', v), b'\x01' + struct.pack('>H', len(e)) + e)
    def cls(s, v): return s.add(('c', v), b'\x07' + struct.pack('>H', s.utf(v)))

def body(desc, static, ctor):
    args, ret = desc[1:].split(')'); size = 0 if static else 1
    for t in re.findall(r'\[*(?:L[^;]+;|[BCDFIJSZ])', args): size += 2 if t in 'JD' else 1
    r = ret[0]
    code = b'\x01\xbf' if ctor else {'V': b'\xb1', 'J': b'\x09\xad', 'D': b'\x0e\xaf', 'F': b'\x0b\xae', 'L': b'\x01\xb0', '[': b'\x01\xb0'}.get(r, b'\x03\xac')
    return struct.pack('>HHI', 2, size, len(code)) + code + struct.pack('>HH', 0, 0)

def build(lines):
    w = Writer(); _, acc, name, sup, ifs, sig = lines[0]
    fields, methods, inner = [], [], []
    def sigattr(v): return b'' if v == '-' else struct.pack('>HIH', w.utf('Signature'), 2, w.utf(v))
    for l in lines[1:]:
        if l[0] == 'i':
            inner.append(struct.pack('>HHHH', w.cls(l[1]), 0 if l[2] == '-' else w.cls(l[2]), 0 if l[3] == '-' else w.utf(l[3]), int(l[4]))); continue
        k, a, n, d, s = l; a = int(a); at = sigattr(s); cnt = 1 if at else 0
        if k == 'm' and not a & 0x500:
            c = body(d, a & 8, n == '<init>'); at += struct.pack('>HI', w.utf('Code'), len(c)) + c; cnt += 1
        (fields if k == 'f' else methods).append(struct.pack('>HHHH', a & ~0x100, w.utf(n), w.utf(d), cnt) + at)
    head = struct.pack('>HHH', int(acc), w.cls(name), 0 if sup == '-' else w.cls(sup))
    il = [] if ifs == '-' else ifs.split(',')
    head += struct.pack('>H', len(il)) + b''.join(struct.pack('>H', w.cls(i)) for i in il)
    at = sigattr(sig); cnt = 1 if at else 0
    if inner: at += struct.pack('>HIH', w.utf('InnerClasses'), 2 + 8 * len(inner), len(inner)) + b''.join(inner); cnt += 1
    rest = head + struct.pack('>H', len(fields)) + b''.join(fields) + struct.pack('>H', len(methods)) + b''.join(methods) + struct.pack('>H', cnt) + at
    return name, b'\xca\xfe\xba\xbe' + struct.pack('>HHH', 0, 65, len(w.pool) + 1) + b''.join(w.pool) + rest

def make(src, out):
    rows = [l.rstrip('\n').split('\t') for l in open(src, encoding='utf8')]; _, mod, ver = rows[0]
    groups = []
    for r in rows[1:]:
        if r[0] == 'c': groups.append([r])
        else: groups[-1].append(r)
    with zipfile.ZipFile(out, 'w', zipfile.ZIP_DEFLATED) as z:
        z.writestr('META-INF/neoforge.mods.toml', f'modLoader="javafml"\nloaderVersion="[4,)"\nlicense="stub"\n[[mods]]\nmodId="{mod}"\nversion="{ver}"\n'
                   f'displayName="{mod} (CI stub, no behaviour)"\ndescription="Signature-only stand-in"\n')
        for g in groups: n, b = build(g); z.writestr(n + '.class', b)
    print(f'{out}: {len(groups)} stub classes')

if __name__ == '__main__':
    if sys.argv[1] == 'dump': dump(sys.argv[2], sys.argv[3], sys.argv[4:])
    else: make(sys.argv[2], sys.argv[3])
