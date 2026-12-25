// Ray helpers for the mesh kit, loaded with ctypes: ambient occlusion per texel and inside tests.
#include "../preview/bvh.h"
#include <stdint.h>
static int nearest(void *c, const Tri *t, float x, float a, float b, float *m) { (void)t; (void)a; (void)b; *m = x; *(float *)c = x; return 0; }
static int count(void *c, const Tri *t, float x, float a, float b, float *m) { (void)t; (void)x; (void)a; (void)b; (void)m; ++*(int *)c; return 0; }
static Bvh make(int nt, const float *v) { Tri *t = malloc(sizeof(Tri) * (nt + 1)); for (int i = 0; i < nt; i++) { const float *p = v + i * 9; for (int k = 0; k < 3; k++) { t[i].a[k] = p[k]; t[i].u[k] = p[3+k] - p[k]; t[i].v[k] = p[6+k] - p[k]; } t[i].id = i; } return bvhBuild(t, nt); }
static void drop(Bvh *b) { free(b->t); free(b->n); }
// out: 0 = fully open .. 1 = fully closed. sky: share of rays that never hit anything. floor: 1 adds an endless ground at y = 0.
void occlusion(int nt, const float *v, int np, const float *pos, const float *nor, int rays, float dist, int floor, float *out, float *sky) {
  Bvh b = make(nt, v);
  for (int i = 0; i < np; i++) { const float *n = nor + i*3, *p = pos + i*3; float x[3], y[3], l; if (fabsf(n[1]) < .9f) { x[0] = n[2]; x[1] = 0; x[2] = -n[0]; } else { x[0] = 0; x[1] = -n[2]; x[2] = n[1]; }
    l = sqrtf(x[0]*x[0]+x[1]*x[1]+x[2]*x[2]); for (int k = 0; k < 3; k++) x[k] /= l; y[0] = n[1]*x[2]-n[2]*x[1]; y[1] = n[2]*x[0]-n[0]*x[2]; y[2] = n[0]*x[1]-n[1]*x[0];
    float o[3] = {p[0]+n[0]*.003f, p[1]+n[1]*.003f, p[2]+n[2]*.003f}, s = 0; int open = 0;
    for (int r = 0; r < rays; r++) { float z = 1 - (r + .5f) / rays, q = sqrtf(1 - z), a = r * 2.399963f, c = cosf(a) * q, e = sinf(a) * q, w = sqrtf(z), d[3], h = 1e9f; // cosine weighted spiral
      for (int k = 0; k < 3; k++) d[k] = x[k]*c + y[k]*e + n[k]*w;
      bvhRay(&b, o, d, 1e9f, nearest, &h); if (h > 1e8f) open++; if (floor && d[1] < -1e-4f) h = fminf(h, fmaxf(0, o[1] / -d[1])); if (h < dist) { float g = 1 - h / dist; s += g; } }
    out[i] = s / rays; sky[i] = (float)open / rays; }
  drop(&b);
}
// Majority of three parity tests, robust against rays through edges.
void inside(int nt, const float *v, int np, const float *pos, uint8_t *out) {
  static const float D[3][3] = {{.5773f,.5012f,.6447f}, {-.3511f,.8729f,.3387f}, {.2113f,-.7431f,-.6349f}}; Bvh b = make(nt, v);
  for (int i = 0; i < np; i++) { int in = 0; for (int k = 0; k < 3; k++) { int c = 0; bvhRay(&b, pos + i*3, D[k], 1e9f, count, &c); in += c & 1; } out[i] = in >= 2; }
  drop(&b);
}
