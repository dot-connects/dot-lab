"""r61 comparison page: choices first, then what is already changed. Images: old site i/, app shots, choices/. Run: python build_site.py"""
import json, re, pathlib, html
from PIL import Image
H = pathlib.Path(__file__).parent; W = H.parents[1]; P = W.parent / '2026-11-02-parking-floor'
OLD = H.parent / 'r60-launch-review/site/i'; F = H / 'after2-catch/flow'; A = P / 'app-v2/shots/app'; L = P / 'app-v2/shots/listen'
out = H / 'site/i'; out.mkdir(parents=True, exist_ok=True); used = set(); size = {}
def pic(src, crop=None):
    src = pathlib.Path(src); name = re.sub(r'[^A-Za-z0-9-]', '-', f'{src.parent.name}-{src.stem}'); used.add(name)
    im = Image.open(src).convert('RGB')
    if crop: im = im.crop((0, 0, im.width, int(im.width * crop)))
    if im.width > 760: im = im.resize((760, round(im.height * 760 / im.width)), Image.LANCZOS)
    im.save(out / f'{name}.jpg', quality=86); size[name] = im.size; return name
def shot(side, src, label, cap='', crop=None): n = pic(src, crop); return [side, n, label, cap, *size[n]]
def items(kind, ids):
    d = H / 'choices' / kind; js = {x['id']: x for x in json.loads((d / 'items.json').read_text(encoding='utf-8'))}
    return js, d
D = json.loads((H / 'page.json').read_text(encoding='utf-8'))
SRC = {'old': OLD, 'flow': F, 'app': A, 'listen': L, 'cw': H / 'choices/where', 'cc': H / 'choices/catch', 'ca': H / 'after2-catch', 'st': P / 'store'}
for a in D:
    for x in a['choose'] + a['done']:
        x['s'] = [shot(s, SRC[k] / f, lab, cap) for s, k, f, lab, cap in x['s']]
t = (H / 'page.tpl.html').read_text(encoding='utf-8').replace('/*DATA*/', json.dumps(D, ensure_ascii=False).replace('</', '<\\/'))
(H / 'site/index.html').write_text(t, encoding='utf-8', newline='\n')
for f in out.glob('*.jpg'):
    if f.stem not in used: f.unlink()
print(len(used), 'images', sum(f.stat().st_size for f in out.glob('*.jpg')) // 1024, 'KB')
