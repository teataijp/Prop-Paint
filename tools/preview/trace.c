// CPU ray tracer behind render.py: textured block model quads, cast sun shadows, flood-filled sky and block light, vertex style occlusion.
// Scenery meshes are free triangles in a BVH, merged with the grid walk. Environment: VANILLA_LIGHT=1 plain game light, FAST=1 one sample per pixel, THREADS=n.
// usage: trace scene.bin < "out.ppm w h ex ey ez tx ty tz fov cut" lines. cut: hide blocks at or above this y, -999 = off. fov < 0: orthographic view height.
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <math.h>
#include <pthread.h>
#include "bvh.h"
typedef struct { float p[3], u[3], v[3], uv0[2], uu[2], uv[2]; int tex, flags, cull; float n[3], c[3]; } Quad; // flags 1 glow, 2 translucent, 4 two sided, 8 cull same block
typedef struct { int op, em, n; Quad *q; } State;
typedef struct { int w, h; unsigned char *d; } Tex;
static int NX, NY, NZ, ns, nt, nex; static State *st; static Tex *tex; static unsigned short *grid; static unsigned char *BL, *SL; static Quad *ex; static int *head, *lnk, *lq, nl;
static Bvh mesh; static Quad *mq; static float *mn; static int fast; // mq: face data per triangle, mn: three corner normals
static float sun[3], sunC[3], ambC[3], skyA[3], skyB[3];
static const int D[6][3] = {{1,0,0},{-1,0,0},{0,1,0},{0,-1,0},{0,0,1},{0,0,-1}};
static inline int in(int x, int y, int z) { return x >= 0 && y >= 0 && z >= 0 && x < NX && y < NY && z < NZ; }
static inline int I(int x, int y, int z) { return (y * NZ + z) * NX + x; }
static inline int opq(int x, int y, int z) { return in(x, y, z) && st[grid[I(x, y, z)]].op; }
static void flood(unsigned char *L, int *q, int t) {
  int h = 0, cap = NX * NY * NZ * 6;
  while (h < t) { int i = q[h++], x = i % NX, z = i / NX % NZ, y = i / NX / NZ, l = L[i] - 1; if (l <= 0) continue;
    for (int d = 0; d < 6; d++) { int a = x + D[d][0], b = y + D[d][1], c = z + D[d][2]; if (!in(a, b, c) || L[I(a, b, c)] >= l || opq(a, b, c) || t >= cap) continue; L[I(a, b, c)] = l; q[t++] = I(a, b, c); } }
}
static void lights(void) {
  int n = NX * NY * NZ, *q = malloc((size_t)n * 24), t = 0; BL = calloc(n, 1); SL = calloc(n, 1);
  for (int i = 0; i < n; i++) if (st[grid[i]].em) { BL[i] = st[grid[i]].em; q[t++] = i; }
  flood(BL, q, t); t = 0;
  for (int z = 0; z < NZ; z++) for (int x = 0; x < NX; x++) for (int y = NY - 1; y >= 0 && !opq(x, y, z); y--) { SL[I(x, y, z)] = 15; q[t++] = I(x, y, z); }
  flood(SL, q, t); free(q);
}
static float lum(unsigned char *L, const float *p, float dflt) { // trilinear over the cells around a point just off the surface, opaque cells skipped
  float a = 0, w = 0; int b[3]; float f[3]; for (int i = 0; i < 3; i++) { float v = p[i] - .5f; b[i] = (int)floorf(v); f[i] = v - b[i]; }
  for (int k = 0; k < 8; k++) { int x = b[0] + (k & 1), y = b[1] + (k >> 1 & 1), z = b[2] + (k >> 2); float g = (k & 1 ? f[0] : 1 - f[0]) * (k >> 1 & 1 ? f[1] : 1 - f[1]) * (k >> 2 ? f[2] : 1 - f[2]); if (g <= 0 || opq(x, y, z)) continue; a += g * (in(x, y, z) ? L[I(x, y, z)] : dflt); w += g; }
  return w > 1e-4f ? a / w : 0;
}
static float lumAt(unsigned char *L, const float *P, const float *n, float dflt) { float e[3] = {P[0]+n[0]*.35f, P[1]+n[1]*.35f, P[2]+n[2]*.35f}; if (opq(floorf(e[0]), floorf(e[1]), floorf(e[2]))) for (int i = 0; i < 3; i++) e[i] = P[i] + n[i] * .06f; return lum(L, e, dflt); }
static float occl(const float *p, const float *n) { // share of solid cells around the point, in front of the face
  float a = 0, w = 0, q[3]; for (int i = 0; i < 3; i++) q[i] = p[i] + n[i] * .5f - .5f; int b[3]; float f[3]; for (int i = 0; i < 3; i++) { b[i] = (int)floorf(q[i]); f[i] = q[i] - b[i]; }
  for (int k = 0; k < 8; k++) { float g = (k & 1 ? f[0] : 1 - f[0]) * (k >> 1 & 1 ? f[1] : 1 - f[1]) * (k >> 2 ? f[2] : 1 - f[2]); a += g * opq(b[0] + (k & 1), b[1] + (k >> 1 & 1), b[2] + (k >> 2)); w += g; }
  return 1 - .62f * a / w;
}
static int hitQuad(const float *o, const float *d, const float *off, const Quad *q, float *t, float *a, float *b, float *side) {
  const float *u = q->u, *v = q->v; float n[3] = {u[1]*v[2]-u[2]*v[1], u[2]*v[0]-u[0]*v[2], u[0]*v[1]-u[1]*v[0]}, k = n[0]*d[0]+n[1]*d[1]+n[2]*d[2]; if (fabsf(k) < 1e-9f) return 0;
  float r[3] = {q->p[0]+off[0]-o[0], q->p[1]+off[1]-o[1], q->p[2]+off[2]-o[2]}; *t = (r[0]*n[0]+r[1]*n[1]+r[2]*n[2]) / k; if (*t < 1e-3f) return 0;
  float h[3] = {d[0]**t-r[0], d[1]**t-r[1], d[2]**t-r[2]}, uu = u[0]*u[0]+u[1]*u[1]+u[2]*u[2], vv = v[0]*v[0]+v[1]*v[1]+v[2]*v[2], uv = u[0]*v[0]+u[1]*v[1]+u[2]*v[2], hu = h[0]*u[0]+h[1]*u[1]+h[2]*u[2], hv = h[0]*v[0]+h[1]*v[1]+h[2]*v[2], det = uu*vv-uv*uv;
  *a = (hu*vv-hv*uv)/det; *b = (hv*uu-hu*uv)/det; *side = q->n[0]*d[0]+q->n[1]*d[1]+q->n[2]*d[2]; return *a >= -1e-5f && *a <= 1.00001f && *b >= -1e-5f && *b <= 1.00001f;
}
static void sample(const Quad *q, float a, float b, float dist, float *o) {
  Tex *T = &tex[q->tex]; float u = (q->uv0[0]+a*q->uu[0]+b*q->uv[0]) * T->w, v = (q->uv0[1]+a*q->uu[1]+b*q->uv[1]) * T->h; int x = (int)floorf(u), y = (int)floorf(v);
  int r = dist > 48 && !(q->flags & 6) ? 1 : 0; float s[4] = {0,0,0,0}; int n = 0; // far opaque texels are averaged a little against moire
  for (int j = -r; j <= r; j++) for (int i = -r; i <= r; i++) { int X = x + i, Y = y + j; X = X < 0 ? 0 : X >= T->w ? T->w - 1 : X; Y = Y < 0 ? 0 : Y >= T->h ? T->h - 1 : Y; unsigned char *c = T->d + (Y * T->w + X) * 4; for (int k = 0; k < 4; k++) s[k] += c[k]; n++; }
  for (int k = 0; k < 4; k++) o[k] = s[k] / n / 255.f; for (int k = 0; k < 3; k++) o[k] *= q->c[k];
}
typedef struct { float t, c[4]; const Quad *q; float n[3], g[3]; } Hit;
// Walks the grid. shadow: returns transmitted light only.
static float march(const float *o, const float *d, int cut, int shadow, float *out);
static int vanilla; // VANILLA_LIGHT=1: the plain game's look without shaders, i.e. day light map, fixed shade per side, corner occlusion, no cast shadows
static void plain(const float *P, const float *n, const Quad *q, float *rgb) {
  if (q->flags & 1 && q->flags & 32) { rgb[0] = rgb[1] = rgb[2] = 1; return; }
  float bl = lumAt(BL, P, n, 0) / 15, sl = lumAt(SL, P, n, 15) / 15, ao = occl(P, n), b = bl / (4 - 3 * bl) * 1.5f, k = sl / (4 - 3 * sl) * .97f;
  float sh = q->flags & 4 ? 1 : n[0] * n[0] * .6f + n[2] * n[2] * .8f + n[1] * n[1] * (n[1] > 0 ? 1 : .5f), bc[3] = {b, b * ((b * .6f + .4f) * .6f + .4f), b * (b * b * .6f + .4f)};
  for (int i = 0; i < 3; i++) { float c = fminf(1, (bc[i] + k) * .96f + .03f), g = 1 - c; g = 1 - g * g * g * g; rgb[i] = (c + (g - c) * .5f) * sh * ao; }
}
static void shade(const float *P, const float *n, const float *g, const Quad *q, int cut, float *rgb) {
  if (vanilla) { plain(P, n, q, rgb); return; }
  if (q->flags & 1) { rgb[0] = rgb[1] = rgb[2] = 1.12f; return; }
  float bl = lumAt(BL, P, n, 0) / 15, sl = lumAt(SL, P, n, 15) / 15, ao = occl(P, n);
  float nl = n[0]*sun[0]+n[1]*sun[1]+n[2]*sun[2], s = 0; if (q->flags & 4) nl = fmaxf(.45f, fabsf(nl));
  if (nl > 0 && sl > .1f && (q->flags & 4 || g[0]*sun[0]+g[1]*sun[1]+g[2]*sun[2] > 0)) { float b[3] = {P[0]+g[0]*.004f, P[1]+g[1]*.004f, P[2]+g[2]*.004f}, x[3]; s = march(b, sun, cut, 1, x) * nl; }
  float hemi = (.62f + .38f * n[1]) * (n[0] != 0 ? .92f : 1), sk = sl * sl * (.35f + .65f * sl) + .05f, b = bl / (4 - 3 * bl) * 1.5f + bl * .12f;
  float bc[3] = {b, b * (.62f + .3f * bl), b * (.32f + .5f * bl)}; for (int k = 0; k < 3; k++) rgb[k] = (ambC[k] * sk * hemi + bc[k] * (.8f + .2f * n[1])) * ao + sunC[k] * s;
}
typedef struct { Hit h[40]; int n; float best; const float *o, *d; int cut; float T; } Soup;
static int soupHit(void *c, const Tri *tr, float t, float a, float b, float *tmax) {
  Soup *S = c; const Quad *q = mq + tr->id; float sd = q->n[0]*S->d[0]+q->n[1]*S->d[1]+q->n[2]*S->d[2]; if (sd > 0 && !(q->flags & 4)) return 0; if (S->cut > -999 && S->o[1]+S->d[1]*t >= S->cut) return 0;
  float x[4]; sample(q, a, b, t, x); if (!(q->flags & 2)) { if (x[3] < .5f) return 0; x[3] = 1; } else if (x[3] < .01f) return 0;
  if (S->n >= 40) return 0; Hit *h = &S->h[S->n++]; h->t = t; memcpy(h->c, x, 16); h->q = q; const float *n = mn + tr->id * 9; float l = 0; for (int i = 0; i < 3; i++) { h->n[i] = n[i]*(1-a-b)+n[3+i]*a+n[6+i]*b; h->g[i] = sd > 0 ? -q->n[i] : q->n[i]; l += h->n[i]*h->n[i]; } l = sqrtf(l) + 1e-9f; for (int i = 0; i < 3; i++) h->n[i] *= (sd > 0 ? -1 : 1) / l;
  if (x[3] > .99f) { S->best = t; *tmax = t + 1e-5f; } return 0;
}
static int soupShade(void *c, const Tri *tr, float t, float a, float b, float *tmax) {
  Soup *S = c; const Quad *q = mq + tr->id; if (q->flags & 1) return 0; float x[4]; sample(q, a, b, t, x); if (q->flags & 2) { S->T *= 1 - x[3] * .25f; return 0; } if (x[3] < .5f) return 0; S->T = 0; return 1; }
static void blend(const Hit *h, const float *o, const float *d, int cut, float *col, float *T) { float P[3] = {o[0]+d[0]*h->t, o[1]+d[1]*h->t, o[2]+d[2]*h->t}, l[3]; shade(P, h->n, h->g, h->q, cut, l); for (int z = 0; z < 3; z++) { col[z] += T[z]*h->c[z]*l[z]*h->c[3]; T[z] *= 1-h->c[3]; } }
static float march(const float *o, const float *d, int cut, int shadow, float *out) {
  float T[3] = {1,1,1}, col[3] = {0,0,0}, lo[3] = {0,0,0}, hi[3] = {NX, cut > -999 && !shadow ? fminf(cut, NY) : NY, NZ}, t0 = 0, t1 = 1e9; int c[3], s[3]; float tm[3], td[3];
  Soup sp; sp.n = 0; int sn = 0; if (mesh.nt) { sp.best = 1e9f; sp.o = o; sp.d = d; sp.cut = cut; sp.T = 1; if (shadow) { if (bvhRay(&mesh, o, d, 1e9f, soupShade, &sp)) return 0; T[0] = T[1] = T[2] = sp.T; } else { bvhRay(&mesh, o, d, 1e9f, soupHit, &sp);
      int k = 0; for (int i = 0; i < sp.n; i++) if (sp.h[i].t <= sp.best + 2e-5f) sp.h[k++] = sp.h[i]; sp.n = k; for (int a = 1; a < sp.n; a++) { Hit h = sp.h[a]; int b = a-1; while (b >= 0 && sp.h[b].t > h.t) { sp.h[b+1] = sp.h[b]; b--; } sp.h[b+1] = h; } } }
  for (int i = 0; i < 3; i++) { if (fabsf(d[i]) < 1e-9f) { if (o[i] < lo[i] || o[i] > hi[i]) t1 = -1; continue; } float a = (lo[i]-o[i])/d[i], b = (hi[i]-o[i])/d[i]; if (a > b) { float x = a; a = b; b = x; } if (a > t0) t0 = a; if (b < t1) t1 = b; }
  if (t1 > t0) { float start = t0 + 1e-4f; for (int i = 0; i < 3; i++) { c[i] = (int)floorf(o[i]+d[i]*start); s[i] = d[i] > 0 ? 1 : -1; td[i] = fabsf(d[i]) < 1e-9f ? 1e9 : fabsf(1/d[i]); tm[i] = fabsf(d[i]) < 1e-9f ? 1e9 : ((s[i] > 0 ? c[i]+1 : c[i])-o[i])/d[i]; }
    while (in(c[0], c[1], c[2])) { int ax = tm[0] < tm[1] ? (tm[0] < tm[2] ? 0 : 2) : (tm[1] < tm[2] ? 1 : 2); float te = tm[ax]; State *S = &st[grid[I(c[0],c[1],c[2])]]; Hit hs[32]; int nh = 0; float off[3] = {c[0],c[1],c[2]}, zero[3] = {0,0,0};
      if (shadow && S->op) return 0;
      for (int pass = 0; pass < 2; pass++) { int e = pass ? head[I(c[0],c[1],c[2])] : 0;
        for (int k = 0; pass ? e >= 0 : k < S->n; k++) { const Quad *q; if (pass) { q = &ex[lq[e]]; e = lnk[e]; } else q = &S->q[k];
          if (nh >= 32) break;
          if (!pass && q->cull >= 0) { int a = c[0]+D[q->cull][0], b = c[1]+D[q->cull][1], z = c[2]+D[q->cull][2]; if ((cut <= -999 || shadow || b < cut) && (opq(a, b, z) || ((q->flags & 8) && in(a, b, z) && grid[I(a,b,z)] == grid[I(c[0],c[1],c[2])]))) continue; }
          float t, a, b, sd; if (!hitQuad(o, d, pass ? zero : off, q, &t, &a, &b, &sd) || (sd > 0 && !(q->flags & 4) && !shadow)) continue;
          if (pass) { int out_ = 0; for (int i = 0; i < 3; i++) if ((int)floorf(o[i]+d[i]*t) != c[i]) out_ = 1; if (out_) continue; }
          float x[4]; sample(q, a, b, t, x); if (!(q->flags & 2)) { if (x[3] < .1f) continue; x[3] = 1; } if (x[3] < .01f) continue;
          Hit *h = &hs[nh++]; h->t = t; memcpy(h->c, x, 16); h->q = q; for (int i = 0; i < 3; i++) h->g[i] = h->n[i] = sd > 0 ? -q->n[i] : q->n[i]; } }
      while (!shadow && sn < sp.n && sp.h[sn].t <= te && nh < 32) hs[nh++] = sp.h[sn++];
      for (int a = 1; a < nh; a++) { Hit h = hs[a]; int b = a-1; while (b >= 0 && hs[b].t > h.t + 1e-5f) { hs[b+1] = hs[b]; b--; } hs[b+1] = h; }
      for (int a = 0; a < nh; a++) { while (a+1 < nh && fabsf(hs[a+1].t-hs[a].t) < 2e-5f && hs[a+1].c[3] > .99f) a++; Hit *h = &hs[a]; // coplanar overlays: last drawn wins
        if (shadow) { if (h->q->flags & 1) continue; for (int z = 0; z < 3; z++) T[z] *= h->q->flags & 2 ? 1 - h->c[3] * .5f : 0; if (T[0] < .02f) return 0; continue; }
        blend(h, o, d, cut, col, T); }
      if (T[0]+T[1]+T[2] < .02f) break;
      c[ax] += s[ax]; tm[ax] += td[ax]; if (te >= t1) break; } }
  if (shadow) return T[0];
  while (sn < sp.n && T[0]+T[1]+T[2] > .02f) blend(&sp.h[sn++], o, d, cut, col, T);
  float k = fmaxf(0, d[1]); k = powf(1-k, 3); for (int z = 0; z < 3; z++) out[z] = col[z] + T[z] * (cut > -999 ? .93f : skyA[z]*(1-k)+skyB[z]*k); return 1;
}
typedef struct { char name[400]; int w, h, cut, row; float e[3], t[3], fov, *img; } Shot; static Shot S; static pthread_mutex_t mu = PTHREAD_MUTEX_INITIALIZER;
static void *work(void *_) { (void)_; float f[3] = {S.t[0]-S.e[0], S.t[1]-S.e[1], S.t[2]-S.e[2]}, n = sqrtf(f[0]*f[0]+f[1]*f[1]+f[2]*f[2]); for (int i = 0; i < 3; i++) f[i] /= n;
  float r[3] = {-f[2], 0, f[0]}; n = sqrtf(r[0]*r[0]+r[2]*r[2]); if (n < 1e-3f) { r[0] = 1; r[2] = 0; n = 1; } r[0] /= n; r[2] /= n; float u[3] = {r[1]*f[2]-r[2]*f[1], r[2]*f[0]-r[0]*f[2], r[0]*f[1]-r[1]*f[0]};
  for (;;) { pthread_mutex_lock(&mu); int y = S.row++; pthread_mutex_unlock(&mu); if (y >= S.h) break;
    for (int x = 0; x < S.w; x++) { float a[3] = {0,0,0}; int ns_ = fast ? 1 : 4; for (int k = 0; k < ns_; k++) { float sx = (x+(fast ? .5f : .25f+.5f*(k&1)))/S.w*2-1, sy = 1-(y+(fast ? .5f : .25f+.5f*(k>>1)))/S.h*2, asp = (float)S.w/S.h, o[3], d[3];
        if (S.fov < 0) { float h = -S.fov/2; for (int i = 0; i < 3; i++) { o[i] = S.e[i]+r[i]*sx*h*asp+u[i]*sy*h; d[i] = f[i]; } }
        else { float h = tanf(S.fov*M_PI/360); for (int i = 0; i < 3; i++) { o[i] = S.e[i]; d[i] = f[i]+r[i]*sx*h*asp+u[i]*sy*h; } float m = sqrtf(d[0]*d[0]+d[1]*d[1]+d[2]*d[2]); for (int i = 0; i < 3; i++) d[i] /= m; }
        float c[3]; march(o, d, S.cut, 0, c); for (int i = 0; i < 3; i++) a[i] += fminf(c[i], 1.15f)/ns_; }
      memcpy(S.img+(y*S.w+x)*3, a, 12); } }
  return 0; }
#define RD(p, s, n) if (fread(p, s, n, f) != (size_t)(n)) return 1
int main(int ac, char **av) { FILE *f = ac > 1 ? fopen(av[1], "rb") : 0; if (!f) return 1; vanilla = getenv("VANILLA_LIGHT") != 0; fast = getenv("FAST") != 0; int nth = getenv("THREADS") ? atoi(getenv("THREADS")) : 2; if (nth < 1 || nth > 16) nth = 2; int h[6]; RD(h, 4, 6); NX = h[0]; NY = h[1]; NZ = h[2]; ns = h[3]; nt = h[4]; nex = h[5];
  RD(sun, 4, 3); RD(sunC, 4, 3); RD(ambC, 4, 3); RD(skyA, 4, 3); RD(skyB, 4, 3); st = calloc(ns, sizeof(State));
  for (int i = 0; i < ns; i++) { int g[3]; RD(g, 4, 3); st[i].op = g[0]; st[i].em = g[1]; st[i].n = g[2]; st[i].q = malloc(g[2]*sizeof(Quad)+1); RD(st[i].q, sizeof(Quad), g[2]); }
  tex = calloc(nt, sizeof(Tex)); for (int i = 0; i < nt; i++) { RD(&tex[i].w, 4, 2); tex[i].d = malloc(tex[i].w*tex[i].h*4); RD(tex[i].d, 4, tex[i].w*tex[i].h); }
  int n = NX*NY*NZ; grid = malloc(n*2); RD(grid, 2, n); ex = malloc(nex*sizeof(Quad)+1); RD(ex, sizeof(Quad), nex);
  int nm = 0; if (fread(&nm, 4, 1, f) == 1 && nm > 0) { mq = malloc(nm*sizeof(Quad)); mn = malloc(nm*36); RD(mq, sizeof(Quad), nm); RD(mn, 36, nm); Tri *t = malloc(nm*sizeof(Tri)); for (int i = 0; i < nm; i++) { memcpy(t[i].a, mq[i].p, 36); t[i].id = i; } mesh = bvhBuild(t, nm); } fclose(f); lights();
  head = malloc(n*4); memset(head, -1, n*4); int cap = nex*32+16; lnk = malloc(cap*4); lq = malloc(cap*4);
  for (int i = 0; i < nex; i++) { int a[3], b[3]; for (int k = 0; k < 3; k++) { float q = ex[i].p[k], u = ex[i].u[k], v = ex[i].v[k]; a[k] = floorf(q+fminf(0,u)+fminf(0,v)-1e-3f); b[k] = floorf(q+fmaxf(0,u)+fmaxf(0,v)+1e-3f); }
    for (int y = a[1]; y <= b[1]; y++) for (int z = a[2]; z <= b[2]; z++) for (int x = a[0]; x <= b[0]; x++) if (in(x, y, z) && nl < cap) { int c = I(x, y, z); lnk[nl] = head[c]; lq[nl] = i; head[c] = nl++; } }
  while (scanf("%399s %d %d %f %f %f %f %f %f %f %d", S.name, &S.w, &S.h, S.e, S.e+1, S.e+2, S.t, S.t+1, S.t+2, &S.fov, &S.cut) == 11) { S.img = malloc(S.w*S.h*12); S.row = 0;
    pthread_t th[16]; for (int i = 0; i < nth; i++) pthread_create(th+i, 0, work, 0); for (int i = 0; i < nth; i++) pthread_join(th[i], 0);
    f = fopen(S.name, "wb"); if (!f) return 1; fprintf(f, "P6 %d %d 255\n", S.w, S.h); for (int i = 0; i < S.w*S.h*3; i++) { float v = S.img[i]; v = v < .8f ? v : .8f+.2f*(1-expf(-(v-.8f)*4)); fputc(v >= 1 ? 255 : v <= 0 ? 0 : (int)(v*255+.5f), f); } fclose(f); free(S.img); }
  return 0; }
