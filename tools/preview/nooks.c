// Behind nooks.py: where a hider can lock itself, where it gets to by locking and letting go, and from how many seeker eyes each such cell can be hit.
#include "level.c"
static const int DD[6][3] = {{0,-1,0},{0,1,0},{0,0,-1},{0,0,1},{-1,0,0},{1,0,0}};
static int meshIn(const World *w, const float *b) { for (int k = w->head[IX((int)floorf(b[0]+.01f), (int)floorf(b[1]+.01f), (int)floorf(b[2]+.01f))]; k >= 0; k = w->next[k]) { const float *c = w->ex + w->who[k] * 6; if (c[0] < b[3] && c[3] > b[0] && c[1] < b[4] && c[4] > b[1] && c[2] < b[5] && c[5] > b[2]) return 1; } return 0; }
// out: per cell bits 0..5 = can hang on that side, 6 = a full block fits, 7 = a flower pot fits. empty: per state. Returns new cells.
int locks(const World *w, int n, const float *p, float eye, float reach, const unsigned char *empty, const float *play, int nban, const float *ban, unsigned char *out) {
  int R = (int)ceilf(reach) + 1, found = 0;
  for (int i = 0; i < n; i++) { const float *s = p + i * 3; float e[3] = {s[0], s[1] + eye, s[2]};
    for (int y = (int)floorf(e[1]) - R; y <= (int)floorf(e[1]) + R; y++) for (int z = (int)floorf(e[2]) - R; z <= (int)floorf(e[2]) + R; z++) for (int x = (int)floorf(e[0]) - R; x <= (int)floorf(e[0]) + R; x++) {
      if (!in(w, x, y, z)) continue; int q = IX(x, y, z); if (!empty[w->g[q]] || (out[q] & 63) == 63) continue;
      float cx = x + .5f, cz = z + .5f; if (cx < play[0] - .2f || cx > play[3] + .2f || cz < play[2] - .2f || cz > play[5] + .2f || y < play[1] - .3f || y > play[4]) continue;
      int bad = 0; for (int k = 0; k < nban && !bad; k++) { const float *b = ban + k * 6; bad = cx >= b[0] && cx < b[3] && y >= b[1] && y < b[4] && cz >= b[2] && cz < b[5]; } if (bad) continue;
      int fit = out[q] & 192; if (!fit) { float a[6] = {x+.125f, y+.125f, z+.125f, x+.875f, y+.875f, z+.875f}, b[6] = {x+.41f, y+.1f, z+.41f, x+.59f, y+.3f, z+.59f}; fit = (meshIn(w, a) ? 0 : 64) | (meshIn(w, b) ? 0 : 128); if (!fit) continue; }
      for (int d = 0; d < 6; d++) { if (out[q] >> d & 1) continue; int a = x + DD[d][0], b = y + DD[d][1], c = z + DD[d][2]; if (!in(w, a, b, c)) continue; int st = w->g[IX(a, b, c)]; if (w->off[st] == w->off[st+1]) continue;
        float o[3] = {e[0], e[1], e[2]}; if (!d) { float rise = y - s[1]; if (rise > 1.25f) continue; if (rise > 0) { if (!freeBox(w, s[0]-.2f, s[1], s[2]-.2f, s[0]+.2f, s[1]+rise+.9f, s[2]+.2f)) continue; o[1] += rise; } }
        int ok = 0; for (int k = 0; k < 5 && !ok; k++) { float u = k == 1 ? -.35f : k == 2 ? .35f : 0, v = k == 3 ? -.35f : k == 4 ? .35f : 0, t[3]; int ax = DD[d][0] ? 0 : DD[d][1] ? 1 : 2, i1 = (ax + 1) % 3, i2 = (ax + 2) % 3; float m[3] = {x+.5f, y+.5f, z+.5f};
          t[ax] = m[ax] + DD[d][ax] * .49f; t[i1] = m[i1] + u; t[i2] = m[i2] + v; float dx = t[0]-o[0], dy = t[1]-o[1], dz = t[2]-o[2]; if (dx*dx+dy*dy+dz*dz > reach*reach) continue; ok = clearLine(w, o, t); }
        if (ok) { if (!(out[q] & 63)) found++; out[q] |= 1 << d | fit; } } } }
  return found; }
// Floor under a body let go in this cell; -1 = none. A body already stuck returns -2.
float drop(const World *w, float x, float y, float z, float wide, float high) { float r = wide / 2; if (!freeBox(w, x-r, y, z-r, x+r, y+high, z+r)) return -2; for (float f = y; f > 0; f -= .0625f) if (!freeBox(w, x-r, f-.0625f, z-r, x+r, f+high-.0625f, z+r)) return f; return -1; }
// eyes that can hit each target box (6 floats); cap. first: index of one of them.
void hits(const World *w, int n, const float *box, int ne, const float *eye, float range, int cap, int *seen, int *first) {
  for (int i = 0; i < n; i++) { const float *b = box + i * 6; float pt[30][3]; int m = 0; float c[3] = {(b[0]+b[3])/2, (b[1]+b[4])/2, (b[2]+b[5])/2};
    for (int d = 0; d < 6; d++) for (int k = 0; k < 5; k++) { int ax = DD[d][0] ? 0 : DD[d][1] ? 1 : 2, i1 = (ax + 1) % 3, i2 = (ax + 2) % 3; float *t = pt[m], h[3] = {(b[3]-b[0])/2, (b[4]-b[1])/2, (b[5]-b[2])/2}; t[ax] = c[ax] + DD[d][ax] * (h[ax] + .015f); t[i1] = c[i1] + (k == 1 ? -.8f : k == 2 ? .8f : 0) * h[i1]; t[i2] = c[i2] + (k == 3 ? -.8f : k == 4 ? .8f : 0) * h[i2];
      if (freeBox(w, t[0]-.002f, t[1]-.002f, t[2]-.002f, t[0]+.002f, t[1]+.002f, t[2]+.002f)) m++; }
    seen[i] = 0; first[i] = -1; if (!m) { seen[i] = -1; continue; }
    for (int e = 0; e < ne && seen[i] < cap; e++) { const float *o = eye + e * 3; float dx = o[0]-c[0], dy = o[1]-c[1], dz = o[2]-c[2]; if (dx*dx+dy*dy+dz*dz > range*range) continue; for (int k = 0; k < m; k++) if (clearLine(w, o, pt[k])) { if (!seen[i]++) first[i] = e; break; } } } }
// Spots that cannot get back to the first ones: directed neighbours, reversed. ok[i] = 1 when a way leads to a seed.
void back(int n, const int *nbr, int ns, const int *seed, unsigned char *ok) { int *head = malloc(n * 4), *nx = malloc(n * 16), *q = malloc(n * 4), h = 0, t = 0; memset(head, -1, n * 4); memset(ok, 0, n);
  for (int i = 0; i < n; i++) for (int d = 0; d < 4; d++) { int j = nbr[i*4+d]; if (j < 0) { nx[i*4+d] = -1; continue; } nx[i*4+d] = head[j]; head[j] = i * 4 + d; } for (int i = 0; i < ns; i++) { ok[seed[i]] = 1; q[t++] = seed[i]; }
  while (h < t) { int a = q[h++]; for (int k = head[a]; k >= 0; k = nx[k]) { int b = k / 4; if (!ok[b]) { ok[b] = 1; q[t++] = b; } } } free(head); free(nx); free(q); }
