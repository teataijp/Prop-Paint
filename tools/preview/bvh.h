// Triangle BVH shared by the scene tracer (preview/trace.c) and the texture baker (mesh/bake.c).
#include <stdlib.h>
#include <string.h>
#include <math.h>
typedef struct { float a[3], u[3], v[3]; int id; } Tri; // corner, two edges, index of the caller
typedef struct { float lo[3], hi[3]; int at, n; } Node;  // n > 0: leaf with triangles at..at+n, else children at, at+1
typedef struct { Tri *t; Node *n; int nt, nn; } Bvh;
static void bvhBox(Bvh *b, Node *k) {
  for (int i = 0; i < 3; i++) { k->lo[i] = 1e30f; k->hi[i] = -1e30f; }
  for (int j = k->at; j < k->at + k->n; j++) for (int i = 0; i < 3; i++) { Tri *t = b->t + j; float p = t->a[i], q = p + t->u[i], r = p + t->v[i];
    k->lo[i] = fminf(k->lo[i], fminf(p, fminf(q, r)) - 1e-5f); k->hi[i] = fmaxf(k->hi[i], fmaxf(p, fmaxf(q, r)) + 1e-5f); }
}
static float bvhMid(Tri *t, int x) { return t->a[x] + (t->u[x] + t->v[x]) / 3; }
static int bvhBin(Tri *t, int x, float lo, float s) { int q = (bvhMid(t, x) - lo) * s; return q < 0 ? 0 : q > 11 ? 11 : q; }
static float bvhArea(const float *lo, const float *hi) { float a = hi[0]-lo[0], b = hi[1]-lo[1], c = hi[2]-lo[2]; return a < 0 ? 0 : a*b + b*c + c*a; }
static void bvhSplit(Bvh *b, int i) {
  Node *k = b->n + i; if (k->n <= 3) return; int ax = -1, cut = 0; float best = k->n * bvhArea(k->lo, k->hi), cl[3], ch[3];
  for (int x = 0; x < 3; x++) { cl[x] = 1e30f; ch[x] = -1e30f; for (int j = 0; j < k->n; j++) { float m = bvhMid(b->t + k->at + j, x); cl[x] = fminf(cl[x], m); ch[x] = fmaxf(ch[x], m); } }
  for (int x = 0; x < 3; x++) { if (ch[x] - cl[x] < 1e-6f) continue; float lo[12][3], hi[12][3]; int c[12] = {0}; for (int q = 0; q < 12; q++) for (int y = 0; y < 3; y++) { lo[q][y] = 1e30f; hi[q][y] = -1e30f; }
    float s = 12 / (ch[x] - cl[x]) * .9999f;
    for (int j = 0; j < k->n; j++) { Tri *t = b->t + k->at + j; int q = bvhBin(t, x, cl[x], s); c[q]++; for (int y = 0; y < 3; y++) { float p = t->a[y], e = p + t->u[y], f = p + t->v[y]; lo[q][y] = fminf(lo[q][y], fminf(p, fminf(e, f))); hi[q][y] = fmaxf(hi[q][y], fmaxf(p, fmaxf(e, f))); } }
    for (int q = 1; q < 12; q++) { float al[3] = {1e30f,1e30f,1e30f}, ah[3] = {-1e30f,-1e30f,-1e30f}, bl[3] = {1e30f,1e30f,1e30f}, bh[3] = {-1e30f,-1e30f,-1e30f}; int na = 0, nb = 0;
      for (int r = 0; r < 12; r++) for (int y = 0; y < 3; y++) if (r < q) { al[y] = fminf(al[y], lo[r][y]); ah[y] = fmaxf(ah[y], hi[r][y]); if (!y) na += c[r]; } else { bl[y] = fminf(bl[y], lo[r][y]); bh[y] = fmaxf(bh[y], hi[r][y]); if (!y) nb += c[r]; }
      float g = na * bvhArea(al, ah) + nb * bvhArea(bl, bh); if (na && nb && g < best) { best = g; ax = x; cut = q; } } }
  int m; if (ax < 0) { if (k->n <= 12) return; m = k->n / 2; }
  else { float s = 12 / (ch[ax] - cl[ax]) * .9999f; int l = 0, r = k->n - 1; Tri *t = b->t + k->at; while (l <= r) { if (bvhBin(t + l, ax, cl[ax], s) < cut) l++; else { Tri z = t[l]; t[l] = t[r]; t[r--] = z; } } m = l; if (!m || m == k->n) return; }
  int at = k->at, n = k->n, c = b->nn; b->nn += 2; k->at = c; k->n = 0; b->n[c] = (Node){.at = at, .n = m}; b->n[c+1] = (Node){.at = at + m, .n = n - m};
  bvhBox(b, b->n + c); bvhBox(b, b->n + c + 1); bvhSplit(b, c); bvhSplit(b, c + 1);
}
static Bvh bvhBuild(Tri *t, int n) { Bvh b = {t, malloc(sizeof(Node) * (2 * n + 2)), n, 1}; b.n[0] = (Node){.at = 0, .n = n}; bvhBox(&b, b.n); if (n) bvhSplit(&b, 0); return b; }
// Calls hit(ctx, triangle, t, a, b) for every triangle on the ray nearer than *tmax. The callback may lower *tmax. Returns early when it returns 1.
typedef int (*BvhHit)(void *ctx, const Tri *t, float dist, float a, float b, float *tmax);
static inline int bvhSlab(const Node *k, const float *o, const float *inv, float tmax) { float a = 0, b = tmax; for (int i = 0; i < 3; i++) { float p = (k->lo[i]-o[i])*inv[i], q = (k->hi[i]-o[i])*inv[i]; a = fmaxf(a, fminf(p, q)); b = fminf(b, fmaxf(p, q)); } return a <= b; }
static int bvhRay(const Bvh *b, const float *o, const float *d, float tmax, BvhHit hit, void *ctx) {
  if (!b->nt) return 0; float inv[3]; for (int i = 0; i < 3; i++) inv[i] = 1 / (fabsf(d[i]) < 1e-12f ? 1e-12f : d[i]); int st[96], s = 0; st[s++] = 0;
  while (s) { const Node *k = b->n + st[--s]; if (!bvhSlab(k, o, inv, tmax)) continue;
    if (!k->n) { int ax = 0; for (int i = 1; i < 3; i++) if (k->hi[i]-k->lo[i] > k->hi[ax]-k->lo[ax]) ax = i; int f = d[ax] > 0; if (s < 94) { const Node *c = b->n + k->at; int lowFirst = c[0].lo[ax] + c[0].hi[ax] <= c[1].lo[ax] + c[1].hi[ax]; st[s++] = k->at + (lowFirst == f); st[s++] = k->at + (lowFirst != f); } continue; }
    for (int j = k->at; j < k->at + k->n; j++) { const Tri *t = b->t + j; const float *u = t->u, *v = t->v; float p[3] = {d[1]*v[2]-d[2]*v[1], d[2]*v[0]-d[0]*v[2], d[0]*v[1]-d[1]*v[0]}, det = u[0]*p[0]+u[1]*p[1]+u[2]*p[2]; if (fabsf(det) < 1e-14f) continue;
      float r[3] = {o[0]-t->a[0], o[1]-t->a[1], o[2]-t->a[2]}, a = (r[0]*p[0]+r[1]*p[1]+r[2]*p[2]) / det; if (a < -1e-5f || a > 1.00001f) continue;
      float q[3] = {r[1]*u[2]-r[2]*u[1], r[2]*u[0]-r[0]*u[2], r[0]*u[1]-r[1]*u[0]}, c = (d[0]*q[0]+d[1]*q[1]+d[2]*q[2]) / det; if (c < -1e-5f || a + c > 1.00002f) continue;
      float x = (v[0]*q[0]+v[1]*q[1]+v[2]*q[2]) / det; if (x > 1e-4f && x < tmax && hit(ctx, t, x, a, c, &tmax)) return 1; } }
  return 0;
}
