"""Runs the live variants, the app's grip and the grip candidates over every clip, caching masks in ../work/out/.
  run.py live      - live-loop variants (app.Live and cands.Live*) -> out/<clip>/live_<name>.npz
  run.py grip      - the app's grip at every frame (target = the app's tracked mask of the previous pass) + cheap variants
  run.py refine X  - one grip refiner over every clip's saved grip inputs (X: mobilesam effsam slimsam u2netp isnet biref)
  run.py all       - all of the above
Add --force to recompute. Masks are stored at the GT size (long side 640)."""
import json, os, sys, time
import cv2
import numpy as np
from PIL import Image
from scipy import ndimage as ndi

from common import ROOT, lowprio
from clips import CLIPS
import app, cands

OUT = os.path.join(ROOT, "work", "out")
FORCE = "--force" in sys.argv


def frames(clip):
    d = os.path.join(ROOT, "frames", clip)
    return [np.asarray(Image.open(os.path.join(d, f)).convert("RGB")) for f in sorted(os.listdir(d))]


def gts(clip):
    """GT masks (bool, long side 640); None where the frame was dropped after the visual check."""
    d = os.path.join(ROOT, "gt", clip); n = len(os.listdir(os.path.join(ROOT, "frames", clip)))
    return [np.asarray(Image.open(p)) > 127 if os.path.exists(p := os.path.join(d, f"{i + 1:03d}.png")) else None for i in range(n)]


def claw_of(gt, W, H):
    """The claw tip: the GT's innermost point (frame px), None if the GT is empty."""
    if gt is None or gt.sum() < 0.002 * gt.size: return None
    dt = ndi.distance_transform_edt(np.pad(gt, 1))[1:-1, 1:-1]
    y, x = np.unravel_index(np.argmax(dt), dt.shape)
    return ((x + 0.5) * W / gt.shape[1], (y + 0.5) * H / gt.shape[0])


def to640(a, shape, thr=0.5):
    """Frame-size 0..1 map -> bool at GT size (area resample, then cut)."""
    return cv2.resize(a.astype(np.float32), (shape[1], shape[0]), interpolation=cv2.INTER_AREA) >= thr


def save(fn_, **kw):
    os.makedirs(os.path.dirname(fn_), exist_ok=True); np.savez_compressed(fn_, **kw)


def family(kind): return "person" if kind == "person" else "animal"


def live_variants(M):
    return {"L0": app.Live(M), "L1_thr05": cands.LiveThr(M, 0.5), "L2_crop": cands.LiveCrop(M), "L3_ema": cands.LiveEma(M, 0.5),
            "L4_crop_ema": cands.LiveCrop(M, 0.5), "L5_selfie": cands.LiveSelfie(M), "L6_any": cands.any_animal(app.Live(M)),
            "L7_any_crop": cands.any_animal(cands.LiveCrop(M)), "L8_face_head": cands.face(app.Live(M), "head"),
            "L9_face_det": cands.face(app.Live(M), "det"), "L10_any_crop_head": cands.face(cands.any_animal(cands.LiveCrop(M)), "head"),
            "L11_any_crop_det": cands.face(cands.any_animal(cands.LiveCrop(M)), "det")}


def stage_live(M):
    for clip, (_, _, _, kind) in CLIPS.items():
        F = frames(clip); fam = family(kind)
        for name in live_variants(M):
            p = os.path.join(OUT, clip, f"live_{name}.npz")
            if os.path.exists(p) and not FORCE: continue
            L = live_variants(M)[name]; M.ms.clear(); t0 = time.perf_counter()
            bits, kinds, sure, both = [], [], [], []
            for i, f in enumerate(F):
                o = L.step(f, i * 300)
                m = o[fam]
                H, W = f.shape[:2]; gw, gh = app.grid_size(W, H)
                bits.append(m["bits"] if m is not None else np.zeros((gh, gw), bool))
                kinds.append(m["kind"] if m is not None else "")
                sure.append(any(s is m for s in o["sure"]) if m is not None else False)
            ms = (time.perf_counter() - t0) * 1000 / len(F)
            save(p, bits=np.array(bits), kinds=np.array(kinds), sure=np.array(sure), ms=ms,
                 parts=json.dumps({k: float(np.median(v)) for k, v in M.ms.items()}))
            print(clip, name, f"{ms:.0f} ms/frame", flush=True)


def stage_grip(M):
    for clip, (_, _, _, kind) in CLIPS.items():
        p = os.path.join(OUT, clip, "grip_inputs.npz")
        if os.path.exists(p) and not FORCE: continue
        F, G = frames(clip), gts(clip); fam = family(kind)
        live = np.load(os.path.join(OUT, clip, "live_L0.npz"))
        kinds = live["kinds"]
        L = app.Live(M)
        res = {k: [] for k in ["G0", "G0_sharp", "P_keep_others", "P_noclip", "P_mc_full", "P_small", "A_touch1280", "touch_only"]}
        inp = dict(idx=[], m=[], src=[], inner=[], tip=[], path=[], sharp_k=[], oracle=[])
        for i in range(1, len(F)):
            f = F[i]; H, W = f.shape[:2]; gw, gh = app.grid_size(W, H)
            claw = claw_of(G[i], W, H)
            if claw is None: continue                          # nothing to grab
            oracle = not kinds[i - 1]
            if oracle:   # the app outlined nothing a pass ago: the GT on the grid stands in so the cut-out is still measured
                gg = G[i - 1] if G[i - 1] is not None else G[i]
                target = dict(kind="person" if fam == "person" else "animal",
                              bits=cv2.resize(gg.astype(np.uint8), (gw, gh), interpolation=cv2.INTER_AREA) > 0)
                if not target["bits"].any(): continue
            else:
                target = dict(kind=str(kinds[i - 1]), bits=live["bits"][i - 1])
            cell = (min(gw - 1, int(claw[0] / W * gw)), min(gh - 1, int(claw[1] / H * gh)))
            m = app.grip_target(L, M, f, target, cell)
            a, path, src = app.make_grip(M, f, m, cell)
            shp = G[i].shape
            inner = app.src_of(m["bits"], W, H, 0.0); tip = ((cell[0] + 0.5) * W / gw, (cell[1] + 0.5) * H / gh)
            inp["idx"].append(i); inp["m"].append(m["bits"]); inp["src"].append(src); inp["inner"].append(inner or src)
            inp["tip"].append(tip); inp["path"].append(path); inp["oracle"].append(oracle)
            res["G0"].append(to640(a, shp))
            # the sharpest of the last 3 frames (Laplacian variance inside the grab box), same target and claw
            ks = [k for k in range(max(0, i - 2), i + 1) if G[k] is not None]
            k = max(ks, key=lambda k: cands.lap_sharpness(F[k], src)); inp["sharp_k"].append(k)
            if k == i: res["G0_sharp"].append(res["G0"][-1])
            else:
                mk = app.grip_target(L, M, F[k], target, cell)
                res["G0_sharp"].append(to640(app.make_grip(M, F[k], mk, cell)[0], shp))
            bits = m["bits"]
            if fam == "person":
                pa = app.person_alpha(M, f, src, tip, others_bg=False)
                res["P_keep_others"].append(to640(app.place(pa, src, W, H) * app.grid_alpha(app.grown(bits, 2), W, H), shp))
                pa = app.person_alpha(M, f, src, tip)
                res["P_noclip"].append(to640(app.place(pa, src, W, H), shp))
                # multiclass on the whole frame, cut to src
                conf = M.selfie_multi(f); pm = 1 - conf[0] - conf[5]
                l, t, r, b = src; full = np.zeros((H, W), np.float32); full[t:b, l:r] = pm[t:b, l:r]
                res["P_mc_full"].append(to640(piece_tip(full, tip), shp))
                pa = app.person_alpha(M, f, src, tip, model="small")
                res["P_small"].append(to640(app.place(pa, src, W, H) * app.grid_alpha(app.grown(bits, 2), W, H), shp))
            else:
                a2 = app.animal_alpha(M, f, src, inner or src, tip, touch_side=1280)
                res["A_touch1280"].append(to640(app.place(a2, src, W, H) if a2 is not None else app.grid_alpha(bits, W, H), shp))
            # magic touch alone at the claw tip (whole frame <= 720), cut to src, the tip's piece
            s = 720 / max(W, H); sm = app.scaled(f, round(W * s), round(H * s)) if s < 1 else f
            t_ = M.touch_mask(sm, tip[0] / W, tip[1] / H); t_ = cv2.resize(t_, (W, H), interpolation=cv2.INTER_NEAREST)
            res["touch_only"].append(to640(piece_tip(cut(t_, src), tip), shp))
        res = {k: np.array(v) for k, v in res.items() if v}
        save(p, **{k: np.array(v) for k, v in inp.items()}, ms=json.dumps({k: float(np.median(v)) for k, v in M.ms.items()}))
        for k, v in res.items(): save(os.path.join(OUT, clip, f"grip_{k}.npz"), masks=v)
        print(clip, "grip", len(inp["idx"]), "grabs", dict(zip(*np.unique(inp["path"], return_counts=True))) if inp["path"] else {}, flush=True)
        M.ms.clear()


def cut(a, src):
    l, t, r, b = src; o = np.zeros_like(a); o[t:b, l:r] = a[t:b, l:r]; return o


def piece_tip(a, tip, thr=0.5):
    on = a > thr
    H, W = on.shape
    p = app.piece_at(on, min(W - 1, int(tip[0])), min(H - 1, int(tip[1])))
    return p.astype(np.float32) if p is not None else np.zeros((H, W), np.float32)


SUBSET = {"isnet": 2, "effsam": 3, "slimsam": 3, "biref": 6}   # too slow on this CPU (5-70 s per grab): every k-th grab
REFINERS = {"mobilesam": cands.MobileSam, "effsam": cands.EffSam, "slimsam": cands.SlimSam,
            "u2netp": lambda: cands.Salient("u2netp"), "isnet": lambda: cands.Salient("isnet"), "biref": cands.BiRefLite}


def stage_refine(name):
    R = None
    for clip in CLIPS:
        p = os.path.join(OUT, clip, f"grip_R_{name}.npz")
        if os.path.exists(p) and not FORCE: continue
        R = R or REFINERS[name]()
        F, G = frames(clip), gts(clip); inp = np.load(os.path.join(OUT, clip, "grip_inputs.npz"))
        cands.Timer.ms.clear(); out = []
        sel = list(range(0, len(inp["idx"]), SUBSET.get(name, 1)))   # too slow for every grab: every k-th grab only
        for j in sel:
            i, src, inner, tip = inp["idx"][j], inp["src"][j], inp["inner"][j], inp["tip"][j]
            f = F[i]; src = tuple(int(v) for v in src); inner = tuple(int(v) for v in inner)
            box = inner if name in ("mobilesam", "effsam", "slimsam") else src   # SAMs get the tight box, salient models the padded crop
            a = R(f, box, tuple(float(v) for v in tip))
            out.append(to640(piece_tip(cut(a, src), tip), G[i].shape))
        save(p, masks=np.array(out), sel=np.array(sel, int), ms=float(np.median(next(iter(cands.Timer.ms.values()))[1:] or [0])) if cands.Timer.ms else 0.0)
        print(clip, name, len(out), flush=True)


if __name__ == "__main__":
    lowprio()
    a = [x for x in sys.argv[1:] if not x.startswith("--")]
    if not a or a[0] in ("live", "all") or a[0] == "grip":
        M = app.Models()
        if not a or a[0] in ("live", "all"): stage_live(M)
        if not a or a[0] in ("grip", "all"): stage_grip(M)
    if a and a[0] == "refine": stage_refine(a[1])
    if not a or a[0] == "all":
        for k in REFINERS: stage_refine(k)
