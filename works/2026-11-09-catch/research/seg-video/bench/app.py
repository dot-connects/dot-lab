"""The app's current pipeline, re-done in Python with the app's own tflite files (MediaPipe tasks 0.10.21; the app
ships tasks-vision 0.10.26). Line-by-line twin of seg/Segmenter.kt run/smallPet/faceIn/personAlpha/animalAlpha,
seg/AnimalCut.kt, seg/CutOut.kt and game/Mask.kt Tracker, at the commit of 2026-11-29.
Frames are RGB uint8 numpy arrays (upright, long side 1280 like the app's 1280x720 camera frame)."""
import os, time
import cv2
import numpy as np
import mediapipe as mp
from mediapipe.tasks import python as mpt
from mediapipe.tasks.python import vision
from mediapipe.tasks.python.components.containers import keypoint as kp
from scipy import ndimage as ndi

from common import ROOT

ASSETS = os.path.join(ROOT, "..", "..", "app", "app", "src", "main", "assets", "models")
MODELS = os.path.join(ROOT, "models")
PERSON = 15
THRESHOLD = 0.3
LABEL_AREA = 100
DET_SCORE = 0.3
SMALL_SCORE = 0.15
ANIMALS = [(8, "cat"), (12, "dog"), (3, "bird"), (10, "cow"), (13, "horse"), (17, "sheep")]
DET_ANIMALS = {"cat", "dog", "bird", "horse", "sheep", "cow", "elephant", "bear", "zebra", "giraffe"}
SMALL_LABELS = {"hamster": "hamster", "guinea pig": "guinea pig"}
for _l in ["wood rabbit", "hare", "Angora"]: SMALL_LABELS[_l] = "rabbit"
for _l in ["box turtle", "mud turtle", "terrapin", "loggerhead", "leatherback turtle"]: SMALL_LABELS[_l] = "turtle"
for _l in ["goldfish", "tench", "anemone fish", "rock beauty", "puffer", "lionfish", "eel", "coho", "sturgeon", "gar", "barracouta"]: SMALL_LABELS[_l] = "fish"
for _l in ["common iguana", "American chameleon", "whiptail", "agama", "frilled lizard", "alligator lizard", "Gila monster",
           "green lizard", "African chameleon", "Komodo dragon", "banded gecko"]: SMALL_LABELS[_l] = "lizard"


def mpimg(rgb):
    return mp.Image(image_format=mp.ImageFormat.SRGB, data=np.ascontiguousarray(rgb))


def scaled(rgb, w, h):
    """Android createScaledBitmap(filter = true): plain bilinear, no antialias."""
    return cv2.resize(rgb, (w, h), interpolation=cv2.INTER_LINEAR)


class Models:
    """The app's models, built once (MediaPipe CPU, its default thread count)."""
    def __init__(self):
        B = lambda p: mpt.BaseOptions(model_asset_path=p)
        self.seg = vision.ImageSegmenter.create_from_options(vision.ImageSegmenterOptions(
            base_options=B(os.path.join(ASSETS, "deeplab_v3.tflite")), output_confidence_masks=True, output_category_mask=False))
        self.det = vision.ObjectDetector.create_from_options(vision.ObjectDetectorOptions(
            base_options=B(os.path.join(ASSETS, "efficientdet_lite0.tflite")), score_threshold=0.1, max_results=5))
        self.face = vision.FaceDetector.create_from_options(vision.FaceDetectorOptions(
            base_options=B(os.path.join(ASSETS, "blaze_face_short_range.tflite")), min_detection_confidence=0.5))
        self.cls = vision.ImageClassifier.create_from_options(vision.ImageClassifierOptions(
            base_options=B(os.path.join(MODELS, "efficientnet_lite0_int8.tflite")), max_results=10))
        self.touch = vision.InteractiveSegmenter.create_from_options(vision.InteractiveSegmenterOptions(
            base_options=B(os.path.join(ASSETS, "magic_touch.tflite")), output_category_mask=True, output_confidence_masks=False))
        self.big = vision.ImageSegmenter.create_from_options(vision.ImageSegmenterOptions(
            base_options=B(os.path.join(MODELS, "selfie_multiclass_256x256.tflite")), output_confidence_masks=True, output_category_mask=False))
        self.small = vision.ImageSegmenter.create_from_options(vision.ImageSegmenterOptions(
            base_options=B(os.path.join(ASSETS, "selfie_segmenter.tflite")), output_confidence_masks=True, output_category_mask=False))
        self.ms = {}

    def timed(self, key, fn, *a):
        t = time.perf_counter(); r = fn(*a); self.ms.setdefault(key, []).append((time.perf_counter() - t) * 1000); return r

    def deeplab(self, rgb):
        """[21, h, w] confidences at the input size."""
        r = self.timed("deeplab", self.seg.segment, mpimg(rgb))
        return np.stack([m.numpy_view().copy() for m in r.confidence_masks])

    def detect(self, rgb):
        r = self.timed("detector", self.det.detect, mpimg(rgb))
        out = []
        for d in r.detections:
            c = d.categories[0]; b = d.bounding_box
            out.append(dict(label=c.category_name, score=c.score, l=b.origin_x, t=b.origin_y, r=b.origin_x + b.width, b=b.origin_y + b.height))
        return out

    def touch_mask(self, rgb, nx, ny):
        """magic touch at a normalized point: 1 = the touched thing (category 0, as the app reads it)."""
        roi = vision.InteractiveSegmenterRegionOfInterest(format=vision.InteractiveSegmenterRegionOfInterest.Format.KEYPOINT,
                                                         keypoint=kp.NormalizedKeypoint(nx, ny))
        r = self.timed("magic_touch", self.touch.segment, mpimg(rgb), roi)
        return (r.category_mask.numpy_view() == 0).astype(np.float32)

    def selfie_multi(self, rgb):
        r = self.timed("selfie_multiclass", self.big.segment, mpimg(rgb))
        return np.stack([m.numpy_view().copy() for m in r.confidence_masks])

    def selfie_small(self, rgb):
        r = self.timed("selfie_small", self.small.segment, mpimg(rgb))
        return r.confidence_masks[0].numpy_view().copy()


# ---------- game/Mask.kt ----------
def grid_size(W, H):
    """The app's grid is 90x160 over the upright portrait frame; a landscape clip gets 160x90 (same cell size)."""
    return (90, 160) if H >= W else (160, 90)


def box_of(bits):
    ys, xs = np.nonzero(bits)
    return None if len(xs) == 0 else (xs.min(), ys.min(), xs.max(), ys.max())


def ellipse_in(gw, gh, b):
    x0, y0, x1, y1 = b
    cx, cy = (x0 + x1) / 2, (y0 + y1) / 2; rx, ry = max(0.5, (x1 - x0 + 1) / 2), max(0.5, (y1 - y0 + 1) / 2)
    yy, xx = np.mgrid[0:gh, 0:gw]
    e = ((xx - cx) / rx) ** 2 + ((yy - cy) / ry) ** 2 <= 1
    e &= (xx >= max(0, x0)) & (xx <= min(gw - 1, x1)) & (yy >= max(0, y0)) & (yy <= min(gh - 1, y1))
    return e


def grown(bits, n):
    return ndi.binary_dilation(bits, structure=np.ones((3, 3), bool), iterations=n) if n > 0 else bits


def piece_at(on, sx, sy):
    """AnimalCut.piece / Mask.pieceNear: the 4-connected piece holding (sx, sy), or the one nearest it; None if empty."""
    if not on.any(): return None
    lab, _ = ndi.label(on)
    if not on[sy, sx]:
        pts = np.argwhere(on); j = np.argmin((pts[:, 0] - sy) ** 2 + (pts[:, 1] - sx) ** 2); sy, sx = pts[j]
    return lab == lab[sy, sx]


def iou_bits(a, b):
    u = (a | b).sum(); return 0.0 if u == 0 else (a & b).sum() / u


class Tracker:
    STEADY = 3

    def __init__(self, hold=4):
        self.hold, self.last, self.misses, self.hits = hold, None, 0, 0

    @property
    def steady(self): return self.last is not None and self.hits >= self.STEADY

    def update(self, m):
        if m is not None and m["bits"].any():
            self.last, self.misses = m, 0; self.hits += 1; return m
        self.misses += 1
        if self.hits < self.STEADY: self.hits = 0
        if self.misses > self.hold: self.last, self.hits = None, 0
        return self.last


# ---------- seg/Segmenter.kt ----------
class Live:
    """The 300 ms loop: run() + trackers + face cache. step() takes one frame and returns the tracked masks."""
    any_animal = False
    face_mode = "app"   # candidates: "head" (also look for the face in a square crop of the piece's top), "det" (or a detector person box >= 0.5)

    def __init__(self, M, run=None):
        self.M, self.n = M, 0
        self.people, self.animals = Tracker(4), Tracker(4)
        self.face_box, self.face_at = None, -1e9
        self.run = run or self.run_app
        self.now = 0.0

    def step(self, frame, now_ms):
        self.now = now_ms
        n = self.n; self.n += 1
        raw = self.run(frame, full=n % 2 == 0, pets=n % 4 == 0)
        p = self.people.update(next((m for m in raw if m["kind"] == "person"), None))
        # the app tracks DOG|CAT only: an ANIMAL (DeepLab's horse/sheep/cow/bird channel, a small pet) never reaches the
        # screen. any_animal = True is the candidate fix (track every non-person kind).
        kinds = ("dog", "cat", "animal") if self.any_animal else ("dog", "cat")
        a = self.animals.update(next((m for m in raw if m["kind"] in kinds), None))
        sure = [m for m, t in ((p, self.people), (a, self.animals)) if m is not None and t.steady and m["bits"].sum() >= LABEL_AREA]
        return dict(person=p, animal=a, sure=sure, raw=raw)

    thr = THRESHOLD

    def cells(self, frame, small, gw, gh):
        """[21, gh, gw]: DeepLab confidences at the grid cell centres (variants override this)."""
        conf = self.M.deeplab(small)
        h, w = conf.shape[1:]
        ys = ((np.arange(gh) + 0.5) * h / gh).astype(int); xs = ((np.arange(gw) + 0.5) * w / gw).astype(int)
        return conf[:, ys][:, :, xs]

    def grid_from_cells(self, c):
        person = c[PERSON] > self.thr
        ani = np.stack([c[i] for i, _ in ANIMALS]); s = ani.sum(0)
        animal = s > self.thr
        sums = (ani * animal).reshape(len(ANIMALS), -1).sum(1)
        return person, animal, ANIMALS[int(np.argmax(sums))][1]

    def small_of(self, frame):
        H, W = frame.shape[:2]; s = 320 / max(W, H)
        return scaled(frame, round(W * s), round(H * s)) if s < 1 else frame

    def run_app(self, frame, full=True, pets=None, faces=True):
        pets = full if pets is None else pets
        H, W = frame.shape[:2]; gw, gh = grid_size(W, H)
        small = self.small_of(frame); sh, sw = small.shape[:2]
        person, animal, species = self.grid_from_cells(self.cells(frame, small, gw, gh))
        out = []
        if person.any(): out.append(dict(kind="person", bits=person))
        if animal.any(): out.append(dict(kind=species if species in ("cat", "dog") else "animal", species=species, bits=animal))
        dets = None
        def D():
            nonlocal dets
            if dets is None: dets = self.M.detect(small)
            return dets
        if full and (not person.any() or not animal.any()):
            def best(names):
                c = [d for d in D() if d["label"] in names and d["score"] >= DET_SCORE]
                return max(c, key=lambda d: d["score"]) if c else None
            def gbox(d): return (int(d["l"] / sw * gw), int(d["t"] / sh * gh), int(d["r"] / sw * gw), int(d["b"] / sh * gh))
            if not person.any():
                d = best({"person"})
                if d: out.append(dict(kind="person", bits=ellipse_in(gw, gh, gbox(d)), fell=True))
            if not animal.any():
                d = best(DET_ANIMALS)
                if d:
                    sp = d["label"]
                    out.append(dict(kind=sp if sp in ("cat", "dog") else "animal", species=sp, bits=ellipse_in(gw, gh, gbox(d)), fell=True))
        if pets and not any(m["kind"] != "person" for m in out):
            sp = self.small_pet(small, D(), gw, gh)
            if sp is not None: out.append(sp)
        if faces:
            pm = next((m for m in out if m["kind"] == "person"), None)
            if pm is not None and not self.face_in(frame, pm["bits"]): out.remove(pm)
        return [m for m in out if m["bits"].any()]

    def small_pet(self, bmp, dets, gw, gh):
        H, W = bmp.shape[:2]
        cands = sorted([d for d in dets if not (d["score"] >= DET_SCORE and d["label"] in ("person", "cat", "dog"))], key=lambda d: -d["score"])[:2]
        best = None
        for d in cands:
            bw, bh = d["r"] - d["l"], d["b"] - d["t"]
            l, t = int(max(0, d["l"] - bw * 0.1)), int(max(0, d["t"] - bh * 0.1))
            r, b = int(min(W, d["r"] + bw * 0.1)), int(min(H, d["b"] + bh * 0.1))
            if r - l < 12 or b - t < 12: continue
            res = self.M.timed("classifier", self.M.cls.classify, mpimg(bmp[t:b, l:r]))
            scores = {}
            for c in res.classifications[0].categories if res.classifications else []:
                k = SMALL_LABELS.get(c.category_name)
                if k: scores[k] = scores.get(k, 0) + c.score
            if not scores: continue
            k = max(scores, key=scores.get)
            if scores[k] >= SMALL_SCORE and (best is None or scores[k] > best[2]): best = (d, k, scores[k])
        if best is None: return None
        d, species, _ = best
        bw, bh = d["r"] - d["l"], d["b"] - d["t"]
        box = (max(0, int((d["l"] - bw * 0.1) / W * gw)), max(0, int((d["t"] - bh * 0.1) / H * gh)),
               min(gw - 1, int((d["r"] + bw * 0.1) / W * gw)), min(gh - 1, int((d["b"] + bh * 0.1) / H * gh)))
        m = self.M.touch_mask(bmp, (d["l"] + d["r"]) / 2 / W, (d["t"] + d["b"]) / 2 / H)
        h, w = m.shape
        bits = np.zeros((gh, gw), bool)
        for gy in range(box[1], box[3] + 1):
            for gx in range(box[0], box[2] + 1):
                if m[int((gy + 0.5) * h / gh), int((gx + 0.5) * w / gw)] > 0: bits[gy, gx] = True
        area = bits.sum(); bw_, bh_ = box[2] - box[0] + 1, box[3] - box[1] + 1
        if area < 6 or area > bw_ * bh_ * 0.95: bits = ellipse_in(gw, gh, box)
        return dict(kind="animal", species=species, bits=bits)

    # faces (Segmenter.faceIn / faceCount)
    def face_in(self, frame, bits):
        b = box_of(bits)
        if b is None: return False
        if self.face_box is not None and self.now - self.face_at < 1000 and overlaps(self.face_box, b): return True
        ok = face_count(self.M, frame, bits, b) > 0
        if not ok and self.face_mode == "head": ok = head_face(self.M, frame, bits, b)
        if not ok and self.face_mode == "det": ok = det_person(self.M, frame, b, bits.shape)
        if ok: self.face_box, self.face_at = b, self.now
        else: self.face_box = None
        return ok


def overlaps(a, b):
    iw = min(a[2], b[2]) - max(a[0], b[0]); ih = min(a[3], b[3]) - max(a[1], b[1])
    if iw <= 0 or ih <= 0: return False
    return iw * ih * 2 > min((a[2] - a[0] + 1) * (a[3] - a[1] + 1), (b[2] - b[0] + 1) * (b[3] - b[1] + 1))


def face_count(M, frame, bits, b):
    gh, gw = bits.shape; H, W = frame.shape[:2]
    sx, sy = W / gw, H / gh
    mx, my = (b[2] - b[0] + 1) * sx * 0.2, (b[3] - b[1] + 1) * sy * 0.2
    l, t = max(0, int(b[0] * sx - mx)), max(0, int(b[1] * sy - my))
    r, bt = min(W, round((b[2] + 1) * sx + mx)), min(H, round((b[3] + 1) * sy + my))
    if r - l < 8 or bt - t < 8: return 0
    crop = frame[t:bt, l:r]
    k = 640 / max(crop.shape[:2])
    if k < 1: crop = scaled(crop, round(crop.shape[1] * k), round(crop.shape[0] * k))
    ks = crop.shape[1] / (r - l)
    res = M.timed("face", M.face.detect, mpimg(crop))
    n = 0
    for d in res.detections:
        bb = d.bounding_box
        gx = int((l + (bb.origin_x + bb.width / 2) / ks) / sx); gy = int((t + (bb.origin_y + bb.height / 2) / ks) / sy)
        if any(0 <= gx + dx < gw and 0 <= gy + dy < gh and bits[gy + dy, gx + dx] for dy in (-1, 0, 1) for dx in (-1, 0, 1)): n += 1
    return n


def head_face(M, frame, bits, b):
    """Candidate: BlazeFace short range on a square crop around the top of the person piece (side = 1.2 x box width,
    capped at 0.6 x box height): a face 3-5 m away is ~8 px in the 128 px model input on the whole box, ~25 px here."""
    gh, gw = bits.shape; H, W = frame.shape[:2]; sx, sy = W / gw, H / gh
    bw, bh = (b[2] - b[0] + 1) * sx, (b[3] - b[1] + 1) * sy
    side = min(bw * 1.2, bh * 0.6); cx = (b[0] + b[2] + 1) / 2 * sx; top = b[1] * sy
    l, t = int(max(0, cx - side / 2)), int(max(0, top - side * 0.15))
    r, bt = int(min(W, l + side)), int(min(H, t + side))
    if r - l < 16 or bt - t < 16: return False
    res = M.timed("face_head", M.face.detect, mpimg(frame[t:bt, l:r]))
    return len(res.detections) > 0


def det_person(M, frame, b, shape):
    """Candidate: an EfficientDet person box >= 0.5 overlapping the piece also counts (no face needed)."""
    gh, gw = shape; H, W = frame.shape[:2]
    s = 320 / max(W, H); small = scaled(frame, round(W * s), round(H * s)) if s < 1 else frame
    sh, sw = small.shape[:2]
    for d in M.detect(small):
        if d["label"] == "person" and d["score"] >= 0.5:
            g = (int(d["l"] / sw * gw), int(d["t"] / sh * gh), int(d["r"] / sw * gw), int(d["b"] / sh * gh))
            if overlaps(g, b): return True
    return False


# ---------- seg/CutOut.kt ----------
def grid_alpha(bits, W, H):
    """CutOut.alpha: 3x3 count/9 on the grid, bilinear to frame size."""
    cnt = ndi.uniform_filter(bits.astype(np.float32), 3, mode="constant")
    return cv2.resize(cnt, (W, H), interpolation=cv2.INTER_LINEAR)


def src_of(bits, W, H, margin):
    b = box_of(bits)
    if b is None: return None
    gh, gw = bits.shape; sx, sy = W / gw, H / gh
    mx, my = (b[2] - b[0] + 1) * sx * margin, (b[3] - b[1] + 1) * sy * margin
    r = (max(0, int(b[0] * sx - mx)), max(0, int(b[1] * sy - my)), min(W, round((b[2] + 1) * sx + mx)), min(H, round((b[3] + 1) * sy + my)))
    return r if r[2] > r[0] and r[3] > r[1] else None


def person_alpha(M, frame, src, tip, others_bg=True, model="big"):
    """Segmenter.personAlpha with the downloaded multiclass model. Returns the alpha over src (src size)."""
    l, t, r, b = src
    crop = frame[t:b, l:r]
    if model == "big":
        conf = M.selfie_multi(crop)
        person = 1 - conf[0] - (conf[5] if others_bg and len(conf) > 5 else 0)
    else:
        person = M.selfie_small(crop)
    h, w = person.shape
    keep = None
    if tip is not None:
        sx = min(w - 1, max(0, int((tip[0] - l) / (r - l) * w))); sy = min(h - 1, max(0, int((tip[1] - t) / (b - t) * h)))
        k = piece_at(person > 0.5, sx, sy)
        if k is not None: keep = grown(k, 2)
    p = np.clip((person - 0.3) / 0.4, 0, 1)
    if keep is not None: p = np.where(keep, p, 0)
    a = p * p * (3 - 2 * p)
    return cv2.resize(a.astype(np.float32), (r - l, b - t), interpolation=cv2.INTER_LINEAR)


SURE, SEED_MIN, MIN_SHARE, MAX_SHARE = 0.8, 0.3, 0.05, 0.95


def animal_seed(conf, inner, claw):
    ch, cw = conf.shape
    if claw is not None:
        x = min(cw - 1, max(0, int(claw[0] * cw))); y = min(ch - 1, max(0, int(claw[1] * ch)))
        if conf[y, x] >= SEED_MIN: return claw
    cx, cy = (inner[0] + inner[2]) / 2, (inner[1] + inner[3]) / 2
    bw, bh = max(1e-6, inner[2] - inner[0]), max(1e-6, inner[3] - inner[1])
    s9 = ndi.uniform_filter(conf, 3, mode="constant")
    yy, xx = np.mgrid[0:ch, 0:cw]; u = (xx + 0.5) / cw; v = (yy + 0.5) / ch
    score = s9 - 0.15 * np.hypot((u - cx) / bw, (v - cy) / bh)
    ok = (u >= inner[0]) & (u <= inner[2]) & (v >= inner[1]) & (v <= inner[3]) & (xx >= 1) & (xx < cw - 1) & (yy >= 1) & (yy < ch - 1)
    score = np.where(ok, score, -9)
    j = np.unravel_index(np.argmax(score), score.shape)
    return (u[j], v[j]) if score[j] > SEED_MIN else (cx, cy)


def combine(touch, x0, y0, ow, oh, conf, seed, sure=SURE):
    if ow <= 2 or oh <= 2: return None
    th, tw = touch.shape; ch, cw = conf.shape
    tt = np.zeros((oh, ow), np.float32)
    ys, xs = np.arange(oh) + y0, np.arange(ow) + x0
    vy, vx = (ys >= 0) & (ys < th), (xs >= 0) & (xs < tw)
    tt[np.ix_(vy, vx)] = touch[np.ix_(ys[vy], xs[vx])]
    cy = np.minimum(ch - 1, ((np.arange(oh) + 0.5) * ch / oh).astype(int)); cx = np.minimum(cw - 1, ((np.arange(ow) + 0.5) * cw / ow).astype(int))
    c = conf[np.ix_(cy, cx)]
    on = (tt > 0.5) | (c > sure)
    keep = piece_at(on, min(ow - 1, max(0, int(seed[0] * ow))), min(oh - 1, max(0, int(seed[1] * oh))))
    if keep is None: return None
    share = keep.mean()
    if share < MIN_SHARE or share > MAX_SHARE: return None
    return ndi.uniform_filter(keep.astype(np.float32), 3, mode="constant")


def animal_alpha(M, frame, src, inner, claw, touch_side=720, sure=SURE, parts=None):
    """Segmenter.animalAlpha (method w). Returns the alpha over src (src size) or None (= grid cut)."""
    H, W = frame.shape[:2]; l, t, r, b = src
    m = M.deeplab(frame[t:b, l:r])
    conf = np.minimum(1, sum(m[i] for i, _ in ANIMALS))
    nx = lambda x: (x - l) / (r - l); ny = lambda y: (y - t) / (b - t)
    seed = animal_seed(conf, (nx(inner[0]), ny(inner[1]), nx(inner[2]), ny(inner[3])),
                       None if claw is None else ((claw[0] - l) / (r - l), (claw[1] - t) / (b - t)))
    s = touch_side / max(W, H)
    small = scaled(frame, round(W * s), round(H * s)) if s < 1 else frame
    touched = M.touch_mask(small, (l + seed[0] * (r - l)) / W, (t + seed[1] * (b - t)) / H)
    th, tw = touched.shape; kx, ky = tw / W, th / H
    x0, y0 = int(l * kx), int(t * ky); ow, oh = max(1, int(r * kx) - x0), max(1, int(b * ky) - y0)
    if parts is not None: parts.update(conf=conf, seed=seed, touched=touched, x0=x0, y0=y0, ow=ow, oh=oh)
    a = combine(touched, x0, y0, ow, oh, conf, seed, sure)
    if a is None: return None
    return cv2.resize(a, (r - l, b - t), interpolation=cv2.INTER_LINEAR)


def place(alpha_src, src, W, H):
    out = np.zeros((H, W), np.float32); l, t, r, b = src; out[t:b, l:r] = alpha_src; return out


def make_grip(M, frame, m, claw_cell):
    """CatchScreen.makeGrip for one target (no group): frame-size alpha (0..1), the path taken, src."""
    H, W = frame.shape[:2]; bits = m["bits"]; gh, gw = bits.shape
    tip = None if claw_cell is None else ((claw_cell[0] + 0.5) * W / gw, (claw_cell[1] + 0.5) * H / gh)
    src = src_of(bits, W, H, 0.15)
    if src is not None and m["kind"] == "person":
        a = person_alpha(M, frame, src, tip)
        return place(a, src, W, H) * grid_alpha(grown(bits, 2), W, H), "hi", src
    if src is not None:
        inner = src_of(bits, W, H, 0.0) or src
        a = animal_alpha(M, frame, src, inner, tip)
        if a is not None: return place(a, src, W, H), "w", src
    return grid_alpha(bits, W, H), "grid", src


def grip_target(live, M, frame, target, claw_cell):
    """onGrip: re-run the frozen frame (faces = false), the fresh mask most like the target (same family), pieceNear(claw)."""
    fam = (lambda k: "person" if k == "person" else "animal")
    allm = live.run(frame, full=True, pets=True, faces=False)
    fr = [x for x in allm if fam(x["kind"]) == fam(target["kind"])]
    best = max(fr, key=lambda x: iou_bits(x["bits"], target["bits"]), default=None)
    m = best if best is not None and iou_bits(best["bits"], target["bits"]) > 0 else target
    p = piece_at(m["bits"], *claw_cell)
    return dict(m, bits=p if p is not None else m["bits"])
