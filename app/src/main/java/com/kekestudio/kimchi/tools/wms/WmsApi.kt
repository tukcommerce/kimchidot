package com.kekestudio.kimchi.tools.wms

import android.content.Context
import com.kekestudio.kimchi.Prefs.clearWms
import com.kekestudio.kimchi.Prefs.wmsAccessToken
import com.kekestudio.kimchi.Prefs.wmsExpiresAt
import com.kekestudio.kimchi.Prefs.wmsRefreshToken
import com.kekestudio.kimchi.Prefs.wmsUrl
import com.kekestudio.kimchi.Prefs.wmsUserJson
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * [VVF 포크] 창고 WMS(visionventory-wms)의 에이전트 API `/api/agent/…` 클라이언트.
 * 앱은 Supabase 에 직접 붙지 않고 이 API 만 부른다(설계안 A안, docs/vvf-wms-agent-design.md).
 * 서버 주소·계정은 설정 > WMS 연결(WmsLoginActivity)에서 넣고, 토큰은 금고(SecureBox)에 둔다.
 * 응답 봉투는 `{ ok:true, data } | { ok:false, error }` (docs/phase1-server-brief.md).
 */
object WmsApi {
    private val http by lazy { OkHttpClient.Builder().callTimeout(20, TimeUnit.SECONDS).build() }
    private val JSON = "application/json; charset=utf-8".toMediaType()
    private const val MAX = 8000
    /** 토큰 만료 1분 전부터는 먼저 갈아 끼운다 */
    private const val REFRESH_MARGIN_MS = 60_000L

    const val NOT_CONNECTED = "WMS 서버에 연결되어 있지 않음 → 사용자에게 설정 > WMS 연결 에서 서버 주소와 계정으로 로그인하라고 한 줄로 안내할 것"
    const val EXPIRED = "WMS 로그인이 만료됨 → 사용자에게 설정 > WMS 연결 에서 다시 로그인하라고 한 줄로 안내할 것"

    /** 사용자가 적은 서버 주소 정리: 앞뒤 공백·끝 '/' 제거, 스킴이 없으면 https */
    fun normalizeBase(raw: String): String {
        val t = raw.trim().trimEnd('/')
        if (t.isEmpty()) return ""
        return if (t.startsWith("http://") || t.startsWith("https://")) t else "https://$t"
    }

    /** `/api/agent/<path>` 주소. 빈 값인 쿼리는 뺀다(서버가 ""를 조건으로 오해하지 않게) */
    fun url(base: String, path: String, params: Map<String, String> = emptyMap()): String {
        val b = normalizeBase(base).toHttpUrl().newBuilder().addPathSegments("api/agent/" + path.trim('/'))
        params.forEach { (k, v) -> if (v.isNotBlank()) b.addQueryParameter(k, v.trim()) }
        return b.build().toString()
    }

    /** 응답 본문을 AI 에 줄 글로. ok 면 data 만, 아니면 "오류(HTTP n): 까닭" */
    fun render(body: String, code: Int): String {
        val o = runCatching { JSONObject(body) }.getOrNull() ?: return "HTTP $code: " + body.take(300).ifBlank { "(빈 응답)" }
        if (!o.has("ok")) return clip(o.toString(1))
        if (o.optBoolean("ok")) {
            val d = o.opt("data") ?: return "(결과 없음)"
            return when (d) {
                is JSONObject -> if (d.length() == 0) "(결과 없음)" else clip(d.toString(1))
                is org.json.JSONArray -> if (d.length() == 0) "(결과 없음)" else clip(d.toString(1))
                else -> d.toString()
            }
        }
        val e = o.opt("error")
        val why = when (e) { is JSONObject -> e.optString("message").ifEmpty { e.toString() }; null -> "알 수 없음"; else -> e.toString() }
        val name = (e as? JSONObject)?.optString("code").orEmpty()   // 서버 오류 코드표(agent-api.md)를 AI 가 보게
        return "오류(HTTP $code" + (if (name.isNotEmpty()) " $name" else "") + "): $why"
    }

    private fun clip(s: String) = if (s.length <= MAX) s else s.take(MAX) + "\n…(뒤는 생략, 조건을 좁혀 다시 조회할 것)"

    fun needsRefresh(expiresAt: Long, now: Long = System.currentTimeMillis()) = expiresAt > 0 && now >= expiresAt - REFRESH_MARGIN_MS

    fun connected(ctx: Context) = ctx.wmsUrl.isNotBlank() && ctx.wmsRefreshToken.isNotBlank()

    fun get(ctx: Context, path: String, params: Map<String, String> = emptyMap()): String = call(ctx, "GET", path, params, null)
    fun post(ctx: Context, path: String, body: JSONObject): String = call(ctx, "POST", path, emptyMap(), body)

    private fun call(ctx: Context, method: String, path: String, params: Map<String, String>, body: JSONObject?, retry: Boolean = true): String {
        if (!connected(ctx)) return NOT_CONNECTED
        if (needsRefresh(ctx.wmsExpiresAt)) refresh(ctx)   // 실패해도 아래 401 처리에서 한 번 더 시도한다
        val r = runCatching { exchange(ctx.wmsUrl, method, path, params, body, ctx.wmsAccessToken) }
            .getOrElse { return "WMS 서버 연결 실패: ${it.message ?: it.javaClass.simpleName}" }
        if (r.first == 401) {
            if (retry && refresh(ctx)) return call(ctx, method, path, params, body, retry = false)
            return EXPIRED
        }
        return render(r.second, r.first)
    }

    /** 실제 HTTP 한 번: (상태 코드, 본문). 토큰이 비면 Authorization 을 붙이지 않는다(로그인) */
    private fun exchange(base: String, method: String, path: String, params: Map<String, String>, body: JSONObject?, token: String): Pair<Int, String> {
        val rb = Request.Builder().url(url(base, path, params)).header("Accept", "application/json")
        if (token.isNotEmpty()) rb.header("Authorization", "Bearer $token")
        if (method == "POST") rb.post((body ?: JSONObject()).toString().toRequestBody(JSON))
        return http.newCall(rb.build()).execute().use { r -> r.code to r.body?.string().orEmpty() }
    }

    /** 설정 화면에서 부른다. 성공하면 토큰·사용자 정보를 저장하고 사용자 요약 한 줄을 돌려준다 */
    fun login(ctx: Context, base: String, email: String, password: String): Result<String> = runCatching {
        val b = normalizeBase(base); require(b.isNotEmpty()) { "서버 주소를 넣어 주세요" }
        require(email.isNotBlank() && password.isNotEmpty()) { "이메일과 비밀번호를 넣어 주세요" }
        val (code, body) = exchange(b, "POST", "auth/login", emptyMap(), JSONObject().put("email", email.trim()).put("password", password), "")
        val o = runCatching { JSONObject(body) }.getOrNull() ?: error("서버가 JSON 이 아닌 답을 줬어요 (HTTP $code)")
        if (!o.optBoolean("ok")) error(render(body, code).removePrefix("오류").trim())
        val data = o.getJSONObject("data")
        ctx.wmsUrl = b
        store(ctx, data)
        userLine(ctx).ifEmpty { "로그인 완료" }
    }

    /** 리프레시 토큰으로 접근 토큰을 갈아 끼운다. 실패(만료·회수)면 false */
    fun refresh(ctx: Context): Boolean = runCatching {
        val rt = ctx.wmsRefreshToken; if (rt.isEmpty()) return false
        val (code, body) = exchange(ctx.wmsUrl, "POST", "auth/refresh", emptyMap(), JSONObject().put("refresh_token", rt), "")
        val o = JSONObject(body)
        if (code !in 200..299 || !o.optBoolean("ok")) return false
        store(ctx, o.getJSONObject("data")); true
    }.getOrDefault(false)

    private fun store(ctx: Context, data: JSONObject) {
        ctx.wmsAccessToken = data.optString("access_token")
        data.optString("refresh_token").takeIf { it.isNotEmpty() }?.let { ctx.wmsRefreshToken = it }
        // 서버가 expires_at(unix 초)을 주면 그걸, 없으면 expires_in 으로 셈한다
        ctx.wmsExpiresAt = data.optLong("expires_at", 0L).takeIf { it > 0 }?.times(1000) ?: (System.currentTimeMillis() + data.optLong("expires_in", 3600L) * 1000)
        data.optJSONObject("user")?.let { ctx.wmsUserJson = it.toString() }
    }

    fun logout(ctx: Context) = ctx.clearWms()

    /** "이메일 · 역할 · 창고" (설정 화면·wms_me 가 쓴다) */
    fun userLine(ctx: Context): String {
        val u = runCatching { JSONObject(ctx.wmsUserJson) }.getOrNull() ?: return ""
        return listOf(u.optString("email"), u.optString("role"), u.optString("warehouse_name").ifEmpty { u.optString("warehouse_id") })
            .filter { it.isNotEmpty() }.joinToString(" · ")
    }
}
