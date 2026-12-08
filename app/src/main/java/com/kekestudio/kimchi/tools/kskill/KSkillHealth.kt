package com.kekestudio.kimchi.tools.kskill

import android.content.Context
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * 한국형 스킬 가운데 중계 서버(kskill.gimchi.app)에 공공 API 키가 아직 없어 답이 안 나오는 것을 가린다.
 * 서버의 /health(공개)가 키별 준비 상태를 알려 준다 → 하루 한 번 받아 두고, 준비 안 된 스킬은 해줘 목록·스킬 찾기에서 뺀다.
 * 서버에 키를 넣으면 다음 날부터 저절로 다시 보인다. (2026-11-22: 107개 중 15개가 503 이었다)
 */
object KSkillHealth {
    /** 스킬 이름 → 꼭 있어야 하는 서버 키(/health 의 <이름>Configured). 여기에 없는 스킬은 키 없이 된다 */
    val NEED = mapOf(
        "assembly-bill-vote-search" to "assembly", "coupang-product-search" to "coupang", "han-river-water-level" to "hrfco",
        "k-schoollunch-menu" to "neisSchoolMeal", "kamis-food-price" to "kamis", "komsa-ferry-info" to "komsa",
        "kopis-performance-search" to "kopis", "korea-weather" to "kmaOpenApi", "korean-law-search" to "koreanLaw",
        "korean-stock-search" to "krx", "library-book-search" to "data4library", "mfds-food-safety" to "foodsafetyKorea",
        "seoul-bike" to "seoulOpenApi", "seoul-subway-arrival" to "seoulOpenApi", "seoul-weather-risk" to "askSeoulWeatherRisk",
    )
    /** 한 번도 못 받았을 때 쓰는 값(2026-11-22 /health 기준 꺼져 있던 키) */
    private val OFF_DEFAULT = NEED.values.toSet()

    /** /health 글에서 꺼져 있는 키 이름만 뽑는다(…Configured=false) */
    fun offFrom(health: String): Set<String> = runCatching {
        val u = JSONObject(health).getJSONObject("upstreams")
        u.keys().asSequence().filter { it.endsWith("Configured") && !u.optBoolean(it, true) }.map { it.removeSuffix("Configured") }.toSet()
    }.getOrNull() ?: OFF_DEFAULT

    fun available(name: String, off: Set<String>) = NEED[name]?.let { it !in off } ?: true

    private fun sp(ctx: Context) = ctx.getSharedPreferences("kimchi_prefs", Context.MODE_PRIVATE)
    fun off(ctx: Context): Set<String> = sp(ctx).getString("kskill_off", null)?.split(",")?.filter { it.isNotEmpty() }?.toSet() ?: OFF_DEFAULT
    fun available(ctx: Context, name: String) = available(name, off(ctx))

    /** 하루 한 번(앱 시작 때 뒤에서). 실패하면 전에 받은 값을 그대로 둔다 */
    fun refresh(ctx: Context) {
        if (KSkillTool.OUR.isEmpty()) return   // [VVF 포크] 중계 서버 미설정이면 묻지 않는다(OFF_DEFAULT 로 가린 채)
        if (System.currentTimeMillis() - sp(ctx).getLong("kskill_off_at", 0L) < 24 * 3600_000L) return
        val body = runCatching {
            OkHttpClient.Builder().callTimeout(10, TimeUnit.SECONDS).build().newCall(Request.Builder().url(KSkillTool.OUR + "/health").build()).execute().use { if (it.isSuccessful) it.body?.string() else null }
        }.getOrNull() ?: return
        if (!body.contains("upstreams")) return
        sp(ctx).edit().putString("kskill_off", offFrom(body).joinToString(",")).putLong("kskill_off_at", System.currentTimeMillis()).apply()
    }
}
