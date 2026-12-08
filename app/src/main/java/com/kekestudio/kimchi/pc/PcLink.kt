package com.kekestudio.kimchi.pc

import android.content.Context
import android.net.Uri
import com.kekestudio.kimchi.Actions
import com.kekestudio.kimchi.Agent
import com.kekestudio.kimchi.Msg
import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.Schedules
import com.kekestudio.kimchi.Store
import com.kekestudio.kimchi.friends.FriendHub
import com.kekestudio.kimchi.friends.Friends
import com.kekestudio.kimchi.friends.RtcSignal
import com.kekestudio.kimchi.tr
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/**
 * PC 웹 화면(gimchi.app/pc)과 짝짓기. PC 브라우저를 친구 중계(kimchi-relay)에 "내 PC"로 붙여 쓴다.
 * - PC 는 말 걸고 결과 보는 창만 맡는다. 일(로그인·문자·브라우저·AI 키)은 전부 이 폰에서 한다.
 * - 내용은 폰과 PC 브라우저 사이에서만 풀린다(친구 채팅과 같은 봉인). 서버는 암호문만 잠깐 넘긴다.
 * - 문자·전화·결제 같은 확정은 PC 에서 누를 수 없다. 카드는 "폰에서 확인"으로만 보이고 폰에서 눌러야 나간다.
 * - PC 는 친구 목록에 나오지 않고(따로 보관), PC 가 아닌 친구가 보낸 pc_msg 는 버린다.
 */
object PcLink {
    data class Pc(val id: String, val name: String, val dhPub: String, val signPub: String, val dhSig: String, val at: Long) {
        fun friend() = Friends.Friend(id, name, dhPub, signPub, dhSig = dhSig)
    }
    private class Req(val pc: String, val rid: String, val text: String, @Volatile var agent: Agent? = null, @Volatile var lastStep: Long = 0)

    private fun sp(ctx: Context) = ctx.getSharedPreferences("kimchi_prefs", Context.MODE_PRIVATE)
    private val io = Executors.newSingleThreadExecutor()     // PC 로 보내는 순서 지키기
    private val work = Executors.newCachedThreadPool()
    private val expect = ArrayList<Req>()                    // 화면에 넘겼고 아직 시작 안 된 부탁
    private val running = ConcurrentHashMap<Long, Req>()     // 화면에서 도는 부탁(부탁 시각 → )
    private val byRid = ConcurrentHashMap<String, Req>()
    private val seen = java.util.Collections.synchronizedSet(LinkedHashSet<String>())

    /** 대화 화면이 살아 있으면 거기서 평소처럼 실행한다(폰에도 같은 대화·카드가 보이고, 확정은 폰에서 누른다) */
    @Volatile var runner: ((String) -> Unit)? = null
    /** PC 목록이 바뀌면 열려 있는 화면이 다시 그린다 */
    @Volatile var onChange: (() -> Unit)? = null

    // ---------- 짝지은 PC 목록 ----------
    fun list(ctx: Context): List<Pc> {
        val a = runCatching { JSONArray(sp(ctx).getString("pc_links", "[]")) }.getOrDefault(JSONArray())
        return (0 until a.length()).map { val o = a.getJSONObject(it); Pc(o.getString("id"), o.optString("name"), o.getString("dh"), o.getString("sp"), o.optString("ds"), o.optLong("at")) }
    }
    private fun store(ctx: Context, l: List<Pc>) {
        sp(ctx).edit().putString("pc_links", JSONArray(l.map {
            JSONObject().put("id", it.id).put("name", it.name).put("dh", it.dhPub).put("sp", it.signPub).put("ds", it.dhSig).put("at", it.at) }).toString()).apply()
        onChange?.invoke()
    }
    fun isPc(ctx: Context, id: String) = id.isNotEmpty() && list(ctx).any { it.id == id }

    /** QR 글 → (초대 코드, PC 아이디). 주소(https://<Hosts.SITE 호스트>/pc/?c=…&p=…)와 앱 링크(kimchidot://pc?…) 둘 다. [VVF 포크] 홈페이지 주소가 비었으면 앱 링크만 */
    fun parse(raw: String): Pair<String, String>? {
        val u = runCatching { Uri.parse(raw.trim()) }.getOrNull() ?: return null
        val siteHost = com.kekestudio.kimchi.Hosts.host(com.kekestudio.kimchi.Hosts.SITE)
        val ok = (u.scheme == "https" && siteHost.isNotEmpty() && u.host == siteHost && u.path.orEmpty().trimEnd('/') == "/pc") || (u.scheme == "kimchidot" && u.host == "pc")
        if (!ok) return null
        val c = u.getQueryParameter("c").orEmpty().uppercase().filter { it.isLetterOrDigit() }
        val p = u.getQueryParameter("p").orEmpty()
        return if (c.length == 8 && Regex("^[a-z2-7]{16}$").matches(p)) c to p else null
    }

    /** 중계 서버와 같은 아이디 계산: 서명 공개키 SHA-256 앞 10바이트를 base32(소문자) */
    internal fun idOf(signPub: String): String {
        val h = MessageDigest.getInstance("SHA-256").digest(android.util.Base64.decode(signPub, android.util.Base64.DEFAULT)).copyOf(10)
        val a = "abcdefghijklmnopqrstuvwxyz234567"; var bits = 0; var v = 0; val out = StringBuilder()
        for (b in h) { v = ((v shl 8) or (b.toInt() and 0xff)) and 0xffff; bits += 8; while (bits >= 5) { out.append(a[(v ushr (bits - 5)) and 31]); bits -= 5 } }
        return out.toString()
    }

    /** PC 화면과 폰에 같은 숫자가 보이면 중간에 낀 사람이 없다 */
    fun safetyCode(ctx: Context, pcId: String): String {
        val h = MessageDigest.getInstance("SHA-256").digest("$pcId\n${Friends.myId(ctx)}".toByteArray())
        return "%04d".format((((h[0].toInt() and 0xff) shl 16) or ((h[1].toInt() and 0xff) shl 8) or (h[2].toInt() and 0xff)) % 10000)
    }

    /** QR 을 찍고 사용자가 "연결"을 누른 뒤. 네트워크를 쓰니 메인 스레드에서 부르지 말 것 */
    fun link(ctx: Context, code: String, pcId: String): Pc {
        Friends.ensureRegistered(ctx)
        val f = Friends.call(ctx, "POST", "/v1/invite/accept", JSONObject().put("code", code)).getJSONObject("friend")
        val pc = Pc(f.getString("id"), f.optString("name").ifBlank { "PC" }, f.getString("dh_pub"), f.getString("sign_pub"), f.optString("dh_sig"), System.currentTimeMillis())
        // QR 에 적힌 PC 가 맞는지, 열쇠가 그 PC 것인지 확인(중계 서버가 바꿔치지 못하게)
        val good = pc.id == pcId && idOf(pc.signPub) == pc.id && pc.dhSig.isNotEmpty() && Friends.verifyText(pc.signPub, "kimchi-dh\n${pc.dhPub}", pc.dhSig)
        if (!good) { runCatching { Friends.call(ctx, "POST", "/v1/friend/remove", JSONObject().put("id", pc.id)) }; error(ctx.tr(R.string.pc_err_key)) }
        store(ctx, list(ctx).filter { it.id != pc.id } + pc)
        runCatching { Friends.sync(ctx) }           // 친구 목록에는 넣지 않는다
        FriendHub.schedule(ctx); RtcSignal.keepOpen(ctx, true)
        send(ctx, pc, JSONObject().put("t", "state").put("name", phoneName(ctx)))
        return pc
    }

    fun unlink(ctx: Context, id: String) {
        val pc = list(ctx).firstOrNull { it.id == id } ?: return
        runCatching { Friends.call(ctx, "POST", "/v1/send", JSONObject().put("to", pc.id).put("kind", "pc_msg")
            .put("box", Friends.seal(ctx, pc.friend(), JSONObject().put("t", "bye").toString()))) }
        runCatching { Friends.call(ctx, "POST", "/v1/friend/remove", JSONObject().put("id", id)) }
        PcComms.forget(ctx, id)
        store(ctx, list(ctx).filter { it.id != id })
    }

    private fun phoneName(ctx: Context) = Friends.myName(ctx).ifBlank { android.os.Build.MODEL.orEmpty() }.take(30)

    // ---------- PC 로 보내기 ----------
    private fun send(ctx: Context, pc: Pc, o: JSONObject) {
        val app = ctx.applicationContext
        io.execute { runCatching {
            Friends.call(app, "POST", "/v1/send", JSONObject().put("to", pc.id).put("kind", "pc_msg").put("box", Friends.seal(app, pc.friend(), o.toString())))
        }.onFailure { e ->
            // 서버에서 짝이 풀렸으면(PC 쪽에서 끊음) 폰 목록에서도 지운다
            if (e.message.orEmpty().contains("친구가 아니")) store(app, list(app).filter { it.id != pc.id })
        } }
    }
    private fun ev(ctx: Context, r: Req, t: String, fill: JSONObject.() -> Unit = {}) {
        val pc = list(ctx).firstOrNull { it.id == r.pc } ?: return
        send(ctx, pc, JSONObject().put("t", t).put("rid", r.rid).apply(fill))
    }

    /** PC 가 그대로 그리는 카드(목록·보고서·고르기). 그 밖의 카드는 폰에서 눌러야 하는 것으로 보낸다 */
    private val SHOW = setOf("products", "places", "links", "mails", "videos", "movies", "reviews", "deliveries", "files", "report", "info", "choices", "map", "route", "plane", "idol", "contact", "ledger")
    internal fun forPc(ctx: Context, cards: JSONArray): JSONArray {
        val out = JSONArray()
        for (i in 0 until minOf(cards.length(), 12)) {
            val c = runCatching { JSONObject(cards.getJSONObject(i).toString()) }.getOrNull() ?: continue
            val type = c.optString("type")
            if (c.optString("title").isBlank()) runCatching { Actions.title(c, ctx) }.getOrNull()?.takeIf { it.isNotBlank() && it != type }?.let { c.put("_title", it) }
            if (type !in SHOW || c.optBoolean("confirm")) {
                c.put("_phone", true)
                if (!c.has("_title")) c.put("_title", c.optString("title").ifBlank { type })
                runCatching { Actions.detail(c, ctx) }.getOrNull()?.takeIf { it.isNotBlank() }?.let { c.put("_detail", it.take(600)) }
            }
            out.put(c)
        }
        // 너무 크면(사진이 통째로 든 카드 등) 카드 없이 글만 보낸다
        return if (out.toString().length > 600_000) JSONArray() else out
    }

    // ---------- 받기(Friends.fetch 가 PC 가 보낸 것만 넘긴다) ----------
    fun onRelay(ctx: Context, m: JSONObject) {
        if (m.optString("kind") != "pc_msg") return
        val app = ctx.applicationContext
        val pc = list(app).firstOrNull { it.id == m.optString("from") } ?: return
        val p = runCatching { JSONObject(Friends.open(app, pc.friend(), m.optString("box")) ?: return) }.getOrNull() ?: return
        when (p.optString("t")) {
            "hello" -> send(app, pc, JSONObject().put("t", "state").put("name", phoneName(app)))
            "bye" -> { PcComms.forget(app, pc.id); store(app, list(app).filter { it.id != pc.id }) }
            "stop" -> byRid[p.optString("rid")]?.agent?.cancel = true
            // PC 화면이 폰과 비슷하게 보이도록 자료를 달라고 한 것(보기용): 대화 기록·해줘 목록·예약 작업·예약 장부
            "get" -> {
                val what = p.optString("what"); val rid = p.optString("rid")
                work.execute {
                    val d = runCatching { PcData.build(app, what, p.optString("lang")) }.getOrElse { JSONObject().put("fail", true) }
                    send(app, pc, d.put("t", "data").put("what", what).put("rid", rid))
                }
            }
            // 전화·문자를 PC 에서 다루기(그 PC 를 폰에서 허용했을 때만 문자를 주고, 바로 보낸다). op: list · thread · request · sms · call · aicall · dial
            "comms" -> {
                val rid = p.optString("rid"); val op = p.optString("op")
                work.execute {
                    if (op == "request") runCatching { PcComms.requestAllow(app, pc.id, pc.name) }
                    val act = if (op in setOf("sms", "call", "aicall", "dial")) runCatching {
                        PcComms.act(app, pc.id, pc.name, op, p.optString("to").take(40), p.optString("who").take(60), p.optString("text").take(2000)) }.getOrNull() else null
                    if (op == "sms") runCatching { Thread.sleep(900) }   // 보낸 글이 문자함에 들어간 뒤 목록을 읽게
                    val d = runCatching { PcComms.data(app, pc.id, p.optString("thread").take(40)) }.getOrElse { JSONObject().put("fail", true) }
                    act?.let { d.put("act", it) }
                    send(app, pc, d.put("t", "data").put("what", "comms").put("rid", rid))
                }
            }
            // 김치총무를 PC 에서 조작(내 상태·메모·할 일 끝내기·그만). 끝나면 새 자료를 돌려준다
            "cm" -> {
                val rid = p.optString("rid")
                work.execute {
                    runCatching { com.kekestudio.kimchi.Chongmu.pcDo(app, p.optString("op"), p.optString("text").take(300), p.optString("id").take(40)) }
                    val d = runCatching { PcData.build(app, "chongmu", p.optString("lang")) }.getOrElse { JSONObject().put("fail", true) }
                    send(app, pc, d.put("t", "data").put("what", "chongmu").put("rid", rid))
                }
            }
            // PC 에서 붙인 사진·파일: 부탁(ask)보다 먼저 온다
            "file" -> {
                val ok = PcData.receive(app, p.optString("rid"), p.optString("name"), p.optString("mime"), p.optString("b64"))
                if (!ok) send(app, pc, JSONObject().put("t", "fileerr").put("rid", p.optString("rid")).put("name", p.optString("name").take(80)))
            }
            "ask" -> {
                val rid = p.optString("rid"); val text = p.optString("text").trim().take(4000)
                if (rid.isEmpty() || text.isEmpty() || !seen.add(rid)) return
                synchronized(seen) { while (seen.size > 200) seen.remove(seen.first()) }
                val r = Req(pc.id, rid, text)
                // 오래 묵은 부탁은 실행하지 않는다(폰이 한참 뒤에 켜졌을 때 엉뚱한 때에 일하지 않게)
                if (System.currentTimeMillis() - p.optLong("at") > 10 * 60_000L) { ev(app, r, "err") { put("text", app.tr(R.string.pc_err_old)) }; return }
                byRid[rid] = r
                PcData.attach(app, rid)   // PC 에서 붙인 사진·파일이 있으면 이번 부탁의 첨부로
                ev(app, r, "ack")
                start(app, r)
            }
        }
    }

    private fun start(ctx: Context, r: Req) {
        val run = runner
        if (run == null) { work.execute { headless(ctx, r) }; return }
        synchronized(expect) { expect.add(r) }
        run(r.text)
        // 화면이 시작하지 못했으면(대기 중·설정 단계 등) 알려 준다
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
            val left = synchronized(expect) { expect.remove(r) }
            if (left) { byRid.remove(r.rid); ev(ctx, r, "err") { put("text", ctx.tr(R.string.pc_err_start)) } }
        }, 6000)
    }

    /** 대화 화면이 이 글로 부탁을 시작할 때 부른다. PC 가 보낸 것이면 진행·카드를 PC 로도 보낸다 */
    fun claim(ctx: Context, text: String, ts: Long, agent: Agent) {
        val r = synchronized(expect) { expect.firstOrNull { it.text == text }?.also { expect.remove(it) } } ?: return
        hook(ctx.applicationContext, r, agent); running[ts] = r
    }
    fun step(ctx: Context, ts: Long, step: String) { running[ts]?.let { step(ctx.applicationContext, it, step) } }
    fun finish(ctx: Context, ts: Long, say: String, cards: JSONArray) { running.remove(ts)?.let { done(ctx.applicationContext, it, say, cards) } }

    private fun hook(ctx: Context, r: Req, agent: Agent) {
        r.agent = agent
        val prev = agent.onCards
        agent.onCards = { c -> prev?.invoke(c); runCatching { ev(ctx, r, "cards") { put("cards", forPc(ctx, c)) } } }
    }
    private fun step(ctx: Context, r: Req, step: String) {
        val now = System.currentTimeMillis()
        if (now - r.lastStep < 700) return   // 너무 잦으면 건너뛴다
        r.lastStep = now
        ev(ctx, r, "step") { put("text", step.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty().trim().take(200)) }
    }
    private fun done(ctx: Context, r: Req, say: String, cards: JSONArray) {
        byRid.remove(r.rid)
        ev(ctx, r, "done") { put("say", say.take(20_000)).put("cards", forPc(ctx, cards)) }
    }

    /** 대화 화면이 없을 때: 숨은 브라우저로 실행하고 폰 대화에도 남긴다 */
    private fun headless(ctx: Context, r: Req) {
        runCatching {
            Schedules.ensureBrowser(ctx)
            val store = Store(ctx)
            val ask = Msg("user", r.text)
            val agent = Agent(ctx, store); hook(ctx, r, agent)
            val reply = agent.run(store.messages().takeLast(12) + ask) { s -> step(ctx, r, s) }
            val msgs = store.messages(); msgs.add(ask)
            msgs.add(Msg("assistant", reply.say, reply.actions, steps = reply.steps.joinToString("\n").let { if (it.isEmpty()) "" else "$it\n\n" }, requestTime = ask.ts))
            store.saveMessages(msgs)
            done(ctx, r, reply.say, reply.actions)
        }.onFailure { byRid.remove(r.rid); ev(ctx, r, "err") { put("text", ctx.tr(R.string.pc_err_run)) } }
    }
}
