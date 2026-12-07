# Ingrandimento con griglia per ricalcare le zone (coordinate del render 896x1600):
# linee ogni 10 px, piu' marcate ogni 50, rosse ogni 100. Se c'e' zone.txt e una vista, disegna anche le zone.
# Uso: blender.sh -b -P lente.py -- uscita.png figura.png x0 y0 x1 y1 zoom [VISTA]
import bpy, sys, os, numpy as np
a = sys.argv[sys.argv.index('--') + 1:]
out, src = a[0], a[1]
x0, y0, x1, y1, z = map(int, a[2:7])
vista = a[7] if len(a) > 7 else None
i = bpy.data.images.load(os.path.abspath(src)); i.scale(896, 1600)
p = np.array(i.pixels[:], np.float32).reshape(1600, 896, 4)[::-1]
c = p[..., :3] * p[..., 3:] + .08 * (1 - p[..., 3:])

if vista:
    # zone: bordo giallo, campionando la spezzata chiusa (meta' destra e speculare)
    righe = open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'zone.txt'), encoding='utf8').read().split('\n')
    dentro = False
    for r in righe:
        if r.startswith('@'): dentro = r[1:].strip() == vista; continue
        if not dentro or not r.strip() or r[0] == '#': continue
        nome, resto = r.split(': ')
        for t in resto.split(' | '):
            q = [tuple(map(float, s.split(','))) for s in t.split()]
            for (ax, ay), (bx, by) in zip(q, q[1:] + q[:1]):
                for s in np.linspace(0, 1, 60):
                    x, y = ax + (bx - ax) * s, ay + (by - ay) * s
                    for xx in ((x,) if nome.endswith('!') else (x, 896 - x)):
                        xi, yi = int(round(xx)), int(round(y))
                        if 0 <= xi < 896 and 0 <= yi < 1600: c[yi, xi] = (1, .9, 0)

c = c[y0:y1, x0:x1]
c = np.repeat(np.repeat(c, z, 0), z, 1)
for v in range((y0 + 9) // 10 * 10, y1, 10):
    k = (v - y0) * z
    col, o = ((1, .2, .2), .8) if v % 100 == 0 else (((0, .85, 1), .55) if v % 50 == 0 else ((0, .85, 1), .18))
    c[k] = c[k] * (1 - o) + np.array(col) * o
for v in range((x0 + 9) // 10 * 10, x1, 10):
    k = (v - x0) * z
    col, o = ((1, .2, .2), .8) if v % 100 == 0 else (((0, .85, 1), .55) if v % 50 == 0 else ((0, .85, 1), .18))
    c[:, k] = c[:, k] * (1 - o) + np.array(col) * o
h, w = c.shape[:2]
o = bpy.data.images.new('o', w, h, alpha=True)
o.pixels = np.concatenate([c, np.ones((h, w, 1))], 2)[::-1].astype(np.float32).ravel()
o.filepath_raw = os.path.abspath(out); o.file_format = 'PNG'; o.save()
