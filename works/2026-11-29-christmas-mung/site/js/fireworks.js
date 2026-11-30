// The 12-25 firework show (operator 2026-11-30: "30 seconds, many kinds, like the Seoul fireworks festival").
// One additive Points cloud with per-particle colour, size and alpha; rockets climb from the hills behind the tree and
// break into peonies, chrysanthemums with trails, gold willows, rings, palms, crossettes, glitter, hearts.
import * as THREE from "three";

const N = 6000;
const PAL = [["#ff4d5e", "#ffd1d6"], ["#ffcf4a", "#fff2c0"], ["#4fc3ff", "#d6f2ff"], ["#7cff8a", "#e1ffe4"], ["#c77dff", "#f0dcff"], ["#ff8a3d", "#ffe0c7"], ["#ffffff", "#ffffff"], ["#ff5fc8", "#ffe0f3"]];
const C = new THREE.Color();

export function makeShow(scene, tex, sfx) {
  const geo = new THREE.BufferGeometry();
  const pos = new Float32Array(N * 3).fill(-999), col = new Float32Array(N * 3), size = new Float32Array(N), alpha = new Float32Array(N);
  geo.setAttribute("position", new THREE.BufferAttribute(pos, 3)); geo.setAttribute("color", new THREE.BufferAttribute(col, 3));
  geo.setAttribute("aSize", new THREE.BufferAttribute(size, 1)); geo.setAttribute("aAlpha", new THREE.BufferAttribute(alpha, 1));
  const mat = new THREE.ShaderMaterial({
    uniforms: { map: { value: tex } }, transparent: true, depthWrite: false, blending: THREE.AdditiveBlending, vertexColors: true,
    vertexShader: `attribute float aSize; attribute float aAlpha; varying vec3 vC; varying float vA;
      void main(){ vC = color; vA = aAlpha; vec4 mv = modelViewMatrix * vec4(position, 1.0); gl_PointSize = aSize * 420.0 / max(1.0, -mv.z); gl_Position = projectionMatrix * mv; }`,
    fragmentShader: `uniform sampler2D map; varying vec3 vC; varying float vA;
      void main(){ vec4 t = texture2D(map, gl_PointCoord); gl_FragColor = vec4(vC * t.rgb * vA, t.a * vA); }`,
  });
  const pts = new THREE.Points(geo, mat); pts.frustumCulled = false; pts.renderOrder = 5; scene.add(pts);
  // per particle: velocity, life, max life, drag, gravity, base size, flags (1 = trail emitter, 2 = twinkle, 4 = crossette split, 8 = rocket)
  const vel = new Float32Array(N * 3), life = new Float32Array(N), max = new Float32Array(N), drag = new Float32Array(N), grav = new Float32Array(N), base = new Float32Array(N), flag = new Uint8Array(N), emit = new Float32Array(N), shell = [];
  let slot = 0, live = 0;
  const spawn = (x, y, z, vx, vy, vz, c, lifeS, sz, dr = 0.97, g = 3, f = 0) => {
    const i = slot; slot = (slot + 1) % N;
    pos[i * 3] = x; pos[i * 3 + 1] = y; pos[i * 3 + 2] = z; vel[i * 3] = vx; vel[i * 3 + 1] = vy; vel[i * 3 + 2] = vz;
    C.set(c); col[i * 3] = C.r; col[i * 3 + 1] = C.g; col[i * 3 + 2] = C.b;
    life[i] = max[i] = lifeS; base[i] = sz; drag[i] = dr; grav[i] = g; flag[i] = f; emit[i] = 0; alpha[i] = 1; size[i] = sz;
    return i;
  };
  const dir = () => { const u = Math.random() * 2 - 1, a = Math.random() * 6.283, r = Math.sqrt(1 - u * u); return [r * Math.cos(a), u, r * Math.sin(a)]; };
  const pick = () => PAL[Math.floor(Math.random() * PAL.length)];
  // ---------- shells ----------
  const SHELL = {
    peony(p, [a, b]) { for (let k = 0; k < 160; k++) { const d = dir(), v = 13 + Math.random() * 2; spawn(p.x, p.y, p.z, d[0] * v, d[1] * v, d[2] * v, k % 4 ? a : b, 1.9 + Math.random() * 0.5, 1.1, 0.955, 3); } },
    chrys(p, [a]) { for (let k = 0; k < 120; k++) { const d = dir(), v = 12 + Math.random() * 2; spawn(p.x, p.y, p.z, d[0] * v, d[1] * v, d[2] * v, a, 2.1, 0.9, 0.955, 3, k % 3 ? 1 : 0); } },
    willow(p) { for (let k = 0; k < 110; k++) { const d = dir(), v = 9 + Math.random() * 2; spawn(p.x, p.y, p.z, d[0] * v, d[1] * v + 2, d[2] * v, "#ffd27a", 4.2, 0.9, 0.965, 1.6, 1); } },
    ring(p, [a, b]) { const ax = new THREE.Vector3(...dir()), u = new THREE.Vector3(1, 0, 0).cross(ax).normalize(), w = ax.clone().cross(u); for (let k = 0; k < 90; k++) { const t = k / 90 * 6.283, v = 13; const d = u.clone().multiplyScalar(Math.cos(t)).addScaledVector(w, Math.sin(t)); spawn(p.x, p.y, p.z, d.x * v, d.y * v, d.z * v, k % 2 ? a : b, 1.8, 1.2, 0.96, 2); } SHELL.glitterCore(p); },
    palm(p, [a]) { for (let k = 0; k < 9; k++) { const t = k / 9 * 6.283, d = [Math.cos(t) * 0.9, 0.45, Math.sin(t) * 0.9]; for (let j = 0; j < 6; j++) { const v = 10 + j * 0.8; spawn(p.x, p.y, p.z, d[0] * v, d[1] * v, d[2] * v, j ? a : "#fff6d0", 2.6, 1.6 - j * 0.15, 0.965, 2.4, j ? 0 : 1); } } },
    crossette(p, [a]) { for (let k = 0; k < 26; k++) { const d = dir(), v = 11; spawn(p.x, p.y, p.z, d[0] * v, d[1] * v, d[2] * v, a, 0.75, 1.5, 0.97, 2, 4); } },
    glitter(p) { for (let k = 0; k < 150; k++) { const d = dir(), v = 6 + Math.random() * 7; spawn(p.x, p.y, p.z, d[0] * v, d[1] * v, d[2] * v, "#fff8e6", 2.8 + Math.random(), 0.8, 0.95, 2.2, 2); } },
    glitterCore(p) { for (let k = 0; k < 40; k++) { const d = dir(), v = 3 + Math.random() * 3; spawn(p.x, p.y, p.z, d[0] * v, d[1] * v, d[2] * v, "#ffffff", 1.6, 0.7, 0.94, 1.5, 2); } },
    heart(p, [a], face) { for (let k = 0; k < 110; k++) { const t = k / 110 * 6.283, x = 16 * Math.sin(t) ** 3, y = 13 * Math.cos(t) - 5 * Math.cos(2 * t) - 2 * Math.cos(3 * t) - Math.cos(4 * t), v = 0.75; spawn(p.x, p.y, p.z, (face.x * x) * v, y * v, (face.z * x) * v, a, 2.2, 1.2, 0.95, 1.2); } },
    double(p, [a], f, [b]) { SHELL.peony(p, [a, a]); for (let k = 0; k < 80; k++) { const d = dir(), v = 6.5; spawn(p.x, p.y, p.z, d[0] * v, d[1] * v, d[2] * v, b, 1.8, 1, 0.955, 3); } },
  };
  const TYPES = Object.keys(SHELL).filter(k => k !== "glitterCore");
  /** A rocket from the hills that bursts at `at` with shell `type`. */
  function launch(at, type, face) {
    const from = new THREE.Vector3(at.x + (Math.random() - 0.5) * 6, 0, at.z + (Math.random() - 0.5) * 6), t = 1.1 + Math.random() * 0.4;
    const i = spawn(from.x, from.y, from.z, (at.x - from.x) / t, (at.y - from.y) / t + 3 * t / 2, (at.z - from.z) / t, "#ffe9b0", t, 1.0, 1, 3, 8 | 1);
    shell.push({ i, type: type || TYPES[Math.floor(Math.random() * TYPES.length)], pal: pick(), pal2: pick(), face: face || new THREE.Vector3(1, 0, 0) });
    sfx?.("whistle");
  }
  const at = new THREE.Vector3();
  function update(dt) {
    live = 0;
    for (let i = 0; i < N; i++) {
      if (life[i] <= 0) continue; live++;
      life[i] -= dt;
      const k = Math.pow(drag[i], dt * 60);
      vel[i * 3] *= k; vel[i * 3 + 1] = vel[i * 3 + 1] * k - grav[i] * dt; vel[i * 3 + 2] *= k;
      pos[i * 3] += vel[i * 3] * dt; pos[i * 3 + 1] += vel[i * 3 + 1] * dt; pos[i * 3 + 2] += vel[i * 3 + 2] * dt;
      const f = Math.max(0, life[i] / max[i]);
      alpha[i] = (flag[i] & 2) ? (Math.random() < 0.5 ? 1 : 0.12) * Math.min(1, f * 2) : Math.min(1, f * 1.6);
      size[i] = base[i] * (0.6 + 0.4 * f);
      if (flag[i] & 1 && life[i] > 0 && (emit[i] -= dt) <= 0) {   // trails: a fading spark left behind
        const rocket = flag[i] & 8; emit[i] = rocket ? 0.012 : 0.05;
        C.setRGB(col[i * 3] * 0.8 + 0.2, col[i * 3 + 1] * 0.8 + 0.15, col[i * 3 + 2] * 0.8 + 0.05);
        spawn(pos[i * 3], pos[i * 3 + 1], pos[i * 3 + 2], vel[i * 3] * 0.05, vel[i * 3 + 1] * 0.05, vel[i * 3 + 2] * 0.05, rocket ? "#ffcf8a" : "#" + C.getHexString(), rocket ? 0.45 : 0.8, base[i] * 0.5, 0.9, 1.5);
      }
      if (life[i] > 0) continue;
      at.set(pos[i * 3], pos[i * 3 + 1], pos[i * 3 + 2]); pos[i * 3 + 1] = -999; alpha[i] = 0;
      if (flag[i] & 8) {   // a rocket at the top: its shell breaks
        const s = shell.findIndex(r => r.i === i); if (s < 0) continue;
        const r = shell.splice(s, 1)[0]; SHELL[r.type](at.clone(), r.pal, r.face, r.pal2); sfx?.("boom");
      } else if (flag[i] & 4) {   // crossette: each star splits in four
        C.setRGB(col[i * 3], col[i * 3 + 1], col[i * 3 + 2]); const hex = "#" + C.getHexString();
        for (let j = 0; j < 4; j++) { const t = j / 4 * 6.283 + Math.random(); spawn(at.x, at.y, at.z, Math.cos(t) * 7, (Math.random() - 0.3) * 4, Math.sin(t) * 7, hex, 1.2, 1.1, 0.96, 2.5, 1); }
        if (Math.random() < 0.2) sfx?.("crackle");
      }
    }
    geo.attributes.position.needsUpdate = geo.attributes.color.needsUpdate = geo.attributes.aSize.needsUpdate = geo.attributes.aAlpha.needsUpdate = true;
  }
  return { launch, update, SHELL, TYPES, live: () => live, points: pts, spark: (x, y, z, c, s = 0.9) => spawn(x, y, z, (Math.random() - 0.5) * 2, 1 + Math.random() * 2, (Math.random() - 0.5) * 2, c, 0.9 + Math.random() * 0.6, s, 0.95, 1.5, 2) };
}
