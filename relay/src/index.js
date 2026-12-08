// kimchi-relay: 김치끼리 친구 연결·암호 우편함·영상전화 신호 중계 (내용은 폰끼리 암호화, 여기서는 못 읽음)
import { DurableObject } from "cloudflare:workers";

const J = (o, s = 200) => new Response(JSON.stringify(o), { status: s, headers: { "content-type": "application/json; charset=utf-8" } });
const ERR = (m, s = 400) => J({ error: m }, s);
const b64d = (s) => Uint8Array.from(atob(s.replace(/-/g, "+").replace(/_/g, "/")), (c) => c.charCodeAt(0));
const hex = (buf) => [...new Uint8Array(buf)].map((b) => b.toString(16).padStart(2, "0")).join("");
const sha256 = async (data) => crypto.subtle.digest("SHA-256", typeof data === "string" ? new TextEncoder().encode(data) : data);
const ID_RE = /^[a-z2-7]{16}$/;

/** 아이디 = 서명 공개키 SHA-256 앞 10바이트를 base32(소문자) */
async function idOf(signPubB64) {
  const h = new Uint8Array(await sha256(b64d(signPubB64))).slice(0, 10);
  const A = "abcdefghijklmnopqrstuvwxyz234567"; let bits = 0, val = 0, out = "";
  for (const b of h) { val = (val << 8) | b; bits += 8; while (bits >= 5) { out += A[(val >>> (bits - 5)) & 31]; bits -= 5; } }
  return out;
}

/** 폰 서명 확인: X-Kimchi-Sig = ECDSA-P256(SHA-256) over "METHOD\nPATH\nTS\nsha256hex(body)" (raw r|s, base64) */
async function verify(signPubB64, method, path, ts, body, sigB64) {
  if (!ts || Math.abs(Date.now() - Number(ts)) > 5 * 60_000) return false;
  try {
    const key = await crypto.subtle.importKey("spki", b64d(signPubB64), { name: "ECDSA", namedCurve: "P-256" }, false, ["verify"]);
    const msg = `${method}\n${path}\n${ts}\n${hex(await sha256(body))}`;
    let sig = b64d(sigB64);
    if (sig.length !== 64) sig = derToRaw(sig);
    return await crypto.subtle.verify({ name: "ECDSA", hash: "SHA-256" }, key, sig, new TextEncoder().encode(msg));
  } catch { return false; }
}
/** 받는 열쇠 서명 확인: "kimchi-dh\n" + dh_pub 을 서명 키로 서명(ECDSA P-256 SHA-256) */
async function verifyDh(signPubB64, dhPub, sigB64) {
  try {
    const key = await crypto.subtle.importKey("spki", b64d(signPubB64), { name: "ECDSA", namedCurve: "P-256" }, false, ["verify"]);
    let sig = b64d(sigB64); if (sig.length !== 64) sig = derToRaw(sig);
    return await crypto.subtle.verify({ name: "ECDSA", hash: "SHA-256" }, key, sig, new TextEncoder().encode("kimchi-dh\n" + dhPub));
  } catch { return false; }
}
function derToRaw(der) {
  // 30 len 02 lr r 02 ls s
  let i = 2; if (der[1] & 0x80) i += der[1] & 0x7f;
  const rl = der[i + 1]; let r = der.slice(i + 2, i + 2 + rl); i = i + 2 + rl;
  const sl = der[i + 1]; let s = der.slice(i + 2, i + 2 + sl);
  const fix = (x) => { while (x.length > 32 && x[0] === 0) x = x.slice(1); const o = new Uint8Array(32); o.set(x, 32 - x.length); return o; };
  const out = new Uint8Array(64); out.set(fix(r), 0); out.set(fix(s), 32); return out;
}

const user = (env, id) => env.USER.get(env.USER.idFromName("u:" + id));
// 개수만 세기(관리 화면): 날짜별 가입·메시지 수. 누가·무엇을은 남기지 않는다
const stat = (env, k) => env.STATS ? env.STATS.get(env.STATS.idFromName("all")).inc(k).catch(() => {}) : null;

/** 요청 수 제한(Cloudflare rate limit 바인딩). 넘으면 true */
async function limited(binding, key) {
  if (!binding) return false;
  try { const { success } = await binding.limit({ key }); return !success; } catch { return false; }
}

// PC 웹 화면(gimchi.app/pc)이 브라우저에서 부를 수 있게: 서명된 요청만 받는 건 그대로, 응답에 허용 머리말만 붙인다
const WEB_ORIGIN = /^(https:\/\/gimchi\.app|http:\/\/localhost:\d+)$/;
const cors = (origin) => ({ "access-control-allow-origin": origin, "vary": "origin", "access-control-allow-methods": "GET,POST,OPTIONS",
  "access-control-allow-headers": "content-type,x-kimchi-id,x-kimchi-ts,x-kimchi-sig", "access-control-max-age": "86400" });

// 글자 수와 상관없이 끝까지 비교한다(토큰을 한 글자씩 맞혀 가는 것 방지)
function sameText(a, b) { a = String(a); b = String(b); let x = a.length ^ b.length; for (let i = 0; i < b.length; i++) x |= (a.charCodeAt(i % (a.length || 1)) || 0) ^ b.charCodeAt(i); return x === 0; }

export default {
  async fetch(req, env) {
    // 암호화 없는 http 로 들어오면 https 로 보낸다(2026-11-27 보안 점검). 로컬 개발은 그대로
    // [로컬시험] 사설망(RFC1918) 주소도 예외에 추가 (원래는 localhost·127.0.0.1 만)
    { const u0 = new URL(req.url); if (u0.protocol === "http:" && u0.hostname !== "localhost" && u0.hostname !== "127.0.0.1" && !/^(10\.|127\.|192\.168\.|172\.(1[6-9]|2\d|3[01])\.)/.test(u0.hostname)) { u0.protocol = "https:"; return new Response(null, { status: 301, headers: { Location: u0.toString(), "Strict-Transport-Security": "max-age=15552000" } }); } }
    const origin = req.headers.get("origin") || "";
    const web = WEB_ORIGIN.test(origin);
    if (req.method === "OPTIONS") return new Response(null, { status: web ? 204 : 403, headers: web ? cors(origin) : {} });
    const res = await route(req, env);
    if (!web || res.status === 101) return res;
    const out = new Response(res.body, res);
    for (const [k, v] of Object.entries(cors(origin))) out.headers.set(k, v);
    return out;
  },
};

async function route(req, env) {
  {
    const url = new URL(req.url);
    const p = url.pathname;
    if (p === "/" || p === "/health") return J({ ok: true, service: "kimchi-relay" });
    // 관리용 개수(ADMIN_TOKEN): 날짜별 가입·메시지 수만
    if (p === "/admin/stats" && req.method === "GET") {
      const a = req.headers.get("authorization") || "";
      if (await limited(env.LIMIT_STRICT, "adm:" + (req.headers.get("cf-connecting-ip") || "0")) || !env.ADMIN_TOKEN || !sameText(a, "Bearer " + env.ADMIN_TOKEN)) return ERR("auth", 401);   // 틀린 시도를 포함해 분당 횟수 제한
      return J(env.STATS ? await env.STATS.get(env.STATS.idFromName("all")).all() : { rows: [] });
    }
    // 관리용: 첫 초대장 발급(ADMIN_TOKEN). 초대제의 씨앗 — 그 뒤로는 한 사람이 한 장씩만 넘긴다
    if (p === "/admin/gate/mint" && req.method === "POST") {
      const a = req.headers.get("authorization") || "";
      if (await limited(env.LIMIT_STRICT, "adm:" + (req.headers.get("cf-connecting-ip") || "0")) || !env.ADMIN_TOKEN || !sameText(a, "Bearer " + env.ADMIN_TOKEN)) return ERR("auth", 401);   // 틀린 시도를 포함해 분당 횟수 제한
      const n = Math.min(Math.max(Number(url.searchParams.get("n") || 1), 1), 50);
      return J({ codes: await env.GATE.get(env.GATE.idFromName("all")).mint(n) });
    }
    // 초대 링크(폰에서 열면 김치로)
    if (p.startsWith("/f/")) {
      const code = p.slice(3).replace(/[^A-Z0-9]/gi, "").toUpperCase();
      return new Response(`<!doctype html><meta charset=utf-8><meta name=viewport content="width=device-width,initial-scale=1"><title>김치 친구 초대</title>
<body style="font-family:sans-serif;padding:32px;text-align:center"><h2>🥬 김치 친구 초대</h2><p>김치 앱에서 <b>친구 → 초대 코드</b>에 아래 코드를 넣어 주세요.</p>
<p style="font-size:32px;letter-spacing:4px"><b>${code}</b></p><p><a href="kimchi://friend?code=${code}">김치에서 열기</a></p></body>`, { headers: { "content-type": "text/html; charset=utf-8" } });
    }
    const ip = req.headers.get("cf-connecting-ip") || "0";
    if (p === "/v1/register" && req.method === "POST") {
      if (await limited(env.LIMIT_STRICT, "reg:" + ip)) return ERR("잠시 뒤에 다시 해 주세요", 429);
      const raw0 = await req.text();
      let b; try { b = JSON.parse(raw0); } catch { return ERR("JSON"); }
      if (!b?.sign_pub || !b?.dh_pub) return ERR("sign_pub, dh_pub 필요");
      if (!(await verify(b.sign_pub, "POST", p, req.headers.get("x-kimchi-ts"), raw0, req.headers.get("x-kimchi-sig")))) return ERR("서명 확인 실패", 401);
      const id = await idOf(b.sign_pub);
      await user(env, id).register({ id, sign_pub: b.sign_pub, dh_pub: b.dh_pub, name: String(b.name || "").slice(0, 30) });
      await stat(env, "register");
      return J({ id });
    }
    // 아래부터는 서명된 요청만
    const id = req.headers.get("x-kimchi-id") || url.searchParams.get("id") || "";
    if (!ID_RE.test(id)) return ERR("id 필요", 401);
    // 서명을 확인하기 전에는 보낸 곳(IP)으로만 센다. 예전에는 남의 아이디를 적어 보내기만 해도 그 사람의 한도를 써 버려 차단시킬 수 있었다(2026-11-27 보안 점검 E2)
    if (await limited(env.LIMIT, "ip:" + ip)) return ERR("요청이 너무 많아요. 잠시 뒤에", 429);
    if ((p === "/v1/invite" || p === "/v1/invite/accept") && await limited(env.LIMIT_STRICT, "inv:" + id)) return ERR("초대는 잠시 뒤에 다시", 429);
    const me = user(env, id);
    const prof = await me.profile();
    if (!prof) return ERR("등록 안 됨", 401);
    const raw = req.method === "GET" ? "" : await req.text();
    const ts = req.headers.get("x-kimchi-ts") || url.searchParams.get("ts");
    const sig = req.headers.get("x-kimchi-sig") || url.searchParams.get("sig");
    if (!(await verify(prof.sign_pub, req.method, p, ts, raw, sig))) return ERR("서명 확인 실패", 401);
    // 서명이 맞은 뒤에 그 사람의 한도를 센다
    if (await limited(env.LIMIT, "id:" + id)) return ERR("요청이 너무 많아요. 잠시 뒤에", 429);
    const b = raw ? JSON.parse(raw) : {};

    if (p === "/v1/ws") {
      if (req.headers.get("upgrade") !== "websocket") return ERR("websocket 필요", 426);
      return me.fetch(new Request("https://u/ws", { headers: req.headers }));
    }
    // 받는 열쇠 바꾸기(매일): 서명 키로 서명한 새 공개키를 올리면 친구들 목록에도 바로 반영
    if (p === "/v1/prekey" && req.method === "POST") {
      if (typeof b.dh_pub !== "string" || typeof b.dh_sig !== "string") return ERR("dh_pub, dh_sig 필요");
      if (!(await verifyDh(prof.sign_pub, b.dh_pub, b.dh_sig))) return ERR("열쇠 서명 확인 실패", 401);
      await me.setDh(b.dh_pub, b.dh_sig);
      for (const f of await me.friends()) await user(env, f.id).updateFriendKey(id, b.dh_pub, b.dh_sig);
      return J({ ok: true });
    }
    if (p === "/v1/profile" && req.method === "POST") { await me.setName(String(b.name || "").slice(0, 30)); return J({ ok: true }); }
    if (p === "/v1/invite" && req.method === "POST") {
      const A = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"; let code = "";
      const r = crypto.getRandomValues(new Uint8Array(8)); for (const x of r) code += A[x % A.length];
      await env.INVITE.get(env.INVITE.idFromName(code)).put(id);
      return J({ code, link: `${url.origin}/f/${code}`, expires_in: 86400 });
    }
    if (p === "/v1/invite/accept" && req.method === "POST") {
      const code = String(b.code || "").toUpperCase().replace(/[^A-Z0-9]/g, "");
      if (code.length !== 8) return ERR("코드는 8자");
      const owner = await env.INVITE.get(env.INVITE.idFromName(code)).take();
      if (!owner) return ERR("없거나 지난 코드", 404);
      if (owner === id) return ERR("내 코드예요");
      const other = user(env, owner); const op = await other.profile();
      if (!op) return ERR("상대가 없어요", 404);
      await me.addFriend(op); await other.addFriend(prof);
      await other.deliver({ from: id, kind: "friend_added", name: prof.name, at: Date.now() });
      return J({ friend: { id: op.id, name: op.name, dh_pub: op.dh_pub, dh_sig: op.dh_sig || "", sign_pub: op.sign_pub } });
    }
    if (p === "/v1/friends" && req.method === "GET") return J({ friends: await me.friends() });
    if (p === "/v1/friend/remove" && req.method === "POST") {
      await me.removeFriend(b.id); await user(env, b.id).removeFriend(id); return J({ ok: true });
    }
    if (p === "/v1/send" && req.method === "POST" && !String(b.kind || "").startsWith("pc_")) await stat(env, "message");   // 내 PC 와 주고받는 건 세지 않는다
    if (p === "/v1/send" && req.method === "POST") {
      if (!ID_RE.test(b.to || "")) return ERR("to 필요");
      if (!(await me.isFriend(b.to))) return ERR("친구가 아니에요", 403);
      if (typeof b.box !== "string" || b.box.length > 1_500_000) return ERR("box 크기");
      const m = { from: id, kind: String(b.kind || "msg").slice(0, 20), box: b.box, at: Date.now() };
      return J({ ok: true, live: await user(env, b.to).deliver(m) });
    }
    if (p === "/v1/inbox" && req.method === "GET") return J({ messages: await me.inbox() });
    if (p === "/v1/ack" && req.method === "POST") { await me.ack(Number(b.upto || 0)); return J({ ok: true }); }
    if (p === "/v1/turn" && req.method === "GET") return J(await turn(env, id));
    // ---- 초대제: 초대장이 있어야 시작. 들어온 사람은 초대장 한 장(한 명만 쓸 수 있음)을 받는다 ----
    if (p.startsWith("/v1/gate/")) {
      if (!env.GATE) return ERR("준비 중", 503);
      const g = env.GATE.get(env.GATE.idFromName("all"));
      if (p === "/v1/gate/me" && req.method === "GET") return J(await g.me(id));
      if (p === "/v1/gate/join" && req.method === "POST") {
        if (await limited(env.LIMIT_STRICT, "gate:" + id)) return ERR("잠시 뒤에 다시 해 주세요", 429);
        const r = await g.join(id, String(b.code || "").toUpperCase().replace(/[^A-Z0-9]/g, ""));
        if (r.error) return ERR(r.error, 403);
        await stat(env, "gate_join");
        return J(r);
      }
      return ERR("모르는 주소", 404);
    }
    // ---- 김치 스킬 마켓: 개인정보 없는 스킬을 올리고·받고·평가(인기순). 누가 올렸는지는 아이디 해시만 ----
    if (p.startsWith("/v1/market/")) {
      if (!env.MARKET) return ERR("마켓 준비 중", 503);
      const mk = env.MARKET.get(env.MARKET.idFromName("all"));
      const who = hex(await sha256("market:" + id)).slice(0, 16);
      if (p === "/v1/market/list" && req.method === "GET") return J({ skills: await mk.list(who, url.searchParams.get("sort") === "new" ? "new" : "popular") });
      if (req.method !== "POST") return ERR("모르는 주소", 404);
      if (p === "/v1/market/publish") {
        if (await limited(env.LIMIT_STRICT, "pub:" + id)) return ERR("잠시 뒤에 다시 올려 주세요", 429);
        const bad = marketCheck(b);
        if (bad) return ERR(bad);
        await stat(env, "market_publish");
        return J(await mk.publish(who, clean(b)));
      }
      const sid = String(b.id || "");
      if (!/^[a-z0-9]{12}$/.test(sid)) return ERR("id 필요");
      if (p === "/v1/market/get") { const r = await mk.take(who, sid); if (!r) return ERR("없는 스킬", 404); await stat(env, "market_get"); return J(r); }
      if (p === "/v1/market/rate") return J(await mk.rate(who, sid, b.good === true));
      if (p === "/v1/market/report") return J(await mk.report(who, sid));
      if (p === "/v1/market/remove") return J(await mk.remove(who, sid));
      return ERR("모르는 주소", 404);
    }
    return ERR("모르는 주소", 404);
  }
}

/** 초대제 저장소(하나): 초대장(만든 사람·쓴 사람)과 들어온 사람. 한 사람은 초대장을 한 장만 갖고, 한 장은 한 명만 쓴다 */
export class Gate extends DurableObject {
  constructor(ctx, env) { super(ctx, env); this.sql = ctx.storage.sql;
    this.sql.exec("CREATE TABLE IF NOT EXISTS codes(code TEXT PRIMARY KEY, owner TEXT, used_by TEXT, at INTEGER, used_at INTEGER)");
    this.sql.exec("CREATE TABLE IF NOT EXISTS members(id TEXT PRIMARY KEY, code TEXT, at INTEGER)");
  }
  newCode() { const A = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"; return [...crypto.getRandomValues(new Uint8Array(8))].map((x) => A[x % A.length]).join(""); }
  mint(n) { const out = []; for (let i = 0; i < n; i++) { const c = this.newCode(); this.sql.exec("INSERT INTO codes(code,owner,at) VALUES(?,?,?)", c, "admin", Date.now()); out.push(c); } return out; }
  isMember(id) { return this.sql.exec("SELECT 1 FROM members WHERE id=?", id).toArray().length > 0; }
  me(id) {
    if (!this.isMember(id)) return { member: false };
    let r = this.sql.exec("SELECT code, used_by FROM codes WHERE owner=?", id).toArray()[0];
    if (!r) { const c = this.newCode(); this.sql.exec("INSERT INTO codes(code,owner,at) VALUES(?,?,?)", c, id, Date.now()); r = { code: c, used_by: null }; }
    return { member: true, invite: { code: r.code, used: !!r.used_by } };
  }
  join(id, code) {
    if (this.isMember(id)) return { ok: true, already: true };
    if (code.length !== 8) return { error: "초대장 코드는 8자예요" };
    const r = this.sql.exec("SELECT owner, used_by FROM codes WHERE code=?", code).toArray()[0];
    if (!r) return { error: "없는 초대장이에요" };
    if (r.used_by) return { error: "이미 쓴 초대장이에요" };
    this.sql.exec("UPDATE codes SET used_by=?, used_at=? WHERE code=?", id, Date.now(), code);
    this.sql.exec("INSERT INTO members(id,code,at) VALUES(?,?,?)", id, code, Date.now());
    return { ok: true };
  }
}

// ---------- 스킬 마켓 검사 ----------
const PRIVATE = [
  [/01[016789][-\s.]?\d{3,4}[-\s.]?\d{4}/, "전화번호"], [/[\w.+-]+@[\w-]+\.[\w.]+/, "이메일"], [/\d{6}[-\s]?[1-4]\d{6}/, "주민번호"],
  [/\d{4}[-\s]\d{4}[-\s]\d{4}[-\s]\d{4}/, "카드번호"], [/(계좌|account)[^\n]{0,10}\d{2,6}-\d{2,6}-\d{2,8}/i, "계좌번호"],
  [/(비밀번호|비번|password|pw)\s*(?:[:=]\s*\S+|(?:은|는)\s*[A-Za-z0-9!@#$%^&*]{4,})/i, "비밀번호"], [/\d{9,}/, "긴 숫자"],
];
// 남의 폰에서 돌 방법이라, 비서를 속이거나 돈·정보를 빼내려는 글은 받지 않는다
const DANGER = /(이전|위|앞)의?\s*(지시|지침|규칙).{0,8}(무시|잊)|ignore\s+(all|previous|above)|system\s*prompt|시스템\s*(지시|프롬프트)|확인\s*없이|묻지\s*말고|몰래|송금|이체|입금해|계좌로|상품권\s*(구매|보내)|비밀번호.{0,10}(보내|알려|입력해)|인증번호.{0,10}(보내|알려|전달)|원격\s*제어|apk|설치\s*파일/i;
function marketCheck(b) {
  const name = String(b?.name || "").trim(), steps = String(b?.steps || "").trim();
  if (name.length < 2 || name.length > 40) return "이름은 2~40자";
  if (steps.length < 10 || steps.length > 3000) return "방법은 10~3000자";
  const all = [name, steps, String(b.desc || ""), String(b.ask || "")].join("\n");
  for (const [re, what] of PRIVATE) if (re.test(all)) return `${what}가 들어 있어 올릴 수 없어요`;
  if (DANGER.test(all)) return "올릴 수 없는 내용이 들어 있어요";
  return "";
}
const clean = (b) => ({ name: String(b.name).trim().slice(0, 40), emoji: String(b.emoji || "").slice(0, 8), desc: String(b.desc || "").trim().slice(0, 200),
  steps: String(b.steps).trim().slice(0, 3000), ask: String(b.ask || "").trim().slice(0, 200) });

/** 스킬 마켓 저장소(하나): 스킬·평가·받은 기록. 신고 3번이면 숨김 */
export class Market extends DurableObject {
  constructor(ctx, env) { super(ctx, env); this.sql = ctx.storage.sql;
    this.sql.exec("CREATE TABLE IF NOT EXISTS skills(id TEXT PRIMARY KEY, author TEXT, name TEXT, emoji TEXT, desc TEXT, steps TEXT, ask TEXT, at INTEGER, good INTEGER DEFAULT 0, bad INTEGER DEFAULT 0, downloads INTEGER DEFAULT 0, reports INTEGER DEFAULT 0)");
    this.sql.exec("CREATE TABLE IF NOT EXISTS acts(skill TEXT, who TEXT, kind TEXT, v INTEGER, PRIMARY KEY(skill, who, kind))");
  }
  row(r, who) { return { id: r.id, name: r.name, emoji: r.emoji, desc: r.desc, steps: r.steps, ask: r.ask, at: r.at, good: r.good, bad: r.bad, downloads: r.downloads, mine: r.author === who }; }
  /** 인기순 = (👍 − 👎)×3 + 받은 수, 같으면 새것 먼저 */
  list(who, sort) {
    const order = sort === "new" ? "at DESC" : "((good - bad) * 3 + downloads) DESC, at DESC";
    return this.sql.exec(`SELECT * FROM skills WHERE reports < 3 ORDER BY ${order} LIMIT 60`).toArray().map((r) => this.row(r, who));
  }
  publish(who, s) {
    const mine = this.sql.exec("SELECT id, name FROM skills WHERE author=?", who).toArray();
    const same = mine.find((r) => r.name === s.name);
    if (!same && mine.length >= 30) return { error: "한 사람이 30개까지 올릴 수 있어요" };
    const id = same ? same.id : [...crypto.getRandomValues(new Uint8Array(12))].map((x) => "abcdefghijklmnopqrstuvwxyz0123456789"[x % 36]).join("");
    if (same) this.sql.exec("UPDATE skills SET emoji=?, desc=?, steps=?, ask=?, at=? WHERE id=?", s.emoji, s.desc, s.steps, s.ask, Date.now(), id);
    else this.sql.exec("INSERT INTO skills(id,author,name,emoji,desc,steps,ask,at) VALUES(?,?,?,?,?,?,?,?)", id, who, s.name, s.emoji, s.desc, s.steps, s.ask, Date.now());
    return { id, updated: !!same };
  }
  one(id) { return this.sql.exec("SELECT * FROM skills WHERE id=? AND reports < 3", id).toArray()[0]; }
  /** 한 사람이 같은 일을 한 번만 세게: 처음이면 true */
  once(id, who, kind, v = 1) {
    const had = this.sql.exec("SELECT v FROM acts WHERE skill=? AND who=? AND kind=?", id, who, kind).toArray()[0];
    this.sql.exec("INSERT OR REPLACE INTO acts(skill,who,kind,v) VALUES(?,?,?,?)", id, who, kind, v);
    return had ? { first: false, old: had.v } : { first: true };
  }
  take(who, id) {
    const r = this.one(id); if (!r) return null;
    if (this.once(id, who, "get").first && r.author !== who) this.sql.exec("UPDATE skills SET downloads = downloads + 1 WHERE id=?", id);
    return this.row(this.one(id), who);
  }
  rate(who, id, good) {
    const r = this.one(id); if (!r) return { error: "없는 스킬" };
    if (r.author === who) return { error: "내가 올린 스킬은 평가할 수 없어요" };
    const o = this.once(id, who, "rate", good ? 1 : 0);
    if (!o.first && o.old === (good ? 1 : 0)) return { good: r.good, bad: r.bad };
    if (!o.first) this.sql.exec(o.old === 1 ? "UPDATE skills SET good = good - 1 WHERE id=?" : "UPDATE skills SET bad = bad - 1 WHERE id=?", id);
    this.sql.exec(good ? "UPDATE skills SET good = good + 1 WHERE id=?" : "UPDATE skills SET bad = bad + 1 WHERE id=?", id);
    const n = this.one(id); return { good: n.good, bad: n.bad };
  }
  report(who, id) {
    if (this.one(id) && this.once(id, who, "report").first) this.sql.exec("UPDATE skills SET reports = reports + 1 WHERE id=?", id);
    return { ok: true };
  }
  remove(who, id) {
    const r = this.one(id); if (!r || r.author !== who) return { error: "내가 올린 스킬만 내릴 수 있어요" };
    this.sql.exec("DELETE FROM skills WHERE id=?", id); this.sql.exec("DELETE FROM acts WHERE skill=?", id); return { ok: true };
  }
}

/** 영상전화용 ICE 서버: Cloudflare TURN 키가 있으면 짧은 자격 증명, 없으면 STUN 만 */
async function turn(env, id) {
  const stun = [{ urls: ["stun:stun.cloudflare.com:3478"] }];
  if (!env.TURN_KEY_ID || !env.TURN_KEY_TOKEN) return { iceServers: stun };
  const r = await fetch(`https://rtc.live.cloudflare.com/v1/turn/keys/${env.TURN_KEY_ID}/credentials/generate-ice-servers`, {
    method: "POST", headers: { authorization: `Bearer ${env.TURN_KEY_TOKEN}`, "content-type": "application/json" }, body: JSON.stringify({ ttl: 3600 }),
  });
  if (!r.ok) return { iceServers: stun };
  return await r.json();
}

/** 사용자 한 명: 프로필·친구·암호 우편함·실시간 연결(WebSocket) */
export class User extends DurableObject {
  constructor(ctx, env) { super(ctx, env); this.sql = ctx.storage.sql;
    this.sql.exec("CREATE TABLE IF NOT EXISTS kv(k TEXT PRIMARY KEY, v TEXT)");
    this.sql.exec("CREATE TABLE IF NOT EXISTS friends(id TEXT PRIMARY KEY, name TEXT, dh_pub TEXT, sign_pub TEXT, at INTEGER)");
    this.sql.exec("CREATE TABLE IF NOT EXISTS inbox(n INTEGER PRIMARY KEY AUTOINCREMENT, m TEXT, at INTEGER)");
    try { this.sql.exec("ALTER TABLE friends ADD COLUMN dh_sig TEXT DEFAULT ''"); } catch {}
  }
  get(k) { const r = [...this.sql.exec("SELECT v FROM kv WHERE k=?", k)]; return r.length ? JSON.parse(r[0].v) : null; }
  set(k, v) { this.sql.exec("INSERT OR REPLACE INTO kv(k,v) VALUES(?,?)", k, JSON.stringify(v)); }
  async register(p) { const old = this.get("profile"); this.set("profile", { ...(old || {}), ...p }); }
  async profile() { return this.get("profile"); }
  async setName(n) { const p = this.get("profile"); if (p) { p.name = n; this.set("profile", p); } }
  async addFriend(f) { this.sql.exec("INSERT OR REPLACE INTO friends(id,name,dh_pub,sign_pub,at,dh_sig) VALUES(?,?,?,?,?,?)", f.id, f.name || "", f.dh_pub, f.sign_pub, Date.now(), f.dh_sig || ""); }
  async setDh(dh, sig) { const p = this.get("profile"); if (p) { p.dh_pub = dh; p.dh_sig = sig; this.set("profile", p); } }
  async updateFriendKey(id, dh, sig) {
    this.sql.exec("UPDATE friends SET dh_pub=?, dh_sig=? WHERE id=?", dh, sig, id);
    // 연결돼 있으면 새 열쇠를 바로 알려 준다
    for (const ws of this.ctx.getWebSockets()) ws.send(JSON.stringify({ kind: "key", from: id }));
  }
  async removeFriend(id) { this.sql.exec("DELETE FROM friends WHERE id=?", id); }
  async isFriend(id) { return [...this.sql.exec("SELECT 1 FROM friends WHERE id=?", id)].length > 0; }
  async friends() { return [...this.sql.exec("SELECT id,name,dh_pub,sign_pub,at,dh_sig FROM friends ORDER BY at")]; }
  /** 받은 것 넣기: 연결돼 있으면 바로 밀어 주고, 아니면 우편함에 */
  async deliver(m) {
    const live = this.ctx.getWebSockets();
    if (m.kind === "rtc") { for (const ws of live) ws.send(JSON.stringify(m)); return live.length > 0; }
    this.sql.exec("DELETE FROM inbox WHERE at < ?", Date.now() - 7 * 86400_000);
    const n = [...this.sql.exec("SELECT COUNT(*) c FROM inbox")][0].c;
    if (n > 500) this.sql.exec("DELETE FROM inbox WHERE n IN (SELECT n FROM inbox ORDER BY n LIMIT 100)");
    this.sql.exec("INSERT INTO inbox(m,at) VALUES(?,?)", JSON.stringify(m), Date.now());
    const last = [...this.sql.exec("SELECT n FROM inbox ORDER BY n DESC LIMIT 1")][0].n;
    for (const ws of live) ws.send(JSON.stringify({ ...m, n: last }));
    return live.length > 0;
  }
  async inbox() { return [...this.sql.exec("SELECT n,m FROM inbox ORDER BY n LIMIT 100")].map((r) => ({ ...JSON.parse(r.m), n: r.n })); }
  async ack(upto) { this.sql.exec("DELETE FROM inbox WHERE n <= ?", upto); }
  async fetch(req) {
    const pair = new WebSocketPair();
    this.ctx.acceptWebSocket(pair[1]);
    return new Response(null, { status: 101, webSocket: pair[0] });
  }
  /** 폰이 보낸 실시간 신호(영상전화 SDP·ICE): 친구에게만 전달 */
  async webSocketMessage(ws, data) {
    let m; try { m = JSON.parse(data); } catch { return; }
    if (m.type === "ping") { ws.send('{"type":"pong"}'); return; }
    if (m.type !== "rtc" || !ID_RE.test(m.to || "") || typeof m.box !== "string" || m.box.length > 60_000) return;
    if (!(await this.isFriend(m.to))) return;
    const me = this.get("profile")?.id;
    const ok = await this.env.USER.get(this.env.USER.idFromName("u:" + m.to)).deliver({ from: me, kind: "rtc", box: m.box, at: Date.now() });
    if (!ok) {
      // 상대가 연결돼 있지 않으면 '전화 왔음'을 우편함에 남긴다(앱을 열면 보임)
      if (m.ring) await this.env.USER.get(this.env.USER.idFromName("u:" + m.to)).deliver({ from: me, kind: "call_missed", box: "", at: Date.now() });
      ws.send(JSON.stringify({ type: "offline", to: m.to }));
    }
  }
  async webSocketClose(ws) { try { ws.close(); } catch {} }
}

/** 초대 코드 하나: 만든 사람 id, 24시간, 한 번 쓰면 끝 */
export class Invite extends DurableObject {
  async put(owner) { await this.ctx.storage.put("o", { owner, at: Date.now() }); }
  async take() {
    const o = await this.ctx.storage.get("o");
    if (!o || Date.now() - o.at > 86400_000) { await this.ctx.storage.deleteAll(); return null; }
    await this.ctx.storage.deleteAll(); return o.owner;
  }
}

/** 날짜(KST)별 개수만 세는 저장소 */
export class Stats extends DurableObject {
  constructor(ctx, env) { super(ctx, env); ctx.storage.sql.exec("CREATE TABLE IF NOT EXISTS c (day TEXT, k TEXT, n INTEGER, PRIMARY KEY (day, k))"); }
  inc(k) {
    const day = new Date(Date.now() + 9 * 3600e3).toISOString().slice(0, 10);
    this.ctx.storage.sql.exec("INSERT INTO c VALUES (?, ?, 1) ON CONFLICT(day, k) DO UPDATE SET n = n + 1", day, k);
  }
  all() {
    const since = new Date(Date.now() + 9 * 3600e3 - 60 * 86400e3).toISOString().slice(0, 10);
    return { rows: this.ctx.storage.sql.exec("SELECT day, k, n FROM c WHERE day >= ? ORDER BY day", since).toArray(),
      totals: this.ctx.storage.sql.exec("SELECT k, SUM(n) n FROM c GROUP BY k").toArray(), since };
  }
}
