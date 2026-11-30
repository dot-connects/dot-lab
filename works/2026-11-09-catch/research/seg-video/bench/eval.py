"""Scores the cached masks (../work/out) against the GT: live IoU + flicker + labels, grip IoU + boundary F, per clip and
pooled (persons / animals). eval.py [--strips BEST_PERSON BEST_ANIMAL] -> markdown tables on stdout, ../work/scores.json,
failure strips in ../strips/ (GT green | current red | best blue)."""
import json, os, sys
import cv2
import numpy as np
from PIL import Image
from scipy import ndimage as ndi

from common import ROOT
from clips import CLIPS
from run import OUT, gts, family

LIVE = ["L0", "L1_thr05", "L2_crop", "L3_ema", "L4_crop_ema", "L5_selfie", "L6_any", "L7_any_crop", "L8_face_head", "L9_face_det",
        "L10_any_crop_head", "L11_any_crop_det"]
GRIP = ["G0", "G0_sharp", "P_keep_others", "P_noclip", "P_mc_full", "P_small", "A_touch1280", "touch_only",
        "R_mobilesam", "R_effsam", "R_slimsam", "R_u2netp", "R_isnet", "R_biref"]


def edge(m): return m & ~ndi.binary_erosion(m)


def score(pred, gt, tol):
    i = (pred & gt).sum(); u = (pred | gt).sum()
    iou = 1.0 if u == 0 else i / u
    ep, eg = edge(pred), edge(gt)
    if not ep.any() or not eg.any(): return iou, 0.0
    dg = ndi.distance_transform_edt(~eg); dp = ndi.distance_transform_edt(~ep)
    P = (dg[ep] <= tol).mean(); R = (dp[eg] <= tol).mean()
    return iou, 0.0 if P + R == 0 else 2 * P * R / (P + R)


def up(bits, shape):
    return cv2.resize(bits.astype(np.uint8), (shape[1], shape[0]), interpolation=cv2.INTER_NEAREST) > 0


def present(g): return g is not None and g.sum() >= 0.002 * g.size


def live_scores(clip, name):
    G = gts(clip); d = np.load(os.path.join(OUT, clip, f"live_{name}.npz"))
    rows = []; prev = None; prevkind = ""
    for i, g in enumerate(G):
        if g is None: prev = None; continue
        m = up(d["bits"][i], g.shape)
        lab, n = ndi.label(m)
        touch = np.unique(lab[ndi.binary_dilation(g, iterations=4) & m]); touch = touch[touch > 0]
        mt = np.isin(lab, touch)
        k = str(d["kinds"][i])
        r = dict(i=i, present=present(g), any=bool(m.any()), sure=bool(d["sure"][i]), kind=k,
                 held=bool(i > 0 and m.any() and np.array_equal(d["bits"][i], d["bits"][i - 1])))   # Tracker re-showing a stale mask
        if r["present"]:
            r["iou"] = score(mt, g, 1)[0]
            r["vanish"] = not mt.any()
            r["drop"] = prev is not None and r["iou"] < prev - 0.2
            r["flip"] = bool(k and prevkind and k != prevkind)
            prev = r["iou"]
        else: prev = None
        if k: prevkind = k
        rows.append(r)
    return rows, float(d["ms"]), json.loads(str(d["parts"]))


def grip_scores(clip, name):
    p = os.path.join(OUT, clip, f"grip_{name}.npz")
    if not os.path.exists(p): return None
    G = gts(clip); inp = np.load(os.path.join(OUT, clip, "grip_inputs.npz")); d = np.load(p)
    idx = inp["sharp_k"] if name == "G0_sharp" else inp["idx"]
    sel = list(d["sel"]) if "sel" in d else list(range(len(idx)))
    out = []
    for j, m in zip(sel, d["masks"]):
        i = idx[j]
        g = G[i]; tol = 0.01 * np.hypot(*g.shape)
        iou, bf = score(m, g, tol)
        out.append(dict(i=int(i), j=j, iou=iou, bf=bf, oracle=bool(inp["oracle"][j]) if "oracle" in inp else False))
    return out, float(d["ms"]) if "ms" in d else None


def summarize():
    S = {"live": {}, "grip": {}, "clips": {}}
    for clip, (_, _, _, kind) in CLIPS.items():
        fam = family(kind); G = gts(clip)
        n_present = sum(present(g) for g in G[1:])
        inp = np.load(os.path.join(OUT, clip, "grip_inputs.npz"))
        S["clips"][clip] = dict(fam=fam, frames=len(G), present=sum(present(g) for g in G), dropped=sum(g is None for g in G),
                                grabs=len(inp["idx"]), no_target=int(inp["oracle"].sum()) if "oracle" in inp else n_present - len(inp["idx"]), paths=list(map(str, inp["path"])))
        for name in LIVE:
            if not os.path.exists(os.path.join(OUT, clip, f"live_{name}.npz")): continue
            rows, ms, parts = live_scores(clip, name)
            S["live"].setdefault(name, {})[clip] = dict(rows=rows, ms=ms, parts=parts)
        for name in GRIP:
            r = grip_scores(clip, name)
            if r: S["grip"].setdefault(name, {})[clip] = dict(rows=r[0], ms=r[1])
    return S


def pooled_live(S, name, fam):
    if name not in S["live"]: return None
    R = [r for c, v in S["live"][name].items() if S["clips"][c]["fam"] == fam for r in v["rows"] if r["present"]]
    if not R: return None
    iou = np.array([r["iou"] for r in R])
    van = sum(r["vanish"] for r in R); drop = sum(r["drop"] for r in R)
    false = sum(r["any"] for c, v in S["live"][name].items() if S["clips"][c]["fam"] == fam for r in v["rows"] if not r["present"])
    absent = sum(1 for c, v in S["live"][name].items() if S["clips"][c]["fam"] == fam for r in v["rows"] if not r["present"])
    return dict(n=len(R), miou=iou.mean(), med=np.median(iou), lt05=(iou < 0.5).sum(), vanish=van, drop=drop,
                flicker=(van + drop) / len(R), sure=np.mean([r["sure"] for r in R]), flips=sum(r["flip"] for r in R), held=sum(r["held"] for r in R),
                false=false, absent=absent, ms=np.mean([v["ms"] for c, v in S["live"][name].items() if S["clips"][c]["fam"] == fam]))


def pooled_grip(S, name, fam, keep=None):
    if name not in S["grip"]: return None
    R = [r for c, v in S["grip"][name].items() if S["clips"][c]["fam"] == fam for r in v["rows"] if keep is None or (c, r["j"]) in keep]
    if not R: return None
    iou = np.array([r["iou"] for r in R]); bf = np.array([r["bf"] for r in R])
    ms = [v["ms"] for c, v in S["grip"][name].items() if S["clips"][c]["fam"] == fam and v["ms"]]
    return dict(n=len(R), miou=iou.mean(), med=np.median(iou), lt07=(iou < 0.7).sum(), bf=bf.mean(), ms=np.median(ms) if ms else None)


def report(S):
    for fam in ("person", "animal"):
        print(f"\n### live {fam}\n\n| 방법 | 프레임 | mIoU | 중앙 | IoU<0.5 | 사라짐 | 0.2↓ | 깜빡임률 | 묵은 마스크 | 라벨 표시 | 종류 바뀜 | 없는데 표시 | ms/frame |\n|---|---|---|---|---|---|---|---|---|---|---|---|---|")
        for name in LIVE:
            p = pooled_live(S, name, fam)
            if p is None: continue
            print(f"| {name} | {p['n']} | {p['miou']:.3f} | {p['med']:.3f} | {p['lt05']} | {p['vanish']} | {p['drop']} | {p['flicker']:.1%} | "
                  f"{p['held']} | {p['sure']:.0%} | {p['flips']} | {p['false']}/{p['absent']} | {p['ms']:.0f} |")
        print(f"\n### grip {fam}\n\n| 방법 | 잡기 | mIoU | 중앙 | IoU<0.7 | BF@1% | ms | 같은 잡기의 G0 mIoU / BF |\n|---|---|---|---|---|---|---|---|")
        for name in GRIP + [k for k in S["grip"] if k not in GRIP]:
            p = pooled_grip(S, name, fam)
            if not p: continue
            same = pooled_grip(S, "G0", fam, keep={(c, r["j"]) for c, v in S["grip"][name].items() for r in v["rows"]})
            print(f"| {name} | {p['n']} | {p['miou']:.3f} | {p['med']:.3f} | {p['lt07']} | {p['bf']:.3f} | {'' if p['ms'] is None else round(p['ms'])} | "
                  f"{same['miou']:.3f} / {same['bf']:.3f} |")
        live_keep = {(c, r["j"]) for c, v in S["grip"]["G0"].items() for r in v["rows"] if not r["oracle"]}
        print(f"\n#### grip {fam}, live-gated only (the app outlined it a pass ago)\n\n| 방법 | 잡기 | mIoU | IoU<0.7 | BF@1% |\n|---|---|---|---|---|")
        for name in GRIP + [k for k in S["grip"] if k not in GRIP]:
            p = pooled_grip(S, name, fam, keep=live_keep)
            if p: print(f"| {name} | {p['n']} | {p['miou']:.3f} | {p['lt07']} | {p['bf']:.3f} |")
    print("\n### per clip (live L0 mIoU / flicker | grip G0 mIoU / BF over all grabs | grabs the app could not have made: no outline a pass ago)\n")
    print("| clip | frames | GT present | dropped | live L0 | flicker | grip G0 | BF | grip paths | no target |\n|---|---|---|---|---|---|---|---|---|---|")
    for c, v in S["clips"].items():
        L = [r for r in S["live"]["L0"][c]["rows"] if r["present"]]
        Gr = S["grip"].get("G0", {}).get(c, {"rows": []})["rows"]
        li = np.mean([r["iou"] for r in L]) if L else float("nan")
        fl = (sum(r["vanish"] for r in L) + sum(r["drop"] for r in L)) / max(1, len(L))
        gi = np.mean([r["iou"] for r in Gr]) if Gr else float("nan"); gb = np.mean([r["bf"] for r in Gr]) if Gr else float("nan")
        paths = {k: v["paths"].count(k) for k in set(v["paths"])}
        print(f"| {c} | {v['frames']} | {v['present']} | {v['dropped']} | {li:.3f} | {fl:.0%} | {gi:.3f} | {gb:.3f} | {paths} | {v['no_target']} |")


def add_combo(S, name, fn):
    """A grip combination of cached masks: fn(dict of method -> bool mask) -> bool mask."""
    for clip in CLIPS:
        ms = {}
        for k in GRIP:
            p = os.path.join(OUT, clip, f"grip_{k}.npz")
            if os.path.exists(p) and "sel" not in np.load(p): ms[k] = np.load(p)["masks"]   # every-grab methods only
        if "G0" not in ms or len(ms["G0"]) == 0: continue
        try: out = np.array([fn({k: v[j] for k, v in ms.items()}) for j in range(len(ms["G0"]))])
        except (KeyError, IndexError): continue   # a method missing or stale for this clip
        np.savez_compressed(os.path.join(OUT, clip, f"grip_{name}.npz"), masks=out)
        r = grip_scores(clip, name)
        S["grip"].setdefault(name, {})[clip] = dict(rows=r[0], ms=None)


def overlay(img, m, color):
    a = img.astype(np.float32).copy(); c = np.array(color, np.float32)
    a[m] = a[m] * 0.5 + c * 0.5; a[ndi.binary_dilation(edge(m))] = c
    return a.astype(np.uint8)


def strips(S, best, n=4):
    """The n worst grabs per family by the current grip IoU: frame | GT | current | best."""
    od = os.path.join(ROOT, "strips"); os.makedirs(od, exist_ok=True)
    made = []
    for fam in ("person", "animal"):
        R = [(r["iou"], c, r) for c, v in S["grip"]["G0"].items() if S["clips"][c]["fam"] == fam for r in v["rows"]]
        for _, c, r in sorted(R, key=lambda x: x[0])[:n]:
            i, j = r["i"], r["j"]
            img = np.asarray(Image.open(os.path.join(ROOT, "frames", c, f"{i + 1:03d}.jpg")).convert("RGB"))
            g = gts(c)[i]; img = cv2.resize(img, (g.shape[1], g.shape[0]), interpolation=cv2.INTER_AREA)
            cur = np.load(os.path.join(OUT, c, "grip_G0.npz"))["masks"][j]
            bk = best[fam]; bm = np.load(os.path.join(OUT, c, f"grip_{bk}.npz"))["masks"][j]
            bi = [x for x in S["grip"][bk][c]["rows"] if x["j"] == j][0]["iou"]
            tiles = [overlay(img, g, (40, 220, 90)), overlay(img, cur, (235, 60, 60)), overlay(img, bm, (60, 120, 245))]
            k = 220 / max(g.shape)
            tiles = [cv2.resize(t, (round(g.shape[1] * k), round(g.shape[0] * k)), interpolation=cv2.INTER_AREA) for t in tiles]
            gap = np.full((tiles[0].shape[0], 4, 3), 255, np.uint8)
            fn = f"{c}_{i:02d}.png"
            Image.fromarray(np.hstack([tiles[0], gap, tiles[1], gap, tiles[2]])).save(os.path.join(od, fn), optimize=True)
            made.append((fam, c, i, r["iou"], bi, fn))
    for m in made: print(f"strip {m[0]} {m[1]} #{m[2]} current {m[3]:.2f} -> {m[4]:.2f}  strips/{m[5]}")


if __name__ == "__main__":
    sys.stdout.reconfigure(encoding="utf-8")
    S = summarize()
    # combinations of cached grip masks (cheap, no new model runs)
    pen = lambda d, k: ndi.binary_dilation(d[k], iterations=6)
    pen8 = lambda d, k: ndi.binary_dilation(d[k], iterations=8)
    add_combo(S, "C_G0_and_mobilesam6", lambda d: d["G0"] & pen(d, "R_mobilesam"))
    add_combo(S, "C_vote_G0_mobilesam_touch", lambda d: (d["G0"].astype(int) + d["R_mobilesam"] + d["touch_only"]) >= 2)
    add_combo(S, "C_touch_or_mcfull", lambda d: d["touch_only"] | d["P_mc_full"] if "P_mc_full" in d else d["touch_only"])
    add_combo(S, "C_touch_and_mcfull8", lambda d: d["touch_only"] & pen8(d, "P_mc_full") if "P_mc_full" in d else d["touch_only"])
    add_combo(S, "C_touch_or_G0", lambda d: d["touch_only"] | d["G0"])
    # touch unless it took only a part (< 40 % of the current cut's area) or nothing: then the current cut
    add_combo(S, "C_touch_guard40", lambda d: d["touch_only"] if d["touch_only"].sum() >= 0.4 * d["G0"].sum() and d["touch_only"].any() else d["G0"])
    report(S)
    if "--strips" in sys.argv:
        k = sys.argv.index("--strips"); strips(S, {"person": sys.argv[k + 1], "animal": sys.argv[k + 2]})
    json.dump(S, open(os.path.join(ROOT, "work", "scores.json"), "w"), default=lambda o: o.item() if hasattr(o, "item") else str(o))
