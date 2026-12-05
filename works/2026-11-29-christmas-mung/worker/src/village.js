// The village room as a Durable Object (plan-live.md, D64): one instance ("v1") holds every visitor's WebSocket with
// the Hibernation API. All rules live in room.js; this file only moves messages between sockets and the room.
// Pings are the literal "p", answered "q" by the runtime without waking the object.
import { DurableObject } from "cloudflare:workers";
import { makeRoom } from "./room.js";

const OPEN = 1, ALARM_MS = 30000, MSG_MAX = 2000;

export class Village extends DurableObject {
  constructor(ctx, env) {
    super(ctx, env);
    this.room = makeRoom();
    this.socks = new WeakMap();
    ctx.setWebSocketAutoResponse(new WebSocketRequestResponsePair("p", "q"));
    const open = ctx.getWebSockets().filter(ws => ws.readyState === OPEN).map(ws => this.sock(ws));
    this.room.rebuild(open);
  }

  sock(ws) {
    let s = this.socks.get(ws);
    if (!s) { s = { ws, a: ws.deserializeAttachment() || {} }; this.socks.set(ws, s); }
    return s;
  }

  send(s, msg) { try { s.ws.send(typeof msg === "string" ? msg : JSON.stringify(msg)); } catch {} }

  /** Deliver a room result: messages first, then closes (each close also drops the socket from the room). */
  apply(r, from) {
    for (const { to, msg } of r.out) {
      const text = JSON.stringify(msg);
      const list = to === "all" ? this.room.joined() : to === "others" ? this.room.joined().filter(s => s !== from) : [to];
      for (const s of list) this.send(s, text);
    }
    for (const { sock, code, reason } of r.close) {
      this.send(sock, { t: "bye", code: reason });
      try { sock.ws.close(code, reason); } catch {}
      const d = this.room.drop(sock);
      if (d.out.length) this.apply(d, sock);
    }
  }

  async ensureAlarm() { if (!(await this.ctx.storage.getAlarm())) await this.ctx.storage.setAlarm(Date.now() + ALARM_MS); }

  async fetch(req) {
    const url = new URL(req.url);
    if (url.pathname === "/chat" && req.method === "POST") {
      let m; try { m = await req.json(); } catch { return new Response("bad", { status: 400 }); }
      this.apply(this.room.chat(m));
      return new Response("ok");
    }
    if (url.pathname !== "/live") return new Response("not found", { status: 404 });
    if (this.env.LIVE === "0") { this.apply(this.room.off()); return new Response("off", { status: 503 }); }
    if ((req.headers.get("upgrade") || "").toLowerCase() !== "websocket") return new Response("upgrade", { status: 426 });
    const pair = new WebSocketPair(), [client, server] = Object.values(pair);
    this.ctx.acceptWebSocket(server);
    const a = { who: req.headers.get("x-who"), cc: req.headers.get("x-cc") || "", ipk: req.headers.get("x-ipk") || "?", mung: +(req.headers.get("x-mung") || 0), at: Date.now(), joined: false };
    server.serializeAttachment(a);
    const s = { ws: server, a }; this.socks.set(server, s);
    const added = this.room.add(s, Date.now());
    if (added.close.length) { this.apply(added); return new Response(null, { status: 101, webSocket: client, headers: { "Sec-WebSocket-Protocol": "mung" } }); }
    await this.ensureAlarm();
    return new Response(null, { status: 101, webSocket: client, headers: { "Sec-WebSocket-Protocol": "mung" } });
  }

  async webSocketMessage(ws, data) {
    if (this.env.LIVE === "0") { this.apply(this.room.off()); return; }
    let m = null;   // junk still goes through the room's rate limit (null), so a flood of it gets the socket closed
    if (typeof data === "string" && data.length <= MSG_MAX) { try { m = JSON.parse(data); } catch {} }
    const s = this.sock(ws);
    try {
      const r = this.room.step(s, m, Date.now());
      if (s.a.joined) ws.serializeAttachment(s.a);
      this.apply(r, s);
    } catch (e) { console.log("village step failed", String(e)); }
  }

  async webSocketClose(ws, code) {
    const s = this.sock(ws);
    this.apply(this.room.drop(s), s);
    try { ws.close(code === 1005 || code === 1006 ? 1000 : code, "bye"); } catch {}
  }

  async webSocketError(ws) { const s = this.sock(ws); this.apply(this.room.drop(s), s); }

  async alarm() {
    const r = this.room.sweep(Date.now(), s => this.ctx.getWebSocketAutoResponseTimestamp(s.ws)?.getTime() ?? null);
    this.apply(r);
    if (this.room.socks().length) await this.ctx.storage.setAlarm(Date.now() + ALARM_MS);
  }
}
