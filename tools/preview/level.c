// Level analysis behind reach.py and audit.py, loaded with ctypes: walking reach, light, single-exit pockets, lines of sight. Coordinates are relative to the grid corner.
#include <stdlib.h>
#include <string.h>
#include <math.h>
typedef struct { int nx, ny, nz; const unsigned short *g; const int *off; const float *box; const unsigned char *opaque, *damp, *emit, *climb, *clear; int nex; const float *ex; int *head, *next, *who; } World;
#define IX(x, y, z) (((y) * w->nz + (z)) * w->nx + (x))
static inline int in(const World *w, int x, int y, int z) { return x >= 0 && y >= 0 && z >= 0 && x < w->nx && y < w->ny && z < w->nz; }
World *world(int nx, int ny, int nz, const unsigned short *g, const int *off, const float *box, const unsigned char *op, const unsigned char *damp, const unsigned char *emit, const unsigned char *climb, const unsigned char *clear, int nex, const float *ex) {
  World *w = calloc(1, sizeof *w); *w = (World){nx, ny, nz, g, off, box, op, damp, emit, climb, clear, nex, ex}; int n = nx * ny * nz, c = 0, k = 0; w->head = malloc(n * 4); memset(w->head, -1, n * 4);
  for (int pass = 0; pass < 2; pass++) { for (int i = 0; i < nex; i++) { const float *b = ex + i * 6; for (int y = floorf(b[1]); y < ceilf(b[4]); y++) for (int z = floorf(b[2]); z < ceilf(b[5]); z++) for (int x = floorf(b[0]); x < ceilf(b[3]); x++) if (in(w, x, y, z)) { if (!pass) c++; else { w->who[k] = i; w->next[k] = w->head[IX(x, y, z)]; w->head[IX(x, y, z)] = k++; } } }
    if (!pass) { w->next = malloc(c * 4 + 4); w->who = malloc(c * 4 + 4); } }
  return w; }
void unworld(World *w) { free(w->head); free(w->next); free(w->who); free(w); }
#define EACH(X0, Y0, Z0, X1, Y1, Z1, BODY) for (int cy = (Y0); cy <= (Y1); cy++) for (int cz = (Z0); cz <= (Z1); cz++) for (int cx = (X0); cx <= (X1); cx++) { if (!in(w, cx, cy, cz)) continue; int q_ = IX(cx, cy, cz), s_ = w->g[q_]; \
  for (int k_ = w->off[s_]; k_ < w->off[s_ + 1]; k_++) { const float *r_ = w->box + k_ * 6; float c[6] = {r_[0]+cx, r_[1]+cy, r_[2]+cz, r_[3]+cx, r_[4]+cy, r_[5]+cz}; BODY } \
  for (int k_ = w->head[q_]; k_ >= 0; k_ = w->next[k_]) { const float *c = w->ex + w->who[k_] * 6; BODY } }
static int freeBox(const World *w, float x0, float y0, float z0, float x1, float y1, float z1) { const float e = 1e-3f;
  EACH(floorf(x0), floorf(y0) - 1, floorf(z0), floorf(x1), floorf(y1), floorf(z1), if (c[0] < x1 - e && c[3] > x0 + e && c[1] < y1 - e && c[4] > y0 + e && c[2] < z1 - e && c[5] > z0 + e) return 0;) return 1; }
static int inAny(const float *b, int n, float x, float y, float z) { for (int i = 0; i < n; i++, b += 6) if (x >= b[0] && x <= b[3] && y >= b[1] && y < b[4] && z >= b[2] && z <= b[5]) return 1; return 0; }
// Fills out (x, y, z) and nbr (4 per spot, -1 none, directed). play: 6 floats, ban: boxes nobody may enter.
int reach(const World *w, int ns, const float *start, float wide, float high, float jump, const float *play, int nban, const float *ban, int max, float *out, int *nbr) {
  int *col = malloc(w->nx * w->nz * 4), *lnk = malloc(max * 4), n = 0, h = 0; memset(col, -1, w->nx * w->nz * 4); float r = wide / 2; const int DX[4] = {1, -1, 0, 0}, DZ[4] = {0, 0, 1, -1};
#define FIND(X, Y, Z, R) R = -1; { int cc_ = (int)floorf(Z) * w->nx + (int)floorf(X); for (int j_ = col[cc_]; j_ >= 0; j_ = lnk[j_]) if (fabsf(out[j_*3+1] - (Y)) < .02f) R = j_; }
#define PUT(X, Y, Z, R) { R = n; out[n*3] = X; out[n*3+1] = Y; out[n*3+2] = Z; for (int j_ = 0; j_ < 4; j_++) nbr[n*4+j_] = -1; int cc_ = (int)floorf(Z) * w->nx + (int)floorf(X); lnk[n] = col[cc_]; col[cc_] = n++; }
  for (int i = 0; i < ns; i++) { int k; if (!in(w, start[i*3], start[i*3+1], start[i*3+2])) continue; FIND(start[i*3], start[i*3+1], start[i*3+2], k); if (k < 0 && n < max) PUT(start[i*3], start[i*3+1], start[i*3+2], k); }
  while (h < n) { int me = h++; float x = out[me*3], y = out[me*3+1], z = out[me*3+2];
    if (in(w, x, y + .2f, z) && w->climb[w->g[IX((int)x, (int)floorf(y + .2f), (int)z)]]) { float f = floorf(y + 1.01f); int k; if (freeBox(w, x - r, y, z - r, x + r, f + high, z + r)) { FIND(x, f, z, k); if (k < 0 && n < max) PUT(x, f, z, k); } }
    for (int d = 0; d < 4; d++) { float a = x + DX[d], b = z + DZ[d]; if (a < play[0] || a > play[3] || b < play[2] || b > play[5] || !in(w, a, 0, b)) continue; float fl[64]; int nf = 0;
      EACH(floorf(a - r + .01f), (int)floorf(y) - 30, floorf(b - r + .01f), floorf(a + r - .01f), floorf(y + jump), floorf(b + r - .01f), if (c[4] <= y + jump && c[4] >= y - 30 && c[0] < a + r - .01f && c[3] > a - r + .01f && c[2] < b + r - .01f && c[5] > b - r + .01f) { int s = 0; for (int i = 0; i < nf; i++) s |= fabsf(fl[i] - c[4]) < 1e-3f; if (!s && nf < 64) fl[nf++] = c[4]; })
      for (int i = 1; i < nf; i++) { float v = fl[i]; int j = i - 1; while (j >= 0 && fl[j] < v) { fl[j+1] = fl[j]; j--; } fl[j+1] = v; }
      for (int i = 0; i < nf; i++) { float f = fl[i], up = fmaxf(y, f); int k; if (f < play[1] - 1 || f + .1f > play[4]) continue; if (inAny(ban, nban, a, f + .1f, b)) continue; FIND(a, f, b, k);
        if ((k >= 0 || freeBox(w, a - r, f, b - r, a + r, f + high, b + r)) && freeBox(w, x - r, up, z - r, x + r, up + high, z + r) && freeBox(w, fminf(x, a) - r, up, fminf(z, b) - r, fmaxf(x, a) + r, up + high, fmaxf(z, b) + r)) { if (k < 0) { if (n >= max) break; PUT(a, f, b, k); } nbr[me*4+d] = k; break; } } } }
  free(col); free(lnk); return n; }
static void flood(const World *w, unsigned char *L, int *q, int t) { static const int D[6][3] = {{1,0,0},{-1,0,0},{0,1,0},{0,-1,0},{0,0,1},{0,0,-1}}; int n = w->nx * w->ny * w->nz; unsigned char *inq = calloc(n, 1); int h = 0, c = t; for (int i = 0; i < t; i++) inq[q[i]] = 1; if (t == n) t = 0;
  while (c) { int i = q[h]; h = (h + 1) % n; c--; inq[i] = 0; int x = i % w->nx, z = i / w->nx % w->nz, y = i / w->nx / w->nz; for (int d = 0; d < 6; d++) { int a = x + D[d][0], b = y + D[d][1], e = z + D[d][2]; if (!in(w, a, b, e)) continue; int j = IX(a, b, e), k = w->damp[w->g[j]], l = L[i] - (k > 1 ? k : 1); if (l <= L[j]) continue; L[j] = l; if (!inq[j]) { inq[j] = 1; q[t] = j; t = (t + 1) % n; c++; } } } free(inq); }
void light(const World *w, unsigned char *BL, unsigned char *SL) { int n = w->nx * w->ny * w->nz, *q = malloc(n * 4 + 4), t = 0; memset(BL, 0, n); memset(SL, 0, n); for (int i = 0; i < n; i++) if (w->emit[w->g[i]]) { BL[i] = w->emit[w->g[i]]; q[t++] = i; } flood(w, BL, q, t); t = 0;
  for (int z = 0; z < w->nz; z++) for (int x = 0; x < w->nx; x++) for (int y = w->ny - 1; y >= 0 && !w->damp[w->g[IX(x, y, z)]]; y--) { SL[IX(x, y, z)] = 15; q[t++] = IX(x, y, z); } flood(w, SL, q, t); free(q); }
// For every spot: how many others are cut off when a body stands there (radius rad blocks the way). part: spot of the pocket it belongs to, see audit.py
void pockets(int n, const float *p, const int *nbr, float rad, int least, int *sealed, int *where) {
  int *adj = malloc(n * 8 * 4 + 4), *cnt = calloc(n + 1, 4), *mark = calloc(n + 1, 4), *q = malloc(n * 4 + 4), m = 0; // undirected neighbours
  for (int i = 0; i < n; i++) { sealed[i] = 0; where[i] = -1; for (int d = 0; d < 4; d++) { int j = nbr[i*4+d]; if (j < 0) continue; int s = 0; for (int k = 0; k < cnt[i]; k++) s |= adj[i*8+k] == j; if (!s && cnt[i] < 8) adj[i*8+cnt[i]++] = j; s = 0; for (int k = 0; k < cnt[j]; k++) s |= adj[j*8+k] == i; if (!s && cnt[j] < 8) adj[j*8+cnt[j]++] = i; } }
  for (int i = 0; i < n; i++) { if (cnt[i] >= 4 && 0) continue; m++; int blocked = 0; q[0] = i; mark[i] = m; int h = 0, t = 1; // cells under the blocker
    while (h < t) { int a = q[h++]; blocked++; for (int k = 0; k < cnt[a]; k++) { int b = adj[a*8+k]; float dx = p[b*3]-p[i*3], dz = p[b*3+2]-p[i*3+2]; if (mark[b] != m && dx*dx+dz*dz <= rad*rad && fabsf(p[b*3+1]-p[i*3+1]) < 2) { mark[b] = m; q[t++] = b; } } }
    int bn = t, total = t, best = 0, second = 0, sw = -1, bw = -1; // components touching the blocker
    for (int e = 0; e < bn; e++) for (int k = 0; k < cnt[q[e]]; k++) { int s = adj[q[e]*8+k]; if (mark[s] == m) continue; int h2 = total, t2 = total; q[t2++] = s; mark[s] = m; while (h2 < t2) { int a = q[h2++]; for (int u = 0; u < cnt[a]; u++) { int b = adj[a*8+u]; if (mark[b] != m) { mark[b] = m; q[t2++] = b; } } } int c = t2 - total; int mid = q[total + c / 2]; total = t2; if (c > best) { second = best; sw = bw; best = c; bw = mid; } else if (c > second) { second = c; sw = mid; } }
    if (second >= least) { sealed[i] = second; where[i] = sw; } }
  free(adj); free(cnt); free(mark); free(q); }
static int clearLine(const World *w, const float *o, const float *t) { float d[3], tm[3], td[3]; int c[3], s[3]; for (int i = 0; i < 3; i++) { d[i] = t[i] - o[i]; c[i] = floorf(o[i]); s[i] = d[i] > 0 ? 1 : -1; td[i] = fabsf(d[i]) < 1e-7f ? 1e9f : fabsf(1 / d[i]); tm[i] = fabsf(d[i]) < 1e-7f ? 1e9f : ((s[i] > 0 ? c[i] + 1 : c[i]) - o[i]) / d[i]; }
  for (;;) { if (in(w, c[0], c[1], c[2])) { int q = IX(c[0], c[1], c[2]), st = w->g[q]; if (w->opaque[st]) return 0;
#define SLAB(B, OX, OY, OZ) { float a_ = 0, b_ = 1, O_[3] = {OX, OY, OZ}; for (int i = 0; i < 3; i++) { float lo = B[i] + O_[i], hi = B[i+3] + O_[i]; if (fabsf(d[i]) < 1e-7f) { if (o[i] < lo || o[i] > hi) b_ = -1; continue; } float p = (lo - o[i]) / d[i], r = (hi - o[i]) / d[i]; a_ = fmaxf(a_, fminf(p, r)); b_ = fminf(b_, fmaxf(p, r)); } if (a_ < b_ - 1e-5f) return 0; }
      if (!w->clear[st]) for (int k = w->off[st]; k < w->off[st+1]; k++) { const float *b = w->box + k * 6; SLAB(b, c[0], c[1], c[2]) }
      for (int k = w->head[q]; k >= 0; k = w->next[k]) { const float *b = w->ex + w->who[k] * 6; SLAB(b, 0, 0, 0) } }
    int ax = tm[0] < tm[1] ? (tm[0] < tm[2] ? 0 : 2) : (tm[1] < tm[2] ? 1 : 2); if (tm[ax] >= 1) return 1; c[ax] += s[ax]; tm[ax] += td[ax]; } }
// seen[i]: number of seeker eyes (at most cap) that see hider spot i. eyes: n (x, y, z).
void sight(const World *w, int nh, const float *hid, int ne, const float *eye, int range, int cap, int *seen) {
  int *col = malloc(w->nx * w->nz * 4), *lnk = malloc(ne * 4 + 4); memset(col, -1, w->nx * w->nz * 4); for (int i = 0; i < ne; i++) { int c = (int)eye[i*3+2] * w->nx + (int)eye[i*3]; lnk[i] = col[c]; col[c] = i; }
  int no = 0, *of = malloc((2 * range + 1) * (2 * range + 1) * 8); for (int r = 0; r <= range * range; r++) for (int a = 0; a * a <= r; a++) { int b = (int)(sqrtf(r - a * a) + .5f); if (a * a + b * b != r) continue; for (int s = 0; s < 4; s++) { if ((s & 1 && !a) || (s & 2 && !b)) continue; of[no*2] = s & 1 ? -a : a; of[no*2+1] = s & 2 ? -b : b; no++; } }
  for (int i = 0; i < nh; i++) { const float *h = hid + i * 3; int c = 0; for (int k = 0; k < no && c < cap; k++) { int x = (int)h[0] + of[k*2], z = (int)h[2] + of[k*2+1]; if (x < 0 || z < 0 || x >= w->nx || z >= w->nz) continue;
      for (int e = col[z * w->nx + x]; e >= 0 && c < cap; e = lnk[e]) { float t[3] = {h[0], h[1] + .62f, h[2]}; if (clearLine(w, eye + e * 3, t)) { c++; continue; } t[1] = h[1] + .2f; if (clearLine(w, eye + e * 3, t)) c++; } } seen[i] = c; }
  free(col); free(lnk); free(of); }
