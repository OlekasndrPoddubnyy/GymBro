# Figure della mappa muscoli

Script che generano in Blender le quattro figure della mappa muscoli: uomo e donna, fronte e retro.
Producono anche le zone toccabili dei muscoli in `FigureMuscoli.kt`.

## Cosa serve

- **Blender 5.3**, nel percorso standard; un altro percorso si indica con la variabile `BLENDER`.
- **Node.js**, per generare le zone.
- **Due file da scaricare una volta sola:**
  - `add-on-mpfb-v2.0.18.zip`, il plugin MPFB, da [Blender Extensions](https://extensions.blender.org/add-ons/mpfb/) (GPL v3, circa 46 MB);
  - `makehuman_system_assets_cc0.zip`, le risorse MakeHuman, da [MakeHuman Community](https://static.makehumancommunity.org/assets/assetpacks/makehuman_system_assets.html) (CC0, circa 281 MB).
    Il secondo mirror (`files.makehumancommunity.org`) è molto più veloce del primo.

Le risorse MakeHuman sono CC0 e le immagini prodotte si possono usare senza restrizioni
([FAQ MPFB](https://static.makehumancommunity.org/mpfb/faq/use_in_closed_source.html)).

## Preparazione

```bash
bash strumenti/figure/installa.sh percorso/add-on-mpfb-v2.0.18.zip percorso/makehuman_system_assets_cc0.zip
```

Plugin e risorse finiscono in `strumenti/figure/profilo/`, escluso da git.
Il profilo Blender personale non viene toccato.

## Rigenerare tutto

```bash
bash strumenti/figure/tutto.sh
```

Lo script fa i quattro render in `out/` (pochi secondi l'uno con una GPU NVIDIA, tramite OptiX)
e li ritaglia in WebP 712 × 1530 dentro `app/src/main/res/drawable-nodpi/`.
Poi rigenera `app/src/main/java/com/my/gymbro/ui/FigureMuscoli.kt` da `zone.txt`.

Per una prova veloce di una sola vista:

```bash
bash strumenti/figure/rendi.sh donna fronte strumenti/figure/out/prova.png '{"altezza":1100,"campioni":32}'
```

## Dove cambiare le cose

| Cosa | Dove |
|---|---|
| Corpo, età, viso, capelli, carnagione, posa delle braccia | `CONF` in `persona.py` |
| Pantaloncini e top: quote di orlo, vita, elastico e top, in frazioni dell'altezza | `short` e `top` in `CONF` |
| Forma del top (scollo, spalline, vogatore) | `taglio_top` in `forme.py` |
| Barba corta, attaccatura dei capelli, abbronzatura | `colora` in `forme.py` |
| Rilievo muscolare (solchi e gonfiori) | `R` in `forme.py` e `rilievi_extra.py` |
| Luci | funzione `luce` in fondo a `persona.py` |
| Zone toccabili e colorate dei muscoli | `zone.txt` |

Il rilievo e le zone usano le coordinate del render intero 896 × 1600 e descrivono solo la metà destra
(x ≥ 448); l'altra metà è speculare. `griglia.py` sovrappone una griglia ogni 50 px ai render,
per ricalcare le zone:

```bash
bash strumenti/figure/blender.sh -b -P "$PWD/strumenti/figure/griglia.py" -- griglia.png strumenti/figure/out/uomo_fronte.png
```

Se si sposta la figura nel render, vanno aggiornati insieme `zone.txt`, il rilievo e il riquadro
di ritaglio, che compare sia in `esporta.py` sia in `FiguraRealistica.kt` (`RITAGLIO_*`).

## Regole da mantenere

- **Età fissa di 28 anni** (`age=0.523` in `persona.py`): le figure sono sempre adulte.
- **Figure sempre vestite.** Sotto i vestiti la pelle è dipinta del colore della stoffa e levigata,
  così la stoffa non lascia vedere dettagli anatomici. Se cambi le quote dei vestiti, prima fai una prova
  a bassa risoluzione con una pelle già vestita, per esempio `young_caucasian_female_special_suit`.

## MetaHuman (Unreal Engine 5.8)

Le figure si stanno rifacendo con MetaHuman: donna stile idol asiatica allenata, uomo europeo muscoloso.
Il render si fa dentro Unreal, così le immagini restano sotto la licenza di Unreal Engine.

1. Nel livello `Figura_Donna` (o `Figura_Uomo`) c'è il MetaHuman con etichetta `Donna` (o `Uomo`) nell'Outliner.
2. In *Project Settings → Rendering → Post Processing* l'opzione *Enable alpha channel support* è su
   *Allow through tonemapper* (serve per lo sfondo trasparente; poi va riavviato l'editor).
3. Dalla console dell'editor (tasto `` ` ``):
   `py "D:/GymBro/strumenti/figure/unreal/rendi_ue.py" donna`
   Le opzioni vanno in JSON dopo il nome, per esempio `{"luce":40,"esposizione":0.5}`.

Escono `out/donna_fronte.png` e `out/donna_retro.png` (1120 × 2000), poi `esporta.py` come prima.
Luci e inquadratura ricalcano quelle di `persona.py`. Con una posa nuova vanno ricalcate le zone in `zone.txt`.

## Figure da immagini generate (procedura attuale per la donna)

La donna ora viene da un'immagine generata con l'AI (Firefly, modello Nano Banana Pro): una sola immagine
con la vista fronte a sinistra e il retro a destra, sfondo bianco. L'originale è in `sorgenti/donna.webp`.

```bash
bash strumenti/figure/blender.sh -b -P "$PWD/strumenti/figure/prepara.py" -- strumenti/figure/sorgenti/donna.webp donna strumenti/figure/out
bash strumenti/figure/blender.sh -b -P "$PWD/strumenti/figure/esporta.py" -- "$PWD/strumenti/figure/out" "$PWD/app/src/main/res/drawable-nodpi" donna_fronte donna_retro
node strumenti/figure/genera.js strumenti/figure/zone.txt app/src/main/java/com/my/gymbro/ui/FigureMuscoli.kt strumenti/figure/out/punti.json
```

`prepara.py` scontorna sul bianco, separa le due viste, mette l'asse del corpo a metà e scala la figura
dentro il riquadro dell'app. Con una sorgente più grande (upscale) basta sostituire il file e rilanciare.

La posa non è simmetrica: in `zone.txt` le zone scritte `MUSCOLO!:` descrivono la zona intera
e non vengono specchiate. Per controllare le zone sopra la figura:

```bash
bash strumenti/figure/blender.sh -b -P "$PWD/strumenti/figure/lente.py" -- strumenti/figure/out/z.png strumenti/figure/out/donna_fronte.png 60 300 860 1580 1 DONNA_FRONTE
```
