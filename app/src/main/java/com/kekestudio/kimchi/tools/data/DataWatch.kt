package com.kekestudio.kimchi.tools.data

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.kekestudio.kimchi.tr
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * 관심 종목·응원 팀: 폰에만 저장(서버엔 조회할 때 종목·팀 이름만 간다, 누가 무엇을 저장했는지는 모름).
 * 1시간마다 확인해 등락 ±3%(하루 한 번)·경기 곧 시작(1시간 안)·경기 결과를 알리고, 아침 브리핑에 줄을 보탠다.
 */
object DataWatch {
    private const val KEY = "data_follow"
    private const val SEEN = "data_follow_seen"
    private fun sp(ctx: Context) = ctx.getSharedPreferences("kimchi_prefs", Context.MODE_PRIVATE)
    fun all(ctx: Context): List<JSONObject> = runCatching { JSONArray(sp(ctx).getString(KEY, "[]")).let { a -> List(a.length()) { a.getJSONObject(it) } } }.getOrDefault(emptyList())
    private fun save(ctx: Context, l: List<JSONObject>) = sp(ctx).edit().putString(KEY, JSONArray(l).toString()).apply()

    fun follow(ctx: Context, what: String, q: String, date: String = ""): String {
        if (q.isBlank()) return "무엇을 저장할지(종목·팀 이름·편명)가 필요해요"
        var name = q
        if (what == "flight") {
            val num = q.uppercase().replace(" ", ""); if (!Regex("^[A-Z0-9]{2}\\d{1,4}$").matches(num)) return "편명을 KE123 처럼 주세요"
            if (!Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(date)) return "출발 날짜(YYYY-MM-DD)도 주세요"
            val l = all(ctx).filterNot { it.optString("q") == num && it.optString("date") == date } + JSONObject().put("what", "flight").put("q", num).put("name", "$num $date").put("date", date)
            save(ctx, l.takeLast(20)); schedule(ctx)
            return "🛫 내 편명 저장: $num ($date) · 출발 6시간 전부터 지연·게이트 변경·결항을 알려요 (편명만 저장, 예약번호·이름은 저장 안 함)"
        }
        if (what == "stock") {
            val r = runCatching { KimchiData.get("quotes", mapOf("query" to q)).optJSONArray("rows")?.optJSONObject(0) }.getOrNull()
                ?: return "'$q' 종목을 찾지 못했어요. 정확한 종목 이름으로 다시"
            name = r.optString("name").ifBlank { q }
        }
        val l = all(ctx).filterNot { it.optString("q") == q || it.optString("name") == name } + JSONObject().put("what", what).put("q", q).put("name", name)
        save(ctx, l.takeLast(20)); schedule(ctx)
        // 취향 프로필에도(응원 팀·관심 종목은 사용자가 직접 말한 것이라 확실)
        runCatching { com.kekestudio.kimchi.Taste.note(ctx, if (what == "team") "team" else "stock", name, sure = true, src = "data_follow") }
        return "${if (what == "team") "⚽ 응원 팀" else "📈 관심 종목"} 저장: $name · 아침 브리핑에 넣고 " +
            (if (what == "team") "경기 시작 1시간 전·결과를 알려요" else "하루 ±3% 넘게 움직이면 알려요")
    }

    fun unfollow(ctx: Context, q: String): String {
        val before = all(ctx); val after = before.filterNot { it.optString("q").contains(q) || it.optString("name").contains(q) }
        save(ctx, after)   // 알아서 챙기기 때문에 작업은 끄지 않는다
        return if (after.size < before.size) "'$q' 지웠어요" else "저장된 것 중에 '$q' 가 없어요"
    }

    fun listText(ctx: Context): String = all(ctx).takeIf { it.isNotEmpty() }?.joinToString("\n") {
        (when (it.optString("what")) { "team" -> "⚽ "; "flight" -> "🛫 "; else -> "📈 " }) + it.optString("name")
    } ?: "저장한 관심 종목·응원 팀이 없음"

    /** 경기 하나를 가리키는 열쇠(서버 줄에는 id 가 없어 홈·원정·시작 시각으로) */
    fun gameKey(r: JSONObject) = "${r.optString("home")}|${r.optString("away")}|${r.optLong("start")}"

    /**
     * 알릴 말 고르기(순수 함수, 단위 시험). seen 은 이미 알린 열쇠들.
     * 종목: |등락| ≥ 3% 이면 하루 한 번. 팀: 시작 60분 안이면 '곧 시작', 끝났으면(24시간 안) '결과'.
     */
    fun decide(what: String, name: String, rows: JSONArray, nowSec: Long, today: String, seen: Set<String>): List<Pair<String, String>> {
        val out = mutableListOf<Pair<String, String>>()
        for (i in 0 until rows.length()) {
            val r = rows.getJSONObject(i)
            if (what == "stock") {
                if (r.isNull("pct")) continue
                val p = r.getDouble("pct"); val k = "s|${r.optString("symbol")}|$today"
                if (kotlin.math.abs(p) >= 3 && k !in seen)
                    out += k to "📈 ${r.optString("name")} ${if (p > 0) "▲" else "▼"}%.2f%% (%,.0f)".format(kotlin.math.abs(p), r.optDouble("price"))
            } else {
                val start = r.optLong("start"); val st = r.optString("state"); val g = gameKey(r)
                val vs = "${r.optString("home")} vs ${r.optString("away")}"
                if (st == "pre" && start - nowSec in 0..3600 && "start|$g" !in seen) out += "start|$g" to "⚽ " + (ToolText.tn(R.string.t_dw_soon, vs, DataFormat.kst(start)) ?: "곧 시작: $vs (${DataFormat.kst(start)})")
                if (st == "post" && nowSec - start < 86400 && "end|$g" !in seen) out += "end|$g" to "🏁 " + (ToolText.tn(R.string.t_dw_final, vs, r.optInt("hs"), r.optInt("as")) ?: "$vs ${r.optInt("hs")} : ${r.optInt("as")} 종료")
            }
        }
        return out
    }

    fun check(ctx: Context): List<String> {
        KimchiData.bind(ctx); ToolText.bind(ctx)
        val seen = sp(ctx).getStringSet(SEEN, emptySet())!!.toMutableSet()
        val now = System.currentTimeMillis() / 1000
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.KOREA).format(java.util.Date())
        val msgs = mutableListOf<String>()
        val list = all(ctx)
        for (f in list) {
            val what = f.optString("what")
            if (what == "flight") { flightCheck(f, now, seen)?.let { msgs += it }; continue }
            val d = runCatching { KimchiData.get(if (what == "team") "sports" else "quotes", mapOf("query" to f.optString("q"))) }.getOrNull() ?: continue
            for ((k, m) in decide(what, f.optString("name"), d.optJSONArray("rows") ?: JSONArray(), now, today, seen)) { seen += k; msgs += m }
        }
        // 묻지 않아도 챙기기(출근 전 비·미세먼지, 공휴일 전날, 비행 당일 공항, 여행지 경보·날씨, 주말 축제)
        msgs += runCatching { Proactive.run(ctx, seen) }.getOrDefault(emptyList())
        sp(ctx).edit().putStringSet(SEEN, seen.toList().takeLast(300).toSet()).apply()
        // 편명은 dep_at 을 기억하고, 출발 하루 지난 것은 지운다
        save(ctx, list.filterNot { it.optString("what") == "flight" && it.optLong("dep_at", 0) > 0 && now > it.optLong("dep_at") + 86400 })
        return msgs
    }

    /**
     * 내 편명: 출발 6시간 전~출발 사이에만 조회(운항 정보 한도 월 400유닛, 조회당 2). 지연 15분 이상·게이트 바뀜·결항이면 알림.
     * 지난 편명은 출발 하루 뒤 목록에서 지운다.
     */
    fun flightAlert(f: JSONObject, row: JSONObject, seen: Set<String>): Pair<String, String>? {
        val dep = row.optJSONObject("dep") ?: return null
        val gate = dep.optString("gate").takeIf { it.isNotBlank() && it != "null" }
        val delay = if (dep.isNull("delay_min")) 0 else dep.optInt("delay_min")
        val st = row.optString("status"); val num = f.optString("q"); val lastGate = f.optString("last_gate")
        val why = when {
            st.startsWith("Canceled") -> ToolText.tn(R.string.t_dw_canceled) ?: "결항"
            delay >= 15 -> ToolText.tn(R.string.t_dw_delay, delay, DataFormat.sideText(dep)) ?: "${delay}분 지연 (출발 ${DataFormat.sideText(dep)})"
            gate != null && gate != lastGate -> (if (lastGate.isBlank()) ToolText.tn(R.string.t_dw_gate, gate, DataFormat.sideText(dep)) ?: "게이트 $gate (출발 ${DataFormat.sideText(dep)})"
                else ToolText.tn(R.string.t_dw_gate_change, lastGate, gate, DataFormat.sideText(dep)) ?: "게이트 변경 $lastGate → $gate (출발 ${DataFormat.sideText(dep)})")
            else -> return null
        }
        val key = "f|$num|${f.optString("date")}|$st|${gate ?: ""}|${delay / 15}"
        return if (key in seen) null else key to "🛫 $num $why"
    }

    private fun flightCheck(f: JSONObject, nowSec: Long, seen: MutableSet<String>): String? {
        val day = runCatching { java.time.LocalDate.parse(f.optString("date")).atStartOfDay(java.time.ZoneId.of("Asia/Seoul")).toEpochSecond() }.getOrNull() ?: return null
        val target = f.optLong("dep_at", 0).takeIf { it > 0 } ?: (day + 12 * 3600)   // 시각을 모르면 그날 정오로 보고 첫 조회
        if (nowSec < target - 6 * 3600 || nowSec > target + 3600) return null
        val row = runCatching { KimchiData.get("flight", mapOf("number" to f.optString("q"), "date" to f.optString("date"))) }.getOrNull()
            ?.optJSONArray("rows")?.optJSONObject(0) ?: return null
        val dep = row.optJSONObject("dep")
        dep?.optString("sched")?.let { depAt(it) }?.let { f.put("dep_at", it) }
        val alert = flightAlert(f, row, seen)
        dep?.optString("gate")?.takeIf { it.isNotBlank() && it != "null" }?.let { f.put("last_gate", it) }
        return alert?.let { (k, m) -> seen += k; m }
    }

    /** "2026-11-13 11:05+09:00" → 유닉스 초 */
    fun depAt(local: String): Long? = runCatching {
        java.time.OffsetDateTime.parse(local.trim().replace(" ", "T").replace(Regex("([+-]\\d{2})(\\d{2})$"), "$1:$2")).toEpochSecond()
    }.getOrNull()

    /** 아침 브리핑 줄: 환율·관심 종목·응원 팀 */
    fun briefLines(ctx: Context): String {
        KimchiData.bind(ctx)
        val sb = StringBuilder()
        runCatching {
            val fx = KimchiData.get("fx", mapOf("cur" to "USD,JPY")).getJSONArray("rows")
            sb.append("[환율] ").append((0 until fx.length()).joinToString(" · ") { fx.getJSONObject(it).let { r ->
                "${r.optString("cur")} %,.1f원".format(r.optDouble("krw_unit")) + if (r.optInt("unit") == 100) "(100엔)" else "" } }).append("\n")
        }
        val fol = all(ctx)
        fol.filter { it.optString("what") == "stock" }.takeIf { it.isNotEmpty() }?.let { l ->
            sb.append("[관심 종목] ").append(l.mapNotNull { f -> runCatching {
                KimchiData.get("quotes", mapOf("query" to f.optString("q"))).getJSONArray("rows").getJSONObject(0).let { r ->
                    "${r.optString("name")} %,.0f(%+.1f%%)".format(r.optDouble("price"), r.optDouble("pct")) }
            }.getOrNull() }.joinToString(" · ")).append("\n")
        }
        fol.filter { it.optString("what") == "team" }.takeIf { it.isNotEmpty() }?.let { l ->
            sb.append("[응원 팀] ").append(l.mapNotNull { f -> runCatching {
                val rows = KimchiData.get("sports", mapOf("query" to f.optString("q"))).getJSONArray("rows")
                val games = List(rows.length()) { rows.getJSONObject(it) }
                val last = games.lastOrNull { it.optString("state") == "post" }; val next = games.firstOrNull { it.optString("state") != "post" }
                f.optString("name") + ": " + listOfNotNull(last?.let { "지난 ${it.optString("home")} ${it.optInt("hs")}:${it.optInt("as")} ${it.optString("away")}" },
                    next?.let { "다음 ${DataFormat.kst(it.optLong("start"))} ${it.optString("home")} vs ${it.optString("away")}" }).joinToString(", ").ifBlank { "가까운 경기 없음" }
            }.getOrNull() }.joinToString(" · ")).append("\n")
        }
        return sb.toString() + "(출처: 데이터 서버)"
    }

    private const val NAME = "kimchi-data-watch"
    fun schedule(ctx: Context) {
        ToolText.bind(ctx)   // 앱 시작 때 불린다: 도구 진행 표시 글을 고른 언어로
        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<DataWatchWorker>(1, TimeUnit.HOURS).build())
    }
}

class DataWatchWorker(ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): androidx.work.ListenableWorker.Result {
        val ctx = applicationContext
        val msgs = runCatching { DataWatch.check(ctx) }.getOrDefault(emptyList())
        if (msgs.isEmpty()) return androidx.work.ListenableWorker.Result.success()
        // 대화 기록에도 남긴다(알림을 놓쳐도 앱에서 보이게)
        runCatching { val st = com.kekestudio.kimchi.Store(ctx); val m = st.messages(); m.add(com.kekestudio.kimchi.Msg("assistant", "🔔 " + msgs.joinToString("\n"))); st.saveMessages(m) }
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("data", ctx.tr(R.string.t_ch_data), NotificationManager.IMPORTANCE_DEFAULT))
        val pi = PendingIntent.getActivity(ctx, 9, com.kekestudio.kimchi.Trusted.main(ctx), PendingIntent.FLAG_IMMUTABLE)
        val text = msgs.joinToString("\n")
        runCatching {
            nm.notify(2101, NotificationCompat.Builder(ctx, "data").setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(ctx.tr(R.string.t_dw_title)).setContentText(msgs.first()).setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setContentIntent(pi).setAutoCancel(true).build())
        }
        return androidx.work.ListenableWorker.Result.success()
    }
}
