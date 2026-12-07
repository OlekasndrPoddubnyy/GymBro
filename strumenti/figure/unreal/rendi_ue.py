# Render MetaHuman per la mappa muscoli: fronte e retro di una persona, stessa inquadratura dei render Blender.
# Si lancia dentro l'editor di Unreal, dalla console (tasto `) con:
#   py "D:/GymBro/strumenti/figure/unreal/rendi_ue.py" donna
#   py "D:/GymBro/strumenti/figure/unreal/rendi_ue.py" donna {"luce":40,"esposizione":0.5}
# Nel livello aperto ci deve essere il MetaHuman con etichetta "Donna" o "Uomo" (nome nell'Outliner).
# Escono out/<chi>_fronte.png e out/<chi>_retro.png, 1120 x 2000 con sfondo trasparente: poi esporta.py come prima.
import json, os, sys
import unreal

QUI = os.path.dirname(os.path.abspath(__file__))
USCITA = os.path.normpath(os.path.join(QUI, "..", "out")).replace("\\", "/")
CARTELLA = "/Game/FigureGymBro"

args = sys.argv[1:]
CHI = args[0] if args else "donna"
P = dict(
    altezza=2000,        # come tutto.sh (altezza 2000, larghezza 0.56)
    campioni=16,         # campioni temporali per pixel
    riscaldamento=64,    # fotogrammi a vuoto: capelli e Lumen si assestano
    luce=30.0,           # lumen per "watt" Blender: scala di tutte le luci
    esposizione=0.0,     # EV in piu' o in meno
    motore="deferred",   # "deferred" (Lumen) o "pathtracer"
    z0=None, h=None,     # piedi e altezza in cm, se i bounds automatici sono larghi
    verso=None,          # direzione in cui guarda la persona, es. [0,1,0], se quella automatica e' sbagliata
)
if len(args) > 1:
    P.update(json.loads(" ".join(args[1:])))

# stesse luci di persona.py: (destra di chi guarda, verso la persona, altezza) in metri, watt, lato in metri, colore
LUCI = [
    ((-2.3, -1.2, 3.6), 220, .45, (1, .95, .90)),
    ((1.8, -2.4, 1.5), 11, 2.0, (.85, .92, 1)),
    ((2.1, 1.3, 2.3), 170, .5, (.80, .90, 1)),
    ((-2.1, 1.3, 1.6), 115, .5, (1, .88, .75)),
    ((-.6, -2.6, .6), 18, 1.4, (.95, .97, 1)),
]

attori = unreal.get_editor_subsystem(unreal.EditorActorSubsystem)
mondo = unreal.get_editor_subsystem(unreal.UnrealEditorSubsystem).get_editor_world()
persona = next((a for a in attori.get_all_level_actors() if a.get_actor_label().lower() == CHI.lower()), None)
if persona is None:
    raise RuntimeError(f'Nel livello non c\'e\' un attore con etichetta "{CHI}"')

# ---- misure: unione dei bounds delle mesh scheletriche (corpo, viso, vestiti), senza capelli
mesh = [c for c in persona.get_components_by_class(unreal.SkeletalMeshComponent) if c.get_skeletal_mesh_asset()]
lo, hi = None, None
for c in mesh:
    o, e, _ = unreal.SystemLibrary.get_component_bounds(c)
    a, b = o - e, o + e
    lo = a if lo is None else unreal.Vector(min(lo.x, a.x), min(lo.y, a.y), min(lo.z, a.z))
    hi = b if hi is None else unreal.Vector(max(hi.x, b.x), max(hi.y, b.y), max(hi.z, b.z))
Z0 = P["z0"] if P["z0"] is not None else lo.z
H = P["h"] if P["h"] is not None else hi.z - Z0
base = persona.get_actor_location()
base = unreal.Vector(base.x, base.y, Z0)
corpo = next((c for c in mesh if c.get_name().lower() == "body"), mesh[0])
# le mesh scheletriche di Unreal guardano verso +Y nello spazio della mesh
verso = unreal.Vector(*P["verso"]) if P["verso"] else corpo.get_right_vector()
verso = unreal.Vector(verso.x, verso.y, 0).normal()
unreal.log(f"FIGURA {CHI}: z0={Z0:.1f} cm, altezza={H:.1f} cm, verso={verso}")

fabbrica = unreal.AssetToolsHelpers.get_asset_tools()
libreria = unreal.EditorAssetLibrary


def sequenza(nome):
    percorso = f"{CARTELLA}/{nome}"
    if libreria.does_asset_exist(percorso):
        libreria.delete_asset(percorso)
    s = fabbrica.create_asset(nome, CARTELLA, unreal.LevelSequence, unreal.LevelSequenceFactoryNew())
    s.set_display_rate(unreal.FrameRate(24, 1))
    s.set_playback_start(0)
    s.set_playback_end(1)
    return s


def spawnabile(s, attore):
    """L'attore vive solo dentro la sequenza: le luci del fronte non illuminano il retro."""
    b = s.add_spawnable_from_instance(attore)
    attori.destroy_actor(attore)
    if not b.find_tracks_by_type(unreal.MovieSceneSpawnTrack):
        t = b.add_track(unreal.MovieSceneSpawnTrack)
        sez = t.add_section()
        sez.set_range(0, 1)
        sez.get_channels()[0].set_default(True)
    return b


def id_binding(s, b):
    try:
        return s.get_portable_binding_id(s, b)
    except AttributeError:
        return s.get_binding_id(b)


def vista(nome):
    d = verso if nome == "fronte" else -verso
    centro = base + unreal.Vector(0, 0, H * .505)
    s = sequenza(f"Seq_{CHI}_{nome}")

    cam = attori.spawn_actor_from_class(unreal.CameraActor, centro + d * 600)
    cam.set_actor_rotation(unreal.MathLibrary.find_look_at_rotation(cam.get_actor_location(), centro), False)
    cc = cam.camera_component
    cc.set_editor_property("projection_mode", unreal.CameraProjectionMode.ORTHOGRAPHIC)
    cc.set_editor_property("ortho_width", H * 1.06 * .56)
    cc.set_editor_property("aspect_ratio", .56)
    cc.set_editor_property("constrain_aspect_ratio", True)
    try:
        cc.set_editor_property("auto_calculate_ortho_planes", False)
    except Exception:
        pass
    cc.set_editor_property("ortho_near_clip_plane", 1.0)
    cc.set_editor_property("ortho_far_clip_plane", 2000.0)
    pp = cc.get_editor_property("post_process_settings")
    for k, v in dict(auto_exposure_method=unreal.AutoExposureMethod.AEM_MANUAL,
                     auto_exposure_apply_physical_camera_exposure=False,
                     auto_exposure_bias=P["esposizione"], vignette_intensity=0.0, bloom_intensity=.15,
                     motion_blur_amount=0.0).items():
        pp.set_editor_property("override_" + k, True)
        pp.set_editor_property(k, v)
    cc.set_editor_property("post_process_settings", pp)
    destra = cam.get_actor_right_vector()

    mira = base + unreal.Vector(0, 0, H * .58)
    for (x, y, z), watt, lato, colore in LUCI:
        pos = base + destra * (x * 100) + d * (-y * 100) + unreal.Vector(0, 0, z * 100)
        l = attori.spawn_actor_from_class(unreal.RectLight, pos)
        l.set_actor_rotation(unreal.MathLibrary.find_look_at_rotation(pos, mira), False)
        lc = l.rect_light_component
        lc.set_editor_property("intensity_units", unreal.LightUnits.LUMENS)
        lc.set_editor_property("intensity", watt * P["luce"])
        lc.set_editor_property("source_width", lato * 100)
        lc.set_editor_property("source_height", lato * 100)
        lc.set_editor_property("attenuation_radius", 2000.0)
        lc.set_editor_property("light_color", unreal.LinearColor(*colore, 1).to_rgbe())
        spawnabile(s, l)

    bc = spawnabile(s, cam)
    taglio = s.add_track(unreal.MovieSceneCameraCutTrack).add_section()
    taglio.set_range(0, 1)
    taglio.set_camera_binding_id(id_binding(s, bc))
    libreria.save_loaded_asset(s)
    return s


def lavoro(coda, s, nome):
    j = coda.allocate_new_job(unreal.MoviePipelineExecutorJob)
    j.job_name = f"{CHI}_{nome}"
    j.sequence = unreal.SoftObjectPath(s.get_path_name())
    j.map = unreal.SoftObjectPath(mondo.get_path_name())
    cfg = j.get_configuration()
    out = cfg.find_or_add_setting_by_class(unreal.MoviePipelineOutputSetting)
    out.output_directory = unreal.DirectoryPath(USCITA)
    out.file_name_format = f"{CHI}_{nome}"
    out.output_resolution = unreal.IntPoint(round(P["altezza"] * .56), P["altezza"])
    out.override_existing_output = True
    if P["motore"] == "pathtracer":
        cfg.find_or_add_setting_by_class(unreal.MoviePipelineDeferredPass_PathTracer)
    else:
        passo = cfg.find_or_add_setting_by_class(unreal.MoviePipelineDeferredPassBase)
        passo.set_editor_property("accumulator_includes_alpha", True)
    png = cfg.find_or_add_setting_by_class(unreal.MoviePipelineImageSequenceOutput_PNG)
    png.set_editor_property("write_alpha", True)
    aa = cfg.find_or_add_setting_by_class(unreal.MoviePipelineAntiAliasingSetting)
    aa.override_anti_aliasing = True
    aa.anti_aliasing_method = unreal.AntiAliasingMethod.AAM_NONE
    aa.spatial_sample_count = 1
    aa.temporal_sample_count = P["campioni"]
    aa.engine_warm_up_count = P["riscaldamento"]
    aa.render_warm_up_count = P["riscaldamento"]
    gioco = cfg.find_or_add_setting_by_class(unreal.MoviePipelineGameOverrideSetting)
    gioco.cinematic_quality_settings = True
    gioco.texture_streaming = unreal.MoviePipelineTextureStreamingMethod.FULLY_LOAD
    cv = cfg.find_or_add_setting_by_class(unreal.MoviePipelineConsoleVariableSetting)
    for k, v in {"r.ForceLOD": 0, "r.SkeletalMeshLODBias": -10, "r.HairStrands.Enable": 1,
                 "r.PostProcessing.PropagateAlpha": 1}.items():
        cv.add_or_update_console_variable(k, v)


if not libreria.does_directory_exist(CARTELLA):
    libreria.make_directory(CARTELLA)
coda_sub = unreal.get_editor_subsystem(unreal.MoviePipelineQueueSubsystem)
coda = coda_sub.get_queue()
coda.delete_all_jobs()
for nome in ("fronte", "retro"):
    lavoro(coda, vista(nome), nome)
coda_sub.render_queue_with_executor(unreal.MoviePipelinePIEExecutor)
unreal.log(f"FIGURA {CHI}: render avviati in {USCITA}")
