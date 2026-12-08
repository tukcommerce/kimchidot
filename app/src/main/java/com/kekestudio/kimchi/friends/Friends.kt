package com.kekestudio.kimchi.friends

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tr
import android.content.Context
import android.util.Base64
import com.kekestudio.kimchi.SecureBox
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.PublicKey
import java.security.SecureRandom
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * 친구 김치 연결(중계: kimchi-relay Worker).
 * - 폰마다 서명 키·암호 키(EC P-256)를 만들어 금고(SecureBox)에 보관. 아이디는 서명 공개키에서 나온다.
 * - 친구에게 보내는 모든 내용은 ECDH 공유 키 + AES-GCM 으로 암호화 → 중계 서버는 내용을 못 읽는다.
 */
object Friends {
    /** [VVF 포크] 중계 서버 주소는 Hosts.RELAY(local.properties 의 wms.relayUrl, 기본 빈칸 → 친구·PC 기능 꺼짐). 로컬 시험은 wms.relayUrl=http://<PC IP>:8799 */
    val BASE: String get() = com.kekestudio.kimchi.Hosts.RELAY
    private val http = OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(30, TimeUnit.SECONDS).build()
    private val JSON = "application/json".toMediaType()
    private fun sp(ctx: Context) = ctx.getSharedPreferences("kimchi_prefs", Context.MODE_PRIVATE)
    private fun b64(b: ByteArray) = Base64.encodeToString(b, Base64.NO_WRAP)
    private fun unb64(s: String) = Base64.decode(s, Base64.DEFAULT)

    data class Friend(val id: String, val name: String, val dhPub: String, val signPub: String, val nick: String = "", val dhSig: String = "") {
        val label get() = nick.ifBlank { name.ifBlank { id.take(6) } }
    }

    // ---------- 내 열쇠 ----------
    private class Keys(val signPriv: PrivateKey, val signPub: String, val dhPriv: PrivateKey, val dhPub: String)
    @Volatile private var cached: Keys? = null

    private fun keys(ctx: Context): Keys {
        cached?.let { return it }
        synchronized(this) {
            cached?.let { return it }
            val kf = KeyFactory.getInstance("EC")
            var sp = SecureBox.get(ctx, "friend_sign_priv"); var dp = SecureBox.get(ctx, "friend_dh_priv")
            if (sp.isEmpty() || dp.isEmpty()) {
                val g = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }
                val s = g.generateKeyPair(); val d = g.generateKeyPair()
                SecureBox.put(ctx, "friend_sign_priv", b64(s.private.encoded)); SecureBox.put(ctx, "friend_sign_pub", b64(s.public.encoded))
                SecureBox.put(ctx, "friend_dh_priv", b64(d.private.encoded)); SecureBox.put(ctx, "friend_dh_pub", b64(d.public.encoded))
                sp = SecureBox.get(ctx, "friend_sign_priv"); dp = SecureBox.get(ctx, "friend_dh_priv")
            }
            val k = Keys(kf.generatePrivate(PKCS8EncodedKeySpec(unb64(sp))), SecureBox.get(ctx, "friend_sign_pub"),
                kf.generatePrivate(PKCS8EncodedKeySpec(unb64(dp))), SecureBox.get(ctx, "friend_dh_pub"))
            cached = k; return k
        }
    }

    // ---------- 받는 열쇠 묶음(매일 새로, 8일 지난 건 지움) ----------
    private class Dh(val pub: String, val priv: PrivateKey, val at: Long)
    private fun ring(ctx: Context): List<Dh> {
        val kf = KeyFactory.getInstance("EC")
        val a = runCatching { JSONArray(SecureBox.get(ctx, "friend_dh_ring")) }.getOrNull()
        if (a == null || a.length() == 0) {
            // 예전 고정 열쇠를 첫 열쇠로
            val k = keys(ctx); return listOf(Dh(k.dhPub, k.dhPriv, 0L))
        }
        return (0 until a.length()).map { val o = a.getJSONObject(it); Dh(o.getString("pub"), kf.generatePrivate(PKCS8EncodedKeySpec(unb64(o.getString("priv")))), o.optLong("at")) }
    }
    private fun saveRing(ctx: Context, l: List<Dh>) = SecureBox.put(ctx, "friend_dh_ring", JSONArray(l.map {
        JSONObject().put("pub", it.pub).put("priv", b64(it.priv.encoded)).put("at", it.at) }).toString())
    private fun kid(pub: String) = MessageDigest.getInstance("SHA-256").digest(unb64(pub)).take(4).joinToString("") { "%02x".format(it) }
    private fun signText(ctx: Context, text: String): String =
        b64(Signature.getInstance("SHA256withECDSA").apply { initSign(keys(ctx).signPriv); update(text.toByteArray()) }.sign())
    internal fun verifyText(signPub: String, text: String, sig: String): Boolean = runCatching {
        val pub = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(unb64(signPub)))
        Signature.getInstance("SHA256withECDSA").apply { initVerify(pub); update(text.toByteArray()) }.verify(unb64(sig))
    }.getOrDefault(false)

    /** 하루 지났으면 새 받는 열쇠를 만들어 서버에 올린다(서명 포함). 8일 지난 열쇠는 지운다 */
    @Synchronized fun rotateIfDue(ctx: Context) {
        if (myId(ctx).isEmpty()) return
        val now = System.currentTimeMillis()
        if (now - sp(ctx).getLong("dh_check", 0) < 3_600_000) return
        sp(ctx).edit().putLong("dh_check", now).apply()
        val r = ring(ctx)
        if (r.isNotEmpty() && now - r.maxOf { it.at } < 86_400_000) return
        val kp = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
        val pub = b64(kp.public.encoded)
        runCatching { call(ctx, "POST", "/v1/prekey", JSONObject().put("dh_pub", pub).put("dh_sig", signText(ctx, "kimchi-dh\n$pub"))) }.onFailure { return }
        // 예전 고정 열쇠(at=0)는 처음 바꾼 때부터 8일 더 둔다
        val keep = (r.map { if (it.at == 0L) Dh(it.pub, it.priv, now) else it } + Dh(pub, kp.private, now)).filter { now - it.at < 8 * 86_400_000L }
        saveRing(ctx, keep.sortedBy { it.at }.takeLast(10))
    }

    /** 시험용: 지금 받는 열쇠(가장 새 것)·서명 공개키 */
    internal fun myKeysForTest(ctx: Context): Pair<String, String> = ring(ctx).maxBy { it.at }.pub to keys(ctx).signPub
    internal fun signForTest(ctx: Context, text: String) = signText(ctx, text)

    fun myId(ctx: Context): String = sp(ctx).getString("friend_id", "").orEmpty()
    fun myName(ctx: Context): String = sp(ctx).getString("user_name", "").orEmpty()

    // ---------- 서버 부르기(서명) ----------
    private fun sign(ctx: Context, method: String, path: String, ts: String, body: String): String {
        val h = MessageDigest.getInstance("SHA-256").digest(body.toByteArray()).joinToString("") { "%02x".format(it) }
        val s = Signature.getInstance("SHA256withECDSA").apply { initSign(keys(ctx).signPriv); update("$method\n$path\n$ts\n$h".toByteArray()) }
        return b64(s.sign())
    }

    internal fun call(ctx: Context, method: String, path: String, body: JSONObject? = null): JSONObject {
        if (BASE.isEmpty()) error(com.kekestudio.kimchi.Hosts.OFF)
        val raw = body?.toString() ?: ""
        val ts = System.currentTimeMillis().toString()
        val rb = Request.Builder().url(BASE + path)
            .header("x-kimchi-ts", ts).header("x-kimchi-sig", sign(ctx, method, path, ts, raw))
        myId(ctx).takeIf { it.isNotEmpty() }?.let { rb.header("x-kimchi-id", it) }
        if (method == "GET") rb.get() else rb.method(method, raw.toRequestBody(JSON))
        http.newCall(rb.build()).execute().use { r ->
            val s = r.body?.string().orEmpty()
            val o = runCatching { JSONObject(s) }.getOrDefault(JSONObject().put("error", s.take(120)))
            if (!r.isSuccessful) error(o.optString("error", ctx.tr(R.string.f_err_relay, r.code)))
            return o
        }
    }

    /** 처음 한 번: 중계 서버에 내 공개키 등록 → 내 아이디 */
    fun ensureRegistered(ctx: Context): String {
        myId(ctx).takeIf { it.isNotEmpty() }?.let { return it }
        val k = keys(ctx)
        val o = call(ctx, "POST", "/v1/register", JSONObject().put("sign_pub", k.signPub).put("dh_pub", k.dhPub).put("name", myName(ctx)))
        val id = o.getString("id"); sp(ctx).edit().putString("friend_id", id).apply(); return id
    }

    fun invite(ctx: Context): Pair<String, String> {
        ensureRegistered(ctx)
        val o = call(ctx, "POST", "/v1/invite", JSONObject())
        return o.getString("code") to o.optString("link")
    }

    fun accept(ctx: Context, code: String): Friend {
        ensureRegistered(ctx)
        val f = call(ctx, "POST", "/v1/invite/accept", JSONObject().put("code", code.trim())).getJSONObject("friend")
        val fr = Friend(f.getString("id"), f.optString("name"), f.getString("dh_pub"), f.getString("sign_pub"), dhSig = f.optString("dh_sig"))
        saveFriend(ctx, fr); return fr
    }

    /**
     * 중계 서버가 알려 준 친구 열쇠를 받아들여도 되는가.
     *  - 아이디는 서명 열쇠에서 나온 값이어야 한다(서버가 서명 열쇠를 바꿔 끼우지 못하게).
     *  - 이미 아는 친구면 서명 열쇠가 그대로여야 한다.
     *  - 받는 열쇠(dh)에 서명이 붙어 있으면 그 서명이 맞아야 하고, 서명이 없으면 아는 친구의 받는 열쇠를 바꾸지 못한다.
     */
    internal fun trustKeys(f: Friend, old: Friend?): Boolean = runCatching {
        if (com.kekestudio.kimchi.pc.PcLink.idOf(f.signPub) != f.id) return false
        if (old != null && old.signPub != f.signPub) return false
        if (f.dhSig.isNotEmpty()) verifyText(f.signPub, "kimchi-dh\n${f.dhPub}", f.dhSig)
        else old == null || old.dhPub == f.dhPub
    }.getOrDefault(false)

    /** 서버의 친구 목록과 맞추기 */
    fun sync(ctx: Context): List<Friend> {
        if (myId(ctx).isEmpty()) return list(ctx)
        val a = call(ctx, "GET", "/v1/friends").optJSONArray("friends") ?: JSONArray()
        val old = list(ctx).associateBy { it.id }
        val out = (0 until a.length()).mapNotNull { i -> val o = a.getJSONObject(i)
            val f = Friend(o.getString("id"), o.optString("name"), o.getString("dh_pub"), o.getString("sign_pub"), old[o.getString("id")]?.nick.orEmpty(), o.optString("dh_sig"))
            // 서버가 준 열쇠를 그대로 덮어쓰지 않는다(2026-11-27 보안 점검 D3): 확인에 실패하면 알고 있던 열쇠를 그대로 쓴다(처음 보는 친구면 넣지 않는다)
            if (trustKeys(f, old[f.id])) f else old[f.id]?.copy(name = f.name.ifBlank { old[f.id]!!.name }) }
            .also { if (com.kekestudio.kimchi.BuildConfig.DEBUG) android.util.Log.i("KB", "friends sync: server ${a.length()} trusted ${it.size}") }
            .filterNot { com.kekestudio.kimchi.pc.PcLink.isPc(ctx, it.id) }   // 짝지은 내 PC 는 친구 목록에 넣지 않는다
        store(ctx, out); return out
    }

    fun remove(ctx: Context, id: String) {
        runCatching { call(ctx, "POST", "/v1/friend/remove", JSONObject().put("id", id)) }
        store(ctx, list(ctx).filter { it.id != id })
    }

    fun list(ctx: Context): List<Friend> {
        val a = runCatching { JSONArray(sp(ctx).getString("friends", "[]")) }.getOrDefault(JSONArray())
        return (0 until a.length()).map { val o = a.getJSONObject(it); Friend(o.getString("id"), o.optString("name"), o.getString("dh"), o.getString("sp"), o.optString("nick"), o.optString("ds")) }
    }
    private fun store(ctx: Context, l: List<Friend>) = sp(ctx).edit().putString("friends", JSONArray(l.map {
        JSONObject().put("id", it.id).put("name", it.name).put("dh", it.dhPub).put("sp", it.signPub).put("nick", it.nick).put("ds", it.dhSig) }).toString()).apply()
    private fun saveFriend(ctx: Context, f: Friend) = store(ctx, list(ctx).filter { it.id != f.id } + f)
    fun setNick(ctx: Context, id: String, nick: String) = store(ctx, list(ctx).map { if (it.id == id) it.copy(nick = nick) else it })

    /** 이름·별명으로 친구 찾기 */
    fun find(ctx: Context, who: String): Friend? {
        val w = who.trim().removeSuffix("님").removeSuffix("이").trim()
        val l = list(ctx)
        return l.firstOrNull { it.id == w } ?: l.firstOrNull { it.label == w || it.name == w || it.nick == w }
            ?: l.firstOrNull { it.label.contains(w) || w.contains(it.label) }
    }

    // ---------- 암호화 ----------
    private fun hkdf(ikm: ByteArray, salt: ByteArray, info: String): ByteArray {
        val mac = javax.crypto.Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(salt, "HmacSHA256")); val prk = mac.doFinal(ikm)
        mac.init(SecretKeySpec(prk, "HmacSHA256")); return mac.doFinal(info.toByteArray() + byteArrayOf(1))
    }

    /**
     * v2 봉인: 메시지마다 새 임시 열쇠(ECDH) + HKDF + AES-GCM, 보낸 사람 서명.
     * 받는 쪽 열쇠는 매일 바뀌고 지난 열쇠는 8일 뒤 지워져, 폰이 털려도 오래된 대화는 풀 수 없다.
     */
    fun seal(ctx: Context, f: Friend, plain: String): String {
        if (f.dhSig.isNotEmpty() && !verifyText(f.signPub, "kimchi-dh\n${f.dhPub}", f.dhSig)) error(ctx.tr(R.string.f_err_sig))
        val eph = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
        val pub: PublicKey = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(unb64(f.dhPub)))
        val shared = KeyAgreement.getInstance("ECDH").apply { init(eph.private); doPhase(pub, true) }.generateSecret()
        val ephB = b64(eph.public.encoded)
        val head = "v2.$ephB.${kid(f.dhPub)}"
        val key = SecretKeySpec(hkdf(shared, eph.public.encoded, "kimchi-v2"), "AES")
        val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv)); updateAAD(head.toByteArray()) }
        val body = "$head.${b64(iv)}.${b64(c.doFinal(plain.toByteArray()))}"
        return "$body.${signText(ctx, body)}"
    }

    fun open(ctx: Context, f: Friend, box: String): String? = runCatching {
        if (box.startsWith("v2.")) {
            val parts = box.split(".")
            if (parts.size != 6) return null
            val ephB = parts[1]; val k = parts[2]; val ivB = parts[3]; val ctB = parts[4]; val sig = parts[5]
            val body = box.substringBeforeLast(".")
            if (!verifyText(f.signPub, body, sig)) return null   // 친구가 서명한 게 아니면 버린다
            val mine = ring(ctx).firstOrNull { kid(it.pub) == k } ?: return null
            val ephPub = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(unb64(ephB)))
            val shared = KeyAgreement.getInstance("ECDH").apply { init(mine.priv); doPhase(ephPub, true) }.generateSecret()
            val key = SecretKeySpec(hkdf(shared, unb64(ephB), "kimchi-v2"), "AES")
            val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, unb64(ivB))); updateAAD("v2.$ephB.$k".toByteArray()) }
            String(c.doFinal(unb64(ctB)))
        } else {
            // 예전(v1) 방식
            val (iv, ct) = box.split(".", limit = 2)
            val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, sharedV1(ctx, f.dhPub), GCMParameterSpec(128, unb64(iv))) }
            String(c.doFinal(unb64(ct)))
        }
    }.getOrNull()
    private fun sharedV1(ctx: Context, dhPub: String): SecretKeySpec {
        val pub: PublicKey = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(unb64(dhPub)))
        val ka = KeyAgreement.getInstance("ECDH").apply { init(keys(ctx).dhPriv); doPhase(pub, true) }
        return SecretKeySpec(ka.generateSecret(), "AES")
    }

    /** 친구에게 암호 메시지(JSON) 보내기 */
    fun send(ctx: Context, f: Friend, kind: String, payload: JSONObject): Boolean =
        call(ctx, "POST", "/v1/send", JSONObject().put("to", f.id).put("kind", kind).put("box", seal(ctx, f, payload.toString()))).optBoolean("ok")

    /** 받은 우편함: 풀어서 돌려주고 서버에서 지운다 */
    fun fetch(ctx: Context): List<Pair<Friend?, JSONObject>> {
        if (myId(ctx).isEmpty()) return emptyList()
        val a = call(ctx, "GET", "/v1/inbox").optJSONArray("messages") ?: return emptyList()
        if (a.length() == 0) return emptyList()
        var maxN = 0L; val out = ArrayList<Pair<Friend?, JSONObject>>()
        var friends = list(ctx)
        for (i in 0 until a.length()) {
            val m = a.getJSONObject(i); maxN = maxOf(maxN, m.optLong("n"))
            val kind = m.optString("kind")
            // 짝지은 내 PC 가 보낸 것은 PC 연결이 따로 처리한다(친구가 보낸 pc_msg 는 아래에서 그냥 버려진다)
            if (com.kekestudio.kimchi.pc.PcLink.isPc(ctx, m.optString("from"))) { runCatching { com.kekestudio.kimchi.pc.PcLink.onRelay(ctx, m) }; continue }
            if (kind == "friend_added") { friends = sync(ctx); out.add(friends.firstOrNull { it.id == m.optString("from") } to JSONObject().put("kind", kind).put("name", m.optString("name"))); continue }
            val f = friends.firstOrNull { it.id == m.optString("from") } ?: sync(ctx).also { friends = it }.firstOrNull { it.id == m.optString("from") } ?: continue
            if (kind == "call_missed") { out.add(f to JSONObject().put("kind", kind)); continue }
            val plain = open(ctx, f, m.optString("box")) ?: continue
            out.add(f to runCatching { JSONObject(plain) }.getOrDefault(JSONObject().put("text", plain)).put("kind", kind).put("at", m.optLong("at")))
        }
        call(ctx, "POST", "/v1/ack", JSONObject().put("upto", maxN))
        return out
    }

    fun iceServers(ctx: Context): JSONArray = runCatching { call(ctx, "GET", "/v1/turn").optJSONArray("iceServers") }.getOrNull()
        ?: JSONArray().put(JSONObject().put("urls", JSONArray().put("stun:stun.cloudflare.com:3478")))

    /** WebSocket 연결용 서명된 주소 */
    fun wsRequest(ctx: Context): Request {
        val ts = System.currentTimeMillis().toString()
        return Request.Builder().url(BASE.replace("https://", "wss://").replace("http://", "ws://") + "/v1/ws") // 로컬 시험(http 중계)도 되게 ws:// 지원
            .header("x-kimchi-id", myId(ctx)).header("x-kimchi-ts", ts).header("x-kimchi-sig", sign(ctx, "GET", "/v1/ws", ts, "")).build()
    }
    val wsClient: OkHttpClient by lazy { http.newBuilder().readTimeout(0, TimeUnit.MILLISECONDS).pingInterval(25, TimeUnit.SECONDS).build() }
}
