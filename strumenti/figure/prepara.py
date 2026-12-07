# Da un'immagine generata (vista fronte a sinistra, retro a destra, sfondo bianco)
# alle due figure nel formato dei render: 1120 x 2000, sfondo trasparente, asse del corpo a meta'.
# Uso: blender.sh -b -P prepara.py -- sorgenti/donna.webp donna out
import bpy, sys, os
import numpy as np

src, chi, dst = sys.argv[sys.argv.index("--") + 1:]
W, H = 1120, 2000
K = H / 1600                      # coordinate del render 896 x 1600
TESTA, PIEDI = 40 * K, 1556 * K   # cima dei capelli e pianta dei piedi, come nei render

img = bpy.data.images.load(os.path.abspath(src))
w, h = img.size
a = np.array(img.pixels[:], np.float32).reshape(h, w, 4)[::-1, :, :3].copy()  # riga 0 in alto


def scontorna(c):
    """Alfa dallo sfondo bianco: riempimento dai bordi sui pixel quasi bianchi, poi bordo morbido."""
    bianco = 1 - c.min(2)                       # 0 sul bianco puro
    grigio = (c.max(2) - c.min(2)) < .06
    vicino = (bianco < .10) & grigio
    # in basso anche l'ombra grigia sul pavimento e' sfondo
    pavimento = np.zeros_like(vicino)
    pavimento[int(len(c) * .9):] = True
    vicino |= pavimento & grigio & (bianco < .40)
    fondo = np.zeros_like(vicino)
    fondo[0], fondo[-1], fondo[:, 0], fondo[:, -1] = vicino[0], vicino[-1], vicino[:, 0], vicino[:, -1]
    while True:
        g = fondo.copy()
        g[1:] |= fondo[:-1]; g[:-1] |= fondo[1:]; g[:, 1:] |= fondo[:, :-1]; g[:, :-1] |= fondo[:, 1:]
        g &= vicino
        if (g == fondo).all():
            break
        fondo = g
    def allarga(m, volte):
        for _ in range(volte):
            g = m.copy()
            g[1:] |= m[:-1]; g[:-1] |= m[1:]; g[:, 1:] |= m[:, :-1]; g[:, :-1] |= m[:, 1:]
            m = g
        return m
    # alfa: 0 sul fondo, 1 dentro; nella fascia di bordo dipende da quanto il pixel e' lontano dal bianco
    alfa = np.where(fondo, 0.0, 1.0)
    fascia = allarga(fondo, 2) & ~fondo
    alfa[fascia] = np.clip((bianco[fascia] - .03) / .30, 0, 1)
    # toglie il bianco mescolato nei pixel di bordo
    m = np.maximum(alfa, 1e-3)[..., None]
    colore = np.clip((c - (1 - m)) / m, 0, 1)
    return colore, alfa


def figura(c):
    colore, alfa = scontorna(c)
    pieno = alfa > .5
    righe = np.flatnonzero(pieno.any(1))
    alto, basso = righe[0], righe[-1]
    # asse: media dei centri della sagoma tra spalle e caviglie (la figura e' simmetrica)
    centri = []
    for y in range(int(alto + .15 * (basso - alto)), int(alto + .90 * (basso - alto))):
        xs = np.flatnonzero(pieno[y])
        if len(xs):
            centri.append((xs[0] + xs[-1]) / 2)
    asse = float(np.median(centri))
    xs = np.flatnonzero(pieno.any(0))
    return colore, alfa, alto, basso, asse, max(asse - xs[0], xs[-1] - asse)


viste = {"fronte": a[:, : w // 2], "retro": a[:, w // 2:]}
dati = {n: figura(c) for n, c in viste.items()}
# deve stare nel riquadro dell'app: x 92..804 del render 896 (meta' larghezza 356, con un po' di margine)
scala = min((PIEDI - TESTA) / max(d[3] - d[2] for d in dati.values()),
            348 * K / max(d[5] for d in dati.values()))

for nome, (colore, alfa, alto, basso, asse, _) in dati.items():
    hh, ww = alfa.shape
    rgba = np.concatenate([colore * alfa[..., None], alfa[..., None]], 2)  # premoltiplicato per il ricampionamento
    # mappa inversa: pixel d'uscita -> pixel sorgente (bilineare)
    ys = (np.arange(H) - PIEDI) / scala + basso
    xs = (np.arange(W) - W / 2) / scala + asse
    y0 = np.clip(np.floor(ys).astype(int), 0, hh - 2); fy = np.clip(ys - y0, 0, 1)
    x0 = np.clip(np.floor(xs).astype(int), 0, ww - 2); fx = np.clip(xs - x0, 0, 1)
    p = lambda dy, dx: rgba[(y0 + dy)[:, None], (x0 + dx)[None, :]]
    o = (p(0, 0) * (1 - fx)[None, :, None] + p(0, 1) * fx[None, :, None]) * (1 - fy)[:, None, None] + \
        (p(1, 0) * (1 - fx)[None, :, None] + p(1, 1) * fx[None, :, None]) * fy[:, None, None]
    fuori = ((ys < 0) | (ys > hh - 1))[:, None] | ((xs < 0) | (xs > ww - 1))[None, :]
    o[fuori] = 0
    al = o[..., 3:]
    o[..., :3] = np.where(al > 1e-4, o[..., :3] / np.maximum(al, 1e-4), 0)
    out = bpy.data.images.new(nome, W, H, alpha=True)
    out.pixels = o[::-1].astype(np.float32).ravel()
    out.filepath_raw = os.path.abspath(os.path.join(dst, f"{chi}_{nome}.png"))
    out.file_format = "PNG"
    out.save()
    print("FIGURA", nome, "altezza sorgente", basso - alto, "scala", round(scala, 3), "asse", round(asse, 1))
