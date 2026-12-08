package com.kekestudio.kimchi

import android.content.Context

/** 키·토큰·대화 기록. 기기 안에만 보관한다. */
object Prefs {
    private const val FILE = "kimchi_prefs"
    private fun sp(ctx: Context) = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    private fun Context.s(k: String, d: String = "") = sp(this).getString(k, d) ?: d
    private fun Context.put(k: String, v: String) = sp(this).edit().putString(k, v).apply()

    /** 금고에서 읽기. 옛 평문 값이 남아 있으면 금고로 옮기고 평문은 지운다 */
    private fun Context.secret(k: String): String {
        val old = sp(this).getString(k, null)
        if (!old.isNullOrEmpty()) { SecureBox.put(this, k, old); sp(this).edit().remove(k).apply() }
        return SecureBox.get(this, k)
    }
    private fun Context.setSecret(k: String, v: String) { SecureBox.put(this, k, v); sp(this).edit().remove(k).apply() }

    /** 알아서 끝까지 모드 */
    var Context.autoMode: Boolean
        get() = sp(this).getBoolean("auto_mode", false)
        set(v) { sp(this).edit().putBoolean("auto_mode", v).apply() }

    /** 끝까지 모드 1회 결제 한도(원) */
    var Context.autoPayLimit: Int
        get() = sp(this).getInt("auto_pay_limit", 30000)
        set(v) { sp(this).edit().putInt("auto_pay_limit", v).apply() }

    /** 외부 크롬(Playwright MCP) 주소 · 열쇠(금고에 보관) */
    var Context.mcpUrl: String get() = s("mcp_url"); set(v) = put("mcp_url", v)
    var Context.mcpToken: String get() = secret("mcp_token"); set(v) = setSecret("mcp_token", v)

    var Context.appLock: Boolean
        get() = sp(this).getBoolean("app_lock", true)
        set(v) { sp(this).edit().putBoolean("app_lock", v).apply() }
    /** 목소리: 엔진 목소리 이름("" = 기본), 높낮이 스타일 */
    var Context.ttsVoice: String get() = s("tts_voice"); set(v) = put("tts_voice", v)
    var Context.ttsStyle: String get() = s("tts_style", "기본"); set(v) = put("tts_style", v)

    var Context.gptKey: String get() = secret("gpt_key"); set(v) = setSecret("gpt_key", v)
    var Context.gptModel: String get() = s("gpt_model", "gpt-6.1-terra"); set(v) = put("gpt_model", v)
    var Context.userName: String get() = s("user_name"); set(v) = put("user_name", v)
    /** 비서 이름(기본 김치 · 앱 언어별 기본값: Kimchi·キムチ. 한국어가 아닌데 기본값 "김치"로 저장돼 있으면 그 언어 기본 이름으로 보인다) */
    var Context.agentName: String
        get() = s("agent_name").let { if (it.isEmpty() || (it == "김치" && !Lang.isKo(this))) tr(R.string.s_default_agent) else it }
        set(v) = put("agent_name", v)
    var Context.onboarded: Boolean
        get() = sp(this).getBoolean("onboarded", false)
        set(v) { sp(this).edit().putBoolean("onboarded", v).apply() }
    var Context.briefingOn: Boolean
        get() = sp(this).getBoolean("briefing_on", true)
        set(v) { sp(this).edit().putBoolean("briefing_on", v).apply() }
    var Context.briefingHour: Int
        get() = sp(this).getInt("briefing_hour", 8)
        set(v) { sp(this).edit().putInt("briefing_hour", v).apply() }

    // 대화·기억·할 일 (JSON 배열 문자열)
    var Context.chatJson: String get() = s("chat", "[]"); set(v) = put("chat", v)
    var Context.memoryJson: String get() = s("memory", "[]"); set(v) = put("memory", v)
    var Context.taskJson: String get() = s("tasks", "[]"); set(v) = put("tasks", v)

    // ---- ChatGPT 로그인(OAuth) ----
    val Context.oauthLoggedIn: Boolean
        get() = oauthAccessToken.isNotEmpty() && oauthRefreshToken.isNotEmpty()
    var Context.oauthAccessToken: String get() = secret("oa_access"); set(v) = setSecret("oa_access", v)
    var Context.oauthRefreshToken: String get() = secret("oa_refresh"); set(v) = setSecret("oa_refresh", v)
    var Context.oauthIdToken: String get() = secret("oa_id"); set(v) = setSecret("oa_id", v)
    var Context.oauthClientId: String get() = s("oa_client"); set(v) = put("oa_client", v)
    var Context.oauthHostId: String get() = s("oa_host"); set(v) = put("oa_host", v)
    var Context.oauthEmail: String get() = s("oa_email"); set(v) = put("oa_email", v)
    var Context.oauthExpiresAt: Long
        get() = sp(this).getLong("oa_exp", 0L)
        set(v) { sp(this).edit().putLong("oa_exp", v).apply() }

    fun Context.clearOAuth() {
        listOf("oa_access", "oa_refresh", "oa_id").forEach { SecureBox.put(this, it, "") }
        sp(this).edit().remove("oa_access").remove("oa_refresh").remove("oa_id")
            .remove("oa_client").remove("oa_exp").remove("oa_email").apply()
    }

    // ---- [VVF 포크] 창고 WMS 연결(tools/wms/WmsApi) : 서버 주소는 평문, 토큰은 금고 ----
    var Context.wmsUrl: String get() = s("wms_url"); set(v) = put("wms_url", v)
    var Context.wmsAccessToken: String get() = secret("wms_access"); set(v) = setSecret("wms_access", v)
    var Context.wmsRefreshToken: String get() = secret("wms_refresh"); set(v) = setSecret("wms_refresh", v)
    var Context.wmsExpiresAt: Long
        get() = sp(this).getLong("wms_exp", 0L)
        set(v) { sp(this).edit().putLong("wms_exp", v).apply() }
    /** 로그인 응답의 user(id·email·role·warehouse_id·warehouse_name) JSON */
    var Context.wmsUserJson: String get() = s("wms_user", "{}"); set(v) = put("wms_user", v)
    fun Context.clearWms() {
        listOf("wms_access", "wms_refresh").forEach { SecureBox.put(this, it, "") }
        sp(this).edit().remove("wms_access").remove("wms_refresh").remove("wms_exp").remove("wms_user").apply()
    }
}
