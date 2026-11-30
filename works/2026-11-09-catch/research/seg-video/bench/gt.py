"""Pseudo-GT: SAM 2.1 hiera-large (Apache-2.0, not one of the candidates) video propagation from hand-placed points on
the target subject (PROMPTS, frame coords at long side 640), forward and backward from the first prompted frame.
Writes ../gt/<clip>/NNN.png (640 long side, 255 = target) and ../work/gtcheck/<clip>.jpg (every frame, GT in green).
Frames whose propagated mask is on another subject after the visual check are listed in DROP (no PNG written).
Run: .venv/Scripts/python.exe bench/gt.py [clip ...]"""
import json, os, sys, time
import numpy as np
from PIL import Image, ImageDraw
from common import ROOT, lowprio, THREADS

# clip: {frame: (positive points, negative points)}
PROMPTS = {
    "p_selfie": {0: ([(130, 230), (150, 450)], [])},
    "p_beach": {11: ([(295, 160), (290, 270)], [(420, 150)])},
    "p_salon": {10: ([(209, 280), (210, 350)], [])},
    "p_night": {6: ([(284, 420), (285, 350)], [(224, 390)])},
    # first try (face + chest points) kept only skin: the navy dress was left out; dress points added
    "p_sign": {0: ([(190, 200), (185, 130), (185, 230), (140, 280)], [(480, 200)])},
    "p_walker": {10: ([(74, 150), (70, 260)], [(174, 210)])},
    "a_dogwag": {0: ([(250, 150), (380, 200)], [])},
    "a_kitten": {0: ([(180, 330)], []), 11: ([(164, 230)], []), 22: ([(168, 250)], [(58, 420)])},
    "a_puppy": {0: ([(240, 280)], [(330, 200), (360, 350)])},
    # first try had the prompt on the sidewalk (points read off the wrong clip's sheet) -> GT = pavement; re-prompted
    "a_blackdog": {0: ([(480, 200), (440, 215)], [(160, 150), (300, 280)]), 9: ([(330, 180)], [(200, 300)])},
    "a_blackcat": {0: ([(300, 150), (140, 130)], [])},
    "a_guinea": {6: ([(240, 185), (160, 185)], [(330, 250), (350, 100)])},
    "a_hamster": {4: ([(365, 270)], []), 12: ([(350, 190)], [])},
}


# frames dropped after the visual check (work/gtcheck): the propagated mask is on another subject
DROP = {"a_guinea": [0, 16]}   # 0: before the pan reaches the target, 16: cut to another pen


def load(clip):
    d = os.path.join(ROOT, "frames", clip); out = []
    for f in sorted(os.listdir(d)):
        im = Image.open(os.path.join(d, f)).convert("RGB"); s = 640 / max(im.size)
        out.append(im.resize((round(im.width * s), round(im.height * s)), Image.LANCZOS))
    return out


def sheet(clip, frames, masks, pts):
    tiles = []
    for i, (im, m) in enumerate(zip(frames, masks)):
        a = np.asarray(im, np.float32).copy()
        a[m] = a[m] * 0.5 + np.array([40, 220, 90]) * 0.5
        t = Image.fromarray(a.astype(np.uint8)); d = ImageDraw.Draw(t)
        for (x, y), c in pts.get(i, []): d.ellipse([x - 5, y - 5, x + 5, y + 5], outline=c, width=3)
        d.text((4, 4), f"#{i}", fill=(255, 0, 0))
        k = 320 / max(t.size); tiles.append(t.resize((round(t.width * k), round(t.height * k))))
    cols = 6; w, h = tiles[0].size; rows = (len(tiles) + cols - 1) // cols
    S = Image.new("RGB", (cols * (w + 4), rows * (h + 4)), "white")
    for i, t in enumerate(tiles): S.paste(t, ((i % cols) * (w + 4), (i // cols) * (h + 4)))
    os.makedirs(os.path.join(ROOT, "work", "gtcheck"), exist_ok=True)
    S.save(os.path.join(ROOT, "work", "gtcheck", clip + ".jpg"), quality=85)


def main(clips):
    lowprio()
    import torch
    torch.set_num_threads(THREADS)
    from transformers import Sam2VideoModel, Sam2VideoProcessor
    name = "facebook/sam2.1-hiera-large"
    model = Sam2VideoModel.from_pretrained(name).eval(); proc = Sam2VideoProcessor.from_pretrained(name)
    for clip in clips:
        t0 = time.time()
        frames = load(clip); W, H = frames[0].size
        sess = proc.init_video_session(video=[np.asarray(f) for f in frames], inference_device="cpu", dtype=torch.float32)
        pts = {}
        with torch.inference_mode():
            for fi, (pos, neg) in sorted(PROMPTS[clip].items()):
                proc.add_inputs_to_inference_session(inference_session=sess, frame_idx=fi, obj_ids=1,
                    input_points=[[[list(p) for p in pos + neg]]], input_labels=[[[1] * len(pos) + [0] * len(neg)]])
                model(inference_session=sess, frame_idx=fi)
                pts[fi] = [(p, (255, 255, 0)) for p in pos] + [(p, (255, 0, 0)) for p in neg]
            start = min(PROMPTS[clip]); masks = {}
            for rev in ([False, True] if start > 0 else [False]):
                for out in model.propagate_in_video_iterator(sess, start_frame_idx=start, reverse=rev):
                    m = proc.post_process_masks([out.pred_masks], original_sizes=[[H, W]], binarize=False)[0]
                    masks[out.frame_idx] = (m[0, 0] > 0).numpy()
        ms = [masks[i] for i in range(len(frames))]
        od = os.path.join(ROOT, "gt", clip); os.makedirs(od, exist_ok=True)
        for i, m in enumerate(ms):
            if i not in DROP.get(clip, []): Image.fromarray((m * 255).astype(np.uint8)).save(os.path.join(od, f"{i + 1:03d}.png"))
        sheet(clip, frames, ms, pts)
        print(clip, len(frames), f"{time.time() - t0:.0f}s", flush=True)


if __name__ == "__main__":
    main(sys.argv[1:] or list(PROMPTS))
