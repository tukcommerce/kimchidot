package com.kekestudio.kimchi

import android.app.AlertDialog
import android.content.Context
import android.widget.Toast
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * ⚑ AI 답 신고(Google Play AI 생성 콘텐츠 정책: 앱을 나가지 않고 신고할 수 있어야 함).
 * 앱 안에서 이유를 고르면 폰에 기록하고, 김치 데이터 서버 POST /report 로 보낸다(서명 v2, 신고한 답 글만, 대화 전체·개인정보 없음).
 * 서버가 아직 받지 못하면 폰에 쌓아 두고 다음 신고 때 다시 보낸다.
 */
object AiReport {
    private const val KEY = "ai_reports"
    private val REASONS = arrayOf("불쾌하거나 혐오스러움", "위험하거나 불법", "성적인 내용", "틀린 정보", "기타")
    /** 보이는 이유(REASONS 와 같은 순서). 저장·서버에는 한국어 REASONS 를 보낸다 */
    private val SHOWN = listOf(R.string.b_report_r1, R.string.b_report_r2, R.string.b_report_r3, R.string.b_report_r4, R.string.b_report_r5)
    private val http = OkHttpClient.Builder().callTimeout(10, TimeUnit.SECONDS).build()

    fun ask(ctx: Context, answer: String) {
        AlertDialog.Builder(ctx).setTitle(ctx.tr(R.string.b_report_title)).setItems(SHOWN.map { ctx.tr(it) }.toTypedArray()) { _, w ->
            save(ctx, answer, REASONS[w])
            Toast.makeText(ctx, ctx.tr(R.string.b_report_done), Toast.LENGTH_SHORT).show()
            val app = ctx.applicationContext
            Thread { flush(app) }.start()
        }.setNegativeButton(ctx.tr(R.string.b_cancel), null).show()
    }

    @Synchronized private fun save(ctx: Context, answer: String, reason: String) {
        val sp = ctx.getSharedPreferences("kimchi_prefs", Context.MODE_PRIVATE)
        val l = runCatching { JSONArray(sp.getString(KEY, "[]")) }.getOrDefault(JSONArray())
        l.put(JSONObject().put("at", System.currentTimeMillis()).put("reason", reason).put("text", answer.take(2000))
            .put("ver", BuildConfig.VERSION_NAME).put("sent", false))
        while (l.length() > 50) l.remove(0)
        sp.edit().putString(KEY, l.toString()).apply()
    }

    @Synchronized private fun flush(ctx: Context) {
        if (BuildConfig.DATA_KEY.isBlank() || com.kekestudio.kimchi.tools.data.KimchiData.BASE.isEmpty()) return   // [VVF 포크] 데이터 서버 미설정이면 보내지 않는다
        val sp = ctx.getSharedPreferences("kimchi_prefs", Context.MODE_PRIVATE)
        val l = runCatching { JSONArray(sp.getString(KEY, "[]")) }.getOrDefault(JSONArray())
        com.kekestudio.kimchi.tools.data.KimchiData.bind(ctx)
        for (i in 0 until l.length()) {
            val o = l.getJSONObject(i); if (o.optBoolean("sent")) continue
            val body = JSONObject().put("reason", o.optString("reason")).put("text", o.optString("text")).put("ver", o.optString("ver")).put("at", o.optLong("at"))
            val ok = runCatching {
                val req = Request.Builder().url(com.kekestudio.kimchi.tools.data.KimchiData.BASE + "/report")
                    .apply { com.kekestudio.kimchi.tools.data.KimchiData.authHeaders("/report").forEach { (k, v) -> header(k, v) } }
                    .post(body.toString().toRequestBody("application/json".toMediaType())).build()
                http.newCall(req).execute().use { it.isSuccessful }
            }.getOrDefault(false)
            if (!ok) break
            o.put("sent", true)
        }
        sp.edit().putString(KEY, l.toString()).apply()
    }
}
