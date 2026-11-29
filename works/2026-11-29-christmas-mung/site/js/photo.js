// A keepsake card (operator 2026-11-29): me in front of the tree, rendered once at card size, with the tree height,
// my 멍 and the date under it. Shared as a file where the browser can, otherwise shown to press-and-save.
import * as THREE from "three";

const CW = 1080, CH = 1350, PAD = 44, PW = CW - PAD * 2, PH = 1080;

/** prep(cam) aims the shot and sets anything that depends on the camera; returns nothing. */
export function shoot(renderer, scene, prep, info) {
  const cam = new THREE.PerspectiveCamera(46, PW / PH, 0.1, 400);
  prep(cam);
  const size = renderer.getSize(new THREE.Vector2()), ratio = renderer.getPixelRatio();
  renderer.setPixelRatio(1); renderer.setSize(PW, PH, false);
  renderer.render(scene, cam);
  const card = document.createElement("canvas"); card.width = CW; card.height = CH;
  const g = card.getContext("2d");
  g.fillStyle = "#fbf6ec"; g.fillRect(0, 0, CW, CH);
  g.save(); g.beginPath(); g.roundRect(PAD, PAD, PW, PH, 26); g.clip(); g.drawImage(renderer.domElement, PAD, PAD, PW, PH); g.restore();
  renderer.setPixelRatio(ratio); renderer.setSize(size.x, size.y, false);
  const font = w => `${w} ${"-apple-system, 'Apple SD Gothic Neo', 'Noto Sans KR', sans-serif"}`;
  g.fillStyle = "#2f2a27"; g.font = font("800 54px"); g.textBaseline = "alphabetic";
  g.fillText(info.title, PAD + 6, PAD + PH + 86);
  g.font = font("600 34px"); g.fillStyle = "#5d534c"; g.fillText(info.line, PAD + 6, PAD + PH + 140);
  g.font = font("500 26px"); g.fillStyle = "#9a8f86"; g.textAlign = "right";
  g.fillText(info.date, CW - PAD - 6, PAD + PH + 86); g.fillText(info.url, CW - PAD - 6, PAD + PH + 140);
  return card;
}

export async function share(card, name) {
  const blob = await new Promise(r => card.toBlob(r, "image/jpeg", 0.92));
  const file = new File([blob], name, { type: "image/jpeg" });
  if (navigator.canShare?.({ files: [file] })) { try { await navigator.share({ files: [file] }); return "shared"; } catch (e) { if (e.name === "AbortError") return "cancel"; } }
  return URL.createObjectURL(blob);
}
