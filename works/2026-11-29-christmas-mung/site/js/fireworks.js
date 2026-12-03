// The 12-25 firework show (operator 2026-11-30: "30 seconds, many kinds, like the Seoul fireworks festival").
// One additive Points cloud with per-particle colour, size and alpha; rockets climb from the hills behind the tree and
// break into peonies, chrysanthemums with trails, gold willows, rings, palms, crossettes, glitter, hearts, and the
// 12-01 additions: kamuro, strobe, colour-change, stars, snowflakes, tree shapes, saturns, multi-break, waterfalls,
// ground fountains, a Niagara curtain, mines and comet fans (12-02, Seoul fireworks festival style).
// launch(at, type, face, k) scales a burst k times (size, speed and fall together).
import * as THREE from "three";

const N = 16000;
const PAL = [["#ff4d5e", "#ffd1d6"], ["#ffcf4a", "#fff2c0"], ["#4fc3ff", "#d6f2ff"], ["#7cff8a", "#e1ffe4"], ["#c77dff", "#f0dcff"], ["#ff8a3d", "#ffe0c7"], ["#ffffff", "#ffffff"], ["#ff5fc8", "#ffe0f3"]];
const C = new THREE.Color();

export function makeShow(scene, tex, sfx) {
  const geo = new THREE.BufferGeometry();
  const pos = new Float32Array(N * 3).fill(-999), col = new Float32Array(N * 3), dcol = new Float32Array(N * 3), size = new Float32Array(N), alpha = new Float32Array(N);
  geo.setAttribute("position", new THREE.BufferAttribute(pos, 3)); geo.setAttribute("color", new THREE.BufferAttribute(dcol, 3));
  geo.setAttribute("aSize", new THREE.BufferAttribute(size, 1)); geo.setAttribute("aAlpha", new THREE.BufferAttribute(alpha, 1));
  const mat = new THREE.ShaderMaterial({
    transparent: true, depthWrite: false, blending: THREE.AdditiveBlending, vertexColors: true,
    // a star is a small white-hot core with a thin coloured fringe, not a soft blob (operator 12-02: "눈 나쁜 사람이 불빛 보는 것처럼 퍼져")
    vertexShader: `attribute float aSize; attribute float aAlpha; varying vec3 vC; varying float vA;
      void main(){ vC = color; vA = aAlpha; vec4 mv = modelViewMatrix * vec4(position, 1.0); gl_PointSize = max(1.5, aSize * 420.0 / max(1.0, -mv.z)); gl_Position = projectionMatrix * mv; }`,
    fragmentShader: `varying vec3 vC; varying float vA;
      void main(){ vec2 q = gl_PointCoord * 2.0 - 1.0; float d = dot(q, q); if (d > 1.0) discard; float core = exp(-d * 9.0), halo = exp(-d * 2.6) * 0.3, a = (core + halo) * vA;
        gl_FragColor = vec4(mix(vC, vec3(1.0), core * 0.55) * a, a); }`,
  });
  const pts = new THREE.Points(geo, mat); pts.frustumCulled = false; pts.renderOrder = 5; scene.add(pts);
  // motion streaks: each moving star also draws a short line back along its path, bright at the head, dark at the tail
  const sgeo = new THREE.BufferGeometry(), spos = new Float32Array(N * 6).fill(-999), scol = new Float32Array(N * 6);
  sgeo.setAttribute("position", new THREE.BufferAttribute(spos, 3)); sgeo.setAttribute("color", new THREE.BufferAttribute(scol, 3));
  const streaks = new THREE.LineSegments(sgeo, new THREE.LineBasicMaterial({ vertexColors: true, transparent: true, depthWrite: false, blending: THREE.AdditiveBlending }));
  streaks.frustumCulled = false; streaks.renderOrder = 5; scene.add(streaks);
  // per particle: velocity, life, max life, drag, gravity, base size, scale, second colour,
  // flags (1 trail, 2 twinkle, 4 crossette split, 8 rocket, 16 strobe, 32 colour change, 64 small break, 128 fountain)
  const vel = new Float32Array(N * 3), col2 = new Float32Array(N * 3), life = new Float32Array(N), max = new Float32Array(N), drag = new Float32Array(N), grav = new Float32Array(N), base = new Float32Array(N), scl = new Float32Array(N).fill(1), flag = new Uint16Array(N), fdir = new Int8Array(N), emit = new Float32Array(N), shell = [];
  let slot = 0, live = 0, K = 1, clock = 0;   // K = scale of the burst being spawned
  const spawn = (x, y, z, vx, vy, vz, c, lifeS, sz, dr = 0.97, g = 3, f = 0, c2) => {
    const i = slot; slot = (slot + 1) % N;
    pos[i * 3] = x; pos[i * 3 + 1] = y; pos[i * 3 + 2] = z; vel[i * 3] = vx * K; vel[i * 3 + 1] = vy * K; vel[i * 3 + 2] = vz * K;
    C.set(c); col[i * 3] = C.r; col[i * 3 + 1] = C.g; col[i * 3 + 2] = C.b;
    if (c2) { C.set(c2); col2[i * 3] = C.r; col2[i * 3 + 1] = C.g; col2[i * 3 + 2] = C.b; }
    life[i] = max[i] = lifeS; base[i] = sz * 1.5 * Math.pow(K, 0.3); scl[i] = K; drag[i] = dr; grav[i] = g * K; flag[i] = f; emit[i] = 0; alpha[i] = 1; size[i] = base[i];
    return i;
  };
  const dir = () => { const u = Math.random() * 2 - 1, a = Math.random() * 6.283, r = Math.sqrt(1 - u * u); return [r * Math.cos(a), u, r * Math.sin(a)]; };
  const pick = () => PAL[Math.floor(Math.random() * PAL.length)];
  // a flat picture (heart, star, snowflake, tree) drawn facing me: x across the screen, y up
  // pictures are drawn by stars flying out along the outline (a streak each), hold the shape, then melt into falling gold glitter
  const flat = (p, face, pts2, v, c, lifeS, sz, g = 1.2, f = 0) => pts2.forEach(([x, y, cc]) => { const j = 1 + (Math.random() - 0.5) * 0.04;
    spawn(p.x, p.y, p.z, face.x * x * v * j, y * v * j, face.z * x * v * j, cc || c, lifeS + Math.random() * 0.6, sz * 0.85, 0.95, g * 0.6, f | 32 | 256, "#ffe3a0"); });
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
    heart(p, [a], face) { const s = []; for (let k = 0; k < 110; k++) { const t = k / 110 * 6.283; s.push([16 * Math.sin(t) ** 3, 13 * Math.cos(t) - 5 * Math.cos(2 * t) - 2 * Math.cos(3 * t) - Math.cos(4 * t)]); } flat(p, face, s, 0.75, a, 2.2, 1.2); },
    double(p, [a], f, [b]) { SHELL.peony(p, [a, a]); for (let k = 0; k < 80; k++) { const d = dir(), v = 6.5; spawn(p.x, p.y, p.z, d[0] * v, d[1] * v, d[2] * v, b, 1.8, 1, 0.955, 3); } },
    // gold brocade crown: long glittering trails that hang and fall slowly
    kamuro(p) { for (let k = 0; k < 150; k++) { const d = dir(), v = 11 + Math.random() * 1.5; spawn(p.x, p.y, p.z, d[0] * v, d[1] * v + 1, d[2] * v, "#ffc95c", 4.8 + Math.random(), 1.0, 0.958, 1.1, 1 | 2); } },
    // white stars that hang and blink all together
    strobe(p) { for (let k = 0; k < 110; k++) { const d = dir(), v = 8 + Math.random() * 3; spawn(p.x, p.y, p.z, d[0] * v, d[1] * v, d[2] * v, "#ffffff", 3.4 + Math.random() * 0.6, 1.3, 0.95, 0.9, 16); } },
    // stars that turn a second colour half way
    change(p, [a], f, [b]) { for (let k = 0; k < 170; k++) { const d = dir(), v = 13 + Math.random() * 1.5; spawn(p.x, p.y, p.z, d[0] * v, d[1] * v, d[2] * v, a, 2.6 + Math.random() * 0.4, 1.15, 0.955, 2.6, 32, b === a ? "#ffffff" : b); } },
    star(p, [a], face) { const s = []; for (let k = 0; k < 10; k++) { const r0 = k % 2 ? 0.42 : 1, r1 = (k + 1) % 2 ? 0.42 : 1, t0 = k / 10 * 6.283, t1 = (k + 1) / 10 * 6.283; for (let j = 0; j < 12; j++) { const u = j / 12; s.push([(Math.sin(t0) * r0 * (1 - u) + Math.sin(t1) * r1 * u) * 14, (Math.cos(t0) * r0 * (1 - u) + Math.cos(t1) * r1 * u) * 14]); } } flat(p, face, s, 0.85, a, 2.3, 1.25); SHELL.glitterCore(p); },
    snowflake(p, a, face) { const s = []; for (let k = 0; k < 6; k++) { const t = k / 6 * 6.283, c = Math.cos(t), sn = Math.sin(t); for (let j = 1; j <= 12; j++) s.push([sn * j * 1.2, c * j * 1.2]); for (const b of [0.45, 0.72]) for (const side of [-1, 1]) for (let j = 1; j <= 4; j++) { const bx = sn * b * 14.4, by = c * b * 14.4, tt = t + side * 0.75; s.push([bx + Math.sin(tt) * j * 1.1, by + Math.cos(tt) * j * 1.1]); } } flat(p, face, s, 0.85, "#d9f1ff", 2.6, 1.15, 0.9); SHELL.glitterCore(p); },
    tree(p, a, face) { const s = []; for (let tier = 0; tier < 3; tier++) { const y0 = 6 - tier * 6, w = 5 + tier * 3.5; for (let j = 0; j <= 14; j++) { const u = j / 14; s.push([-w + 2 * w * u, y0 - 6, "#5dff8a"]); s.push([-w * (1 - u), y0 - 6 + u * 8, "#5dff8a"]); s.push([w * (1 - u), y0 - 6 + u * 8, "#5dff8a"]); } } for (let k = 0; k < 14; k++) s.push([(Math.random() - 0.5) * 12, (Math.random() - 0.6) * 14, Math.random() < 0.5 ? "#ff4d5e" : "#ffcf4a"]); for (let k = 0; k < 10; k++) { const t = k / 10 * 6.283; s.push([Math.sin(t) * 1.4, 9.5 + Math.cos(t) * 1.4, "#fff2a0"]); } for (let j = 0; j < 4; j++) s.push([0, -13.5 - j * 0.8, "#c98a4a"]); flat(p, face, s, 0.85, "#5dff8a", 2.6, 1.2, 0.9); },
    saturn(p, [a, b]) { for (let k = 0; k < 80; k++) { const d = dir(), v = 6; spawn(p.x, p.y, p.z, d[0] * v, d[1] * v, d[2] * v, a, 2.2, 1.1, 0.955, 1.4); } for (let k = 0; k < 110; k++) { const t = k / 110 * 6.283, v = 15; spawn(p.x, p.y, p.z, Math.cos(t) * v, Math.sin(t) * v * 0.3, Math.sin(t) * v, b === a ? "#ffffff" : b, 2.2, 1.1, 0.96, 1.4); } },
    // a few carriers that each break again into a small peony
    multi(p, [a], f, [b]) { for (let k = 0; k < 7; k++) { const d = dir(), v = 9; spawn(p.x, p.y, p.z, d[0] * v, d[1] * v * 0.7 + 2, d[2] * v, k % 2 ? a : b, 0.55 + Math.random() * 0.35, 1.4, 0.96, 1.5, 64 | 1); } },
    smiley(p, [a], face) { const s = []; for (let k = 0; k < 60; k++) { const t = k / 60 * 6.283; s.push([Math.sin(t) * 13, Math.cos(t) * 13]); } for (let k = 0; k < 16; k++) { const t = Math.PI * 0.62 + k / 15 * Math.PI * 0.76; s.push([Math.sin(t) * 8, Math.cos(t) * 8]); } for (const ex of [-4.5, 4.5]) for (let k = 0; k < 6; k++) { const t = k / 6 * 6.283; s.push([ex + Math.sin(t) * 1.2, 4 + Math.cos(t) * 1.2]); } flat(p, face, s, 0.85, a === "#ffffff" ? "#ffcf4a" : a, 2.5, 1.2, 0.9); },
    // 12-03, from the Seoul festival: squares and crowns (mirrored pairs), psychedelic twinkle, rainbow arcs, blue-silver cross
    square(p, [a], face) { const s = []; for (let k = 0; k < 4; k++) for (let j = 0; j < 22; j++) { const u = j / 22 * 2 - 1; s.push(k === 0 ? [u * 12, 12] : k === 1 ? [12, -u * 12] : k === 2 ? [-u * 12, -12] : [-12, u * 12]); } flat(p, face, s, 0.85, a, 2.4, 1.25); SHELL.glitterCore(p); },
    crown(p, a, face) { const s = [], pts = [[-12, -8], [-13, 7], [-6.5, 0], [0, 10], [6.5, 0], [13, 7], [12, -8], [-12, -8]]; for (let k = 0; k < pts.length - 1; k++) for (let j = 0; j < 16; j++) { const u = j / 16; s.push([pts[k][0] + (pts[k + 1][0] - pts[k][0]) * u, pts[k][1] + (pts[k + 1][1] - pts[k][1]) * u]); } for (const [x, y] of [[-13, 7], [0, 10], [13, 7]]) for (let k = 0; k < 6; k++) { const t = k / 6 * 6.283; s.push([x + Math.sin(t) * 1.3, y + 1.6 + Math.cos(t) * 1.3, "#ff4d5e"]); } flat(p, face, s, 0.85, "#ffcf4a", 2.6, 1.25, 0.9, 1); },
    psyche(p) { for (let k = 0; k < 200; k++) { const d = dir(), v = 5 + Math.random() * 9; spawn(p.x, p.y, p.z, d[0] * v, d[1] * v, d[2] * v, PAL[k % 8][0], 3 + Math.random(), 1.0, 0.95, 0.8, 2); } },
    rainbow(p, a, face) { const s = [], C7 = ["#ff4d5e", "#ff8a3d", "#ffcf4a", "#7cff8a", "#4fc3ff", "#5a6bff", "#c77dff"]; C7.forEach((c, i) => { const r = 15 - i * 1.3; for (let k = 0; k <= 30; k++) { const t = -Math.PI / 2 + k / 30 * Math.PI; s.push([Math.sin(t) * r, Math.cos(t) * r - 4, c]); } }); flat(p, face, s, 0.85, "#ffffff", 2.4, 1.1, 0.7); },
    cross(p) { for (let k = 0; k < 180; k++) { const d = dir(), v = 12 + Math.random() * 2; spawn(p.x, p.y, p.z, d[0] * v, d[1] * v, d[2] * v, k % 2 ? "#4f8dff" : "#e8eef8", 2.4, 1.0, 0.955, 2.6, 1); } },
    // silver streaks that fall like a curtain
    waterfall(p) { for (let k = 0; k < 120; k++) { const d = dir(), v = 7 + Math.random() * 2; spawn(p.x, p.y, p.z, d[0] * v, Math.abs(d[1]) * v * 0.4 + 2, d[2] * v, "#f2f6ff", 4.5, 0.85, 0.96, 3.2, 1); } },
  };
  const TYPES = Object.keys(SHELL).filter(k => k !== "glitterCore");
  /** A rocket from the hills that bursts at `at` with shell `type`, k times the usual size. */
  function launch(at, type, face, k = 1, flight) {
    const from = new THREE.Vector3(at.x + (Math.random() - 0.5) * 6, 0, at.z + (Math.random() - 0.5) * 6), t = flight || 1.1 + Math.random() * 0.4;
    K = 1; const i = spawn(from.x, from.y, from.z, (at.x - from.x) / t, (at.y - from.y) / t + 3 * t / 2, (at.z - from.z) / t, "#ffe9b0", t, 1.8, 1, 3, 8 | 1);   // a fat bright head: "rising" has to read in one frame (operator 12-03, D55)
    shell.push({ i, k, type: type || TYPES[Math.floor(Math.random() * TYPES.length)], pal: pick(), pal2: pick(), face: face || new THREE.Vector3(1, 0, 0) });
    sfx?.("whistle");
  }
  /** Any flat picture: `pts` are [x, y(, colour)] in roughly -16..16, drawn facing me at `at` (text, a drawn ornament). */
  function shape(at, pts, face, c = "#ffffff", k = 1, lifeS = 2.6) { K = k; flat(at, face, pts, 0.85, c, lifeS, 1.2, 0.8); K = 1; sfx?.("boom", at, c, k); }
  /** A ground fountain at `at` spraying `c` sparks upward for `dur` seconds. */
  function fountain(at, c = "#ffd98a", dur = 4, k = 1, down = false) { K = k; const i = spawn(at.x, at.y, at.z, 0, 0, 0, c, dur, 0.01, 1, 0, 128); fdir[i] = down ? -1 : 1; K = 1; return i; }
  /** Niagara: a row of emitters from `a` to `b` dripping a curtain of sparks. */
  function niagara(a, b, n = 44, c = "#f4f6ff", dur = 5, k = 1) { for (let j = 0; j < n; j++) fountain(a.clone().lerp(b, j / (n - 1)), j % 3 ? c : "#ffe9b0", dur, k, true); }
  /** A comet: one bright star with a long tail, no burst. */
  function comet(from, d, c = "#fff2c0", k = 1, speed = 26) { K = k; spawn(from.x, from.y, from.z, d.x * speed, d.y * speed, d.z * speed, c, 1.5, 1.6, 0.985, 4, 1); K = 1; }
  /** A mine: stars thrown straight up from the ground, no rocket. */
  function mine(at, c = "#ffcf4a", k = 1) { K = k; for (let j = 0; j < 46; j++) { const a = Math.random() * 6.283, s = Math.random() * 0.28; spawn(at.x, at.y, at.z, Math.cos(a) * s * 22, 20 + Math.random() * 6, Math.sin(a) * s * 22, j % 5 ? c : "#ffffff", 1.3 + Math.random() * 0.4, 1.0, 0.965, 6, 1); } K = 1; sfx?.("crackle"); }
  const at = new THREE.Vector3();
  function update(dt) {
    live = 0; clock += dt;
    const blink = Math.sin(clock * 38) > 0.2 ? 1 : 0.06;
    for (let i = 0; i < N; i++) {
      if (life[i] <= 0) continue; live++;
      life[i] -= dt;
      const k = Math.pow(drag[i], dt * 60);
      vel[i * 3] *= k; vel[i * 3 + 1] = vel[i * 3 + 1] * k - grav[i] * dt; vel[i * 3 + 2] *= k;
      pos[i * 3] += vel[i * 3] * dt; pos[i * 3 + 1] += vel[i * 3 + 1] * dt; pos[i * 3 + 2] += vel[i * 3 + 2] * dt;
      const f = Math.max(0, life[i] / max[i]), age = 1 - f;
      alpha[i] = (flag[i] & 2) ? (Math.random() < 0.5 ? 1 : 0.12) * Math.min(1, f * 2) : (flag[i] & 16) ? blink * Math.min(1, f * 3) : Math.min(1, f * 1.6);
      size[i] = base[i] * (0.6 + 0.4 * f);
      if (flag[i] & 32 && f < 0.55) { col[i * 3] = col2[i * 3]; col[i * 3 + 1] = col2[i * 3 + 1]; col[i * 3 + 2] = col2[i * 3 + 2]; flag[i] &= ~32; if (flag[i] & 256) { flag[i] |= 2; grav[i] *= 2.2; } }   // 256: a picture melts into falling glitter
      { // colour over life: white-hot at the break, the star's colour, then a warm ember as it dies
        const hot = Math.max(0, 1 - age * 6), emb = Math.max(0, (age - 0.7) / 0.3), r = col[i * 3], g = col[i * 3 + 1], b = col[i * 3 + 2];
        dcol[i * 3] = r + (1 - r) * hot; dcol[i * 3 + 1] = (g + (1 - g) * hot) * (1 - emb * 0.45); dcol[i * 3 + 2] = (b + (1 - b) * hot) * (1 - emb * 0.75); }
      { const vx = vel[i * 3], vy = vel[i * 3 + 1], vz = vel[i * 3 + 2], sp = vx * vx + vy * vy + vz * vz, j = i * 6;
        if (sp > 4 && !(flag[i] & 128)) { const L = 0.07; spos[j] = pos[i * 3]; spos[j + 1] = pos[i * 3 + 1]; spos[j + 2] = pos[i * 3 + 2]; spos[j + 3] = pos[i * 3] - vx * L; spos[j + 4] = pos[i * 3 + 1] - vy * L; spos[j + 5] = pos[i * 3 + 2] - vz * L;
          const a = alpha[i] * Math.min(1, sp / 60); scol[j] = dcol[i * 3] * a; scol[j + 1] = dcol[i * 3 + 1] * a; scol[j + 2] = dcol[i * 3 + 2] * a; scol[j + 3] = scol[j + 4] = scol[j + 5] = 0; }
        else spos[j + 1] = spos[j + 4] = -999; }
      if (flag[i] & 128) {   // a fountain: a few sparks up every frame
        alpha[i] = 0; K = scl[i]; C.setRGB(col[i * 3], col[i * 3 + 1], col[i * 3 + 2]); const hex = "#" + C.getHexString(), x = pos[i * 3], y = pos[i * 3 + 1], z = pos[i * 3 + 2];
        if (fdir[i] < 0) { const w = Math.random() < 0.35; spawn(x + (Math.random() - 0.5) * 0.8, y, z, (Math.random() - 0.5) * 0.5, -Math.random() * 1.2, (Math.random() - 0.5) * 0.5, w ? "#ffffff" : hex, 3 + Math.random() * 0.6, 1.0, 0.992, 5, w ? 2 : 0); }
        else for (let j = 0; j < 4; j++) { const a = Math.random() * 6.283, s = Math.random() * 1.6; spawn(x, y, z, Math.cos(a) * s, 9 + Math.random() * 4, Math.sin(a) * s, j ? hex : "#ffffff", 1.1 + Math.random() * 0.5, 0.7, 0.975, 6, j === 0 ? 2 : 0); }
        K = 1; if (life[i] <= 0) { pos[i * 3 + 1] = -999; } continue;
      }
      if (flag[i] & 1 && life[i] > 0 && (emit[i] -= dt) <= 0) {   // trails: a fading spark left behind
        const rocket = flag[i] & 8; emit[i] = rocket ? 0.012 : 0.05;
        C.setRGB(col[i * 3] * 0.8 + 0.2, col[i * 3 + 1] * 0.8 + 0.15, col[i * 3 + 2] * 0.8 + 0.05); K = 1;
        // a rocket lays three sparks along the stretch it flew this frame: an unbroken tail, not a dotted line (D55)
        for (let j = 0, n = rocket ? 3 : 1; j < n; j++) { const b = dt * j / n;
          spawn(pos[i * 3] - vel[i * 3] * b, pos[i * 3 + 1] - vel[i * 3 + 1] * b, pos[i * 3 + 2] - vel[i * 3 + 2] * b, vel[i * 3] * 0.05, vel[i * 3 + 1] * 0.05, vel[i * 3 + 2] * 0.05, rocket ? "#ffcf8a" : "#" + C.getHexString(), rocket ? 0.75 : (flag[i] & 2 ? 1.4 : 0.8), base[i] * 0.5, 0.9, 1.5 * scl[i], flag[i] & 2); }
      }
      if (life[i] > 0) continue;
      at.set(pos[i * 3], pos[i * 3 + 1], pos[i * 3 + 2]); pos[i * 3 + 1] = -999; alpha[i] = 0; spos[i * 6 + 1] = spos[i * 6 + 4] = -999;
      C.setRGB(col[i * 3], col[i * 3 + 1], col[i * 3 + 2]); const hex = "#" + C.getHexString();
      if (flag[i] & 8) {   // a rocket at the top: its shell breaks
        const s = shell.findIndex(r => r.i === i); if (s < 0) continue;
        const r = shell.splice(s, 1)[0]; K = r.k; SHELL[r.type](at.clone(), r.pal, r.face, r.pal2); K = 1; sfx?.("boom", at, r.pal[0], r.k);
      } else if (flag[i] & 4) {   // crossette: each star splits in four
        K = scl[i]; for (let j = 0; j < 4; j++) { const t = j / 4 * 6.283 + Math.random(); spawn(at.x, at.y, at.z, Math.cos(t) * 7, (Math.random() - 0.3) * 4, Math.sin(t) * 7, hex, 1.2, 1.1 / Math.sqrt(K), 0.96, 2.5, 1); } K = 1;
        if (Math.random() < 0.2) sfx?.("crackle");
      } else if (flag[i] & 64) {   // multi-break: a small peony where the carrier ends
        K = scl[i]; for (let j = 0; j < 34; j++) { const d = dir(), v = 6 + Math.random(); spawn(at.x, at.y, at.z, d[0] * v, d[1] * v, d[2] * v, j % 3 ? hex : "#ffffff", 1.4, 1.0 / Math.sqrt(K), 0.955, 2.5); } K = 1;
        sfx?.("crackle");
      }
    }
    geo.attributes.position.needsUpdate = geo.attributes.color.needsUpdate = geo.attributes.aSize.needsUpdate = geo.attributes.aAlpha.needsUpdate = true;
    sgeo.attributes.position.needsUpdate = sgeo.attributes.color.needsUpdate = true;
  }
  return { launch, shape, fountain, niagara, comet, mine, update, SHELL, TYPES, live: () => live, points: pts, spark: (x, y, z, c, s = 0.9) => { K = 1; return spawn(x, y, z, (Math.random() - 0.5) * 2, 1 + Math.random() * 2, (Math.random() - 0.5) * 2, c, 0.9 + Math.random() * 0.6, s, 0.95, 1.5, 2); } };
}
