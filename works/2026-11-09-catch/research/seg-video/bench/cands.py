"""Candidates: live-loop variants (subclasses of app.Live) and grip-time refiners (box + point prompts or salient maps).
Every refiner takes (frame RGB, box (l, t, r, b) frame px, claw (x, y) frame px) and returns a frame-size 0..1 map,
cut to the box + 15 % and to the claw's piece by the caller (run.py)."""
import os, time
import cv2
import numpy as np
from scipy import ndimage as ndi

import app
from common import ROOT, THREADS

MODELS = os.path.join(ROOT, "models")


# ---------- live variants ----------
class LiveThr(app.Live):
    """Same loop, higher confidence cut."""
    def __init__(self, M, thr):
        super().__init__(M); self.thr = thr


class LiveCrop(app.Live):
    """Crop-then-segment: once a thing is tracked, DeepLab also runs on the full-res crop of its box + 30 % (square-ish,
    long side >= 1/3 of the frame); grid cells inside the crop take the crop's confidences. One extra DeepLab per
    tracked thing."""
    def __init__(self, M, ema=0.0):
        super().__init__(M); self.ema, self.prev = ema, None

    def cells(self, frame, small, gw, gh):
        c = super().cells(frame, small, gw, gh)
        for last in [x for x in (self.people.last, self.animals.last) if x is not None]:   # one crop per tracked thing
            H, W = frame.shape[:2]
            b = app.box_of(last["bits"]); sx, sy = W / gw, H / gh
            cx, cy = (b[0] + b[2] + 1) / 2 * sx, (b[1] + b[3] + 1) / 2 * sy
            half = max((b[2] - b[0] + 1) * sx, (b[3] - b[1] + 1) * sy, max(W, H) / 3) * 1.3 / 2
            l, t, r, bt = int(max(0, cx - half)), int(max(0, cy - half)), int(min(W, cx + half)), int(min(H, cy + half))
            crop = frame[t:bt, l:r]
            k = 320 / max(crop.shape[:2])
            if k < 1: crop = app.scaled(crop, round(crop.shape[1] * k), round(crop.shape[0] * k))
            cc = self.M.deeplab(crop); ch, cw = cc.shape[1:]
            gx0, gx1 = int(np.ceil(l / sx - 0.5)), int(np.floor(r / sx - 0.5)); gy0, gy1 = int(np.ceil(t / sy - 0.5)), int(np.floor(bt / sy - 0.5))
            if gx1 > gx0 and gy1 > gy0:
                xs = np.clip((((np.arange(gx0, gx1 + 1) + 0.5) * sx - l) / (r - l) * cw).astype(int), 0, cw - 1)
                ys = np.clip((((np.arange(gy0, gy1 + 1) + 0.5) * sy - t) / (bt - t) * ch).astype(int), 0, ch - 1)
                c[:, gy0:gy1 + 1, gx0:gx1 + 1] = cc[:, ys][:, :, xs]
        if self.ema > 0:
            if self.prev is not None and self.prev.shape == c.shape: c = (1 - self.ema) * c + self.ema * self.prev
            self.prev = c
        return c


class LiveEma(app.Live):
    """Same loop, confidences averaged with the previous pass (k = ema)."""
    def __init__(self, M, ema=0.5):
        super().__init__(M); self.ema, self.prev = ema, None

    def cells(self, frame, small, gw, gh):
        c = super().cells(frame, small, gw, gh)
        if self.prev is not None: c = (1 - self.ema) * c + self.ema * self.prev
        self.prev = c
        return c


class LiveSelfie(app.Live):
    """Person channel from the selfie multiclass model on the 320 frame (1 - background - others) instead of DeepLab's."""
    def cells(self, frame, small, gw, gh):
        c = super().cells(frame, small, gw, gh)
        m = self.M.selfie_multi(small); h, w = m.shape[1:]
        ys = ((np.arange(gh) + 0.5) * h / gh).astype(int); xs = ((np.arange(gw) + 0.5) * w / gw).astype(int)
        c[app.PERSON] = (1 - m[0] - m[5])[ys][:, xs]
        return c


def face(live, mode):
    live.face_mode = mode; return live


def any_animal(live):
    live.any_animal = True; return live


# ---------- grip refiners ----------
class Timer:
    ms = {}

    @classmethod
    def add(cls, k, t0): cls.ms.setdefault(k, []).append((time.perf_counter() - t0) * 1000)


class MobileSam:
    """MobileSAM (Apache-2.0): TinyViT encoder at 1024 + SAM decoder, box + positive point."""
    def __init__(self):
        import torch
        from mobile_sam import sam_model_registry, SamPredictor
        torch.set_num_threads(THREADS)
        m = sam_model_registry["vit_t"](checkpoint=os.path.join(MODELS, "mobile_sam.pt")).eval()
        self.p = SamPredictor(m)

    def __call__(self, frame, box, claw):
        import torch
        t0 = time.perf_counter()
        with torch.inference_mode():
            self.p.set_image(frame)
            m, s, _ = self.p.predict(point_coords=np.array([claw], np.float32), point_labels=np.array([1]),
                                     box=np.array(box, np.float32), multimask_output=False)
        Timer.add("mobilesam", t0)
        return m[0].astype(np.float32)


class EffSam:
    """EfficientSAM-Ti (Apache-2.0): ViT-T at 1024, box (labels 2, 3) + positive point; best of 3 by predicted IoU."""
    def __init__(self):
        import torch
        from efficient_sam.efficient_sam import build_efficient_sam
        torch.set_num_threads(THREADS)
        self.m = build_efficient_sam(192, 3, os.path.join(MODELS, "efficient_sam_vitt.pt")).eval()

    def __call__(self, frame, box, claw):
        import torch
        t0 = time.perf_counter()
        img = torch.from_numpy(frame).permute(2, 0, 1)[None].float() / 255
        pts = torch.tensor([[[claw, box[:2], box[2:]]]], dtype=torch.float32)
        lab = torch.tensor([[[1, 2, 3]]])
        with torch.inference_mode():
            logits, iou = self.m(img, pts, lab)
        j = int(iou[0, 0].argmax())
        Timer.add("efficientsam", t0)
        return (logits[0, 0, j] > 0).numpy().astype(np.float32)


class SlimSam:
    """SlimSAM-77 (Apache-2.0, pruned SAM ViT-B) via transformers SamModel, box + positive point."""
    def __init__(self, name="Zigeng/SlimSAM-uniform-77"):
        import torch
        from transformers import SamModel, SamProcessor
        torch.set_num_threads(THREADS)
        self.m = SamModel.from_pretrained(name).eval(); self.p = SamProcessor.from_pretrained(name)

    def __call__(self, frame, box, claw):
        import torch
        t0 = time.perf_counter()
        inp = self.p(frame, input_points=[[[list(map(float, claw))]]], input_boxes=[[list(map(float, box))]], return_tensors="pt")
        with torch.inference_mode():
            out = self.m(**inp, multimask_output=False)
        m = self.p.image_processor.post_process_masks(out.pred_masks, inp["original_sizes"], inp["reshaped_input_sizes"])[0]
        Timer.add("slimsam", t0)
        return m[0, 0].numpy().astype(np.float32)


class Salient:
    """u2netp (Apache-2.0, 320 input) / IS-Net general (Apache-2.0, 1024 input) on the box crop, ONNX Runtime CPU."""
    def __init__(self, kind):
        import onnxruntime as ort
        o = ort.SessionOptions(); o.intra_op_num_threads = THREADS; o.inter_op_num_threads = 1
        f, self.size, self.mean, self.std = {"u2netp": ("u2netp.onnx", 320, (0.485, 0.456, 0.406), (0.229, 0.224, 0.225)),
                                             "isnet": ("isnet-general-use.onnx", 1024, (0.5, 0.5, 0.5), (1.0, 1.0, 1.0))}[kind]
        self.kind = kind
        self.s = ort.InferenceSession(os.path.join(MODELS, f), o, providers=["CPUExecutionProvider"])

    def __call__(self, frame, box, claw):
        t0 = time.perf_counter()
        l, t, r, b = box; crop = frame[t:b, l:r]
        x = cv2.resize(crop, (self.size, self.size), interpolation=cv2.INTER_LINEAR).astype(np.float32) / 255
        x = ((x - self.mean) / self.std).transpose(2, 0, 1)[None].astype(np.float32)
        y = self.s.run(None, {self.s.get_inputs()[0].name: x})[0][0, 0]
        y = (y - y.min()) / max(1e-6, y.max() - y.min())
        out = np.zeros(frame.shape[:2], np.float32); out[t:b, l:r] = cv2.resize(y, (r - l, b - t), interpolation=cv2.INTER_LINEAR)
        Timer.add(self.kind, t0)
        return out


class BiRefLite:
    """BiRefNet_lite (MIT, Swin-T) on the box crop at 1024 (fp32 here; the int8/fp16 phone build is not measured)."""
    def __init__(self):
        import torch
        from transformers import AutoModelForImageSegmentation
        torch.set_num_threads(THREADS)
        self.m = AutoModelForImageSegmentation.from_pretrained("ZhengPeng7/BiRefNet_lite", trust_remote_code=True).eval().float()

    def __call__(self, frame, box, claw):
        import torch
        t0 = time.perf_counter()
        l, t, r, b = box; crop = frame[t:b, l:r]
        x = cv2.resize(crop, (1024, 1024), interpolation=cv2.INTER_LINEAR).astype(np.float32) / 255
        x = ((x - (0.485, 0.456, 0.406)) / (0.229, 0.224, 0.225)).transpose(2, 0, 1)[None].astype(np.float32)
        with torch.inference_mode():
            y = self.m(torch.from_numpy(x))[-1].sigmoid()[0, 0].numpy()
        out = np.zeros(frame.shape[:2], np.float32); out[t:b, l:r] = cv2.resize(y, (r - l, b - t), interpolation=cv2.INTER_LINEAR)
        Timer.add("birefnet_lite", t0)
        return out


def lap_sharpness(frame, box):
    l, t, r, b = box
    g = cv2.cvtColor(frame[t:b, l:r], cv2.COLOR_RGB2GRAY)
    return float(cv2.Laplacian(g, cv2.CV_64F).var())
