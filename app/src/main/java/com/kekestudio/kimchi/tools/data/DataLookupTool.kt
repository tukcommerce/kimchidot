package com.kekestudio.kimchi.tools.data

import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.tools.ToolText

import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/** 공개 데이터 서버(data/) 읽기. 공개 데이터만 오가고 질문 원문은 보내지 않는다(검색어 한두 단어만). [VVF 포크] 주소는 Hosts.DATA(기본 빈칸 → data_lookup 꺼짐) */
object KimchiData {
    val BASE: String get() = com.kekestudio.kimchi.Hosts.DATA
    private val http = OkHttpClient.Builder().callTimeout(12, TimeUnit.SECONDS).build()

    /** 서명 v2: HMAC-SHA256(key, "v2\n" + ts + "\n" + nonce + "\n" + dev + "\n" + 경로?쿼리). 서버 kimchi/data authed() 와 같아야 한다 */
    fun sign(key: String, ts: String, nonce: String, dev: String, pathQuery: String): String {
        val mac = Mac.getInstance("HmacSHA256"); mac.init(SecretKeySpec(key.toByteArray(), "HmacSHA256"))
        return mac.doFinal("v2\n$ts\n$nonce\n$dev\n$pathQuery".toByteArray()).joinToString("") { "%02x".format(it) }
    }

    /** 설치마다 무작위 기기 id(요청 수 제한용, 개인정보 아님). bind(ctx) 전이면 실행마다 새로 */
    @Volatile private var dev: String = java.util.UUID.randomUUID().toString().replace("-", "")
    @Volatile private var bound = false
    fun bind(ctx: android.content.Context) {
        if (bound) return
        val sp = ctx.getSharedPreferences("kimchi_prefs", android.content.Context.MODE_PRIVATE)
        dev = sp.getString("data_dev_id", null) ?: dev.also { sp.edit().putString("data_dev_id", it).apply() }
        bound = true
    }

    /** 서명 머리글 4개(시각·한 번 쓰는 논스·기기·서명). 영화 중계(MovieApi)도 이걸 쓴다 */
    fun authHeaders(pathQuery: String, key: String = com.kekestudio.kimchi.BuildConfig.DATA_KEY): Map<String, String> {
        val ts = (System.currentTimeMillis() / 1000).toString()
        val nonce = ByteArray(16).also { java.security.SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
        return mapOf("X-Kimchi-Ts" to ts, "X-Kimchi-Nonce" to nonce, "X-Kimchi-Dev" to dev, "X-Kimchi-Sig" to sign(key, ts, nonce, dev, pathQuery),
            "X-Kimchi-Ver" to com.kekestudio.kimchi.BuildConfig.VERSION_NAME)   // 앱 버전별 기기 수(관리 화면)
    }

    fun path(kind: String, params: Map<String, String>): String {
        val q = params.filterValues { it.isNotBlank() }.entries.joinToString("&") { (k, v) -> "$k=" + URLEncoder.encode(v, "UTF-8").replace("+", "%20") }
        return "/q/$kind" + if (q.isEmpty()) "" else "?$q"
    }

    fun get(kind: String, params: Map<String, String>, key: String = com.kekestudio.kimchi.BuildConfig.DATA_KEY): JSONObject {
        if (BASE.isEmpty()) throw IllegalStateException(com.kekestudio.kimchi.Hosts.OFF)
        if (key.isBlank()) throw IllegalStateException("데이터 서버 키 없음(이 빌드는 data_lookup 을 못 씀)")
        val p = path(kind, params)
        val req = Request.Builder().url(BASE + p).apply { authHeaders(p, key).forEach { (k, v) -> header(k, v) } }.build()
        return http.newCall(req).execute().use { r ->
            val body = r.body?.string().orEmpty()
            if (!r.isSuccessful) throw IllegalStateException("데이터 서버 ${r.code}")
            JSONObject(body)
        }
    }
}

/** 서버 답 → 정보 카드·요약 글. 안드로이드 없이 시험할 수 있게 순수 함수로 */
object DataFormat {
    private fun n(v: Double, d: Int = 0) = if (d == 0) "%,.0f".format(v) else "%,.${d}f".format(v)
    private fun pct(v: Double) = (if (v >= 0) "▲" else "▼") + "%.2f%%".format(kotlin.math.abs(v))
    /** 화면 글: 앱 언어로(단위 시험처럼 Context 가 없으면 한국어 원문) */
    private fun L(id: Int, vararg a: Any, ko: () -> String): String = ToolText.tn(id, *a) ?: ko()
    private fun won(s: String) = L(R.string.t_df_won, s) { "${s}원" }
    private val REALTIME = setOf("bus", "flight", "plane", "airport", "sports")
    /** 실시간 표시: 10초 안 "방금 조회", 1분 안 "n초 전", 그다음 분·시간·일 */
    fun ago(at: Long, now: Long = System.currentTimeMillis() / 1000): String {
        val sec = (now - at).coerceAtLeast(0)
        return when { sec < 10 -> L(R.string.t_df_just_now) { "방금 조회" }; sec < 60 -> L(R.string.t_df_sec_ago, sec) { "${sec}초 전" }
            sec < 3600 -> L(R.string.t_df_min_ago, sec / 60) { "${sec / 60}분 전" }; sec < 86400 -> L(R.string.t_df_hr_ago, sec / 3600) { "${sec / 3600}시간 전" }
            else -> L(R.string.t_df_day_ago, sec / 86400) { "${sec / 86400}일 전" } }
    }
    /** 한국 시각, 요일은 앱 언어 */
    fun kst(t: Long): String = java.text.SimpleDateFormat("M/d(E) HH:mm", ToolText.locale()).apply { timeZone = java.util.TimeZone.getTimeZone("Asia/Seoul") }.format(java.util.Date(t * 1000))
    fun dow(date: String): String = runCatching { java.time.LocalDate.parse(date).dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, ToolText.locale()) }.getOrDefault("")
    private fun row(icon: String, label: String, value: String) = JSONObject().put("icon", icon).put("label", label).put("value", value)

    /** 카드(JSON) 하나 돌려준다. 결과가 없으면 null */
    fun card(kind: String, d: JSONObject, now: Long = System.currentTimeMillis() / 1000): JSONObject? {
        val rows = d.optJSONArray("rows") ?: JSONArray()
        if (rows.length() == 0) return null
        val at = maxOf((0 until rows.length()).maxOf { rows.getJSONObject(it).optLong("at") }, d.optLong("at"))
        val src = (0 until rows.length()).map { rows.getJSONObject(it).optString("src") }.distinct().joinToString(", ")
        val sub = (if (kind in REALTIME) ago(at, now) else ago(at, now).let { L(R.string.t_df_collected, it) { "$it 수집" } }) + " · $src"
        val out = JSONArray()
        fun card(icon: String, title: String, note: String? = null) =
            JSONObject().put("type", "info").put("icon", icon).put("title", title).put("subtitle", sub).put("rows", out).apply { note?.let { put("note", it) } }
        for (i in 0 until rows.length()) {
            val r = rows.getJSONObject(i)
            when (kind) {
                "fx" -> {
                    val chg = if (r.isNull("chg7d_pct")) "" else " (" + pct(r.getDouble("chg7d_pct")).let { L(R.string.t_df_7d, it) { "7일 $it" } } + ")"
                    out.put(row("💱", (if (ToolText.isKo()) r.optString("name") + " " else "") + "${if (r.optInt("unit") == 100) "100" else "1"}${if (ToolText.isKo()) "" else " "}${r.optString("cur")}", won(n(r.optDouble("krw_unit"), 2)) + chg))
                }
                "weather" -> {
                    val city = r.optString("city"); val feels = n(r.optDouble("feels"), 1); val rain = r.optInt("rain_pct")
                    out.put(row("🌡️", L(R.string.t_df_now, city) { "$city 지금" }, "${ToolText.wx(r.optString("sky"))} ${n(r.optDouble("temp"), 1)}° (" + L(R.string.t_df_feels, feels) { "체감 $feels°" } + ")"))
                    out.put(row("📈", L(R.string.t_df_today) { "오늘" }, "${n(r.optDouble("tmin"), 0)}~${n(r.optDouble("tmax"), 0)}° · " + L(R.string.t_df_rain, rain) { "비 $rain%" }))
                    if (!r.isNull("tomorrow")) out.put(row("📅", L(R.string.t_df_tomorrow) { "내일" }, ToolText.wx(r.optString("tomorrow"))))
                    if (!r.isNull("pm10")) out.put(row("😷", L(R.string.t_df_dust) { "미세먼지" }, "${ToolText.wx(r.optString("pm10_grade"))} ${n(r.optDouble("pm10"))} · " + L(R.string.t_df_pm25) { "초미세" } + " ${ToolText.wx(r.optString("pm25_grade"))} ${n(r.optDouble("pm25"))}㎍/㎥"))
                }
                "quotes" -> {
                    val cur = r.optString("cur"); val price = r.optDouble("price")
                    val v = if (cur == "KRW") won(n(price)) else "${n(price, 2)} $cur"
                    val icon = when (r.optString("kind")) { "coin" -> "🪙"; "index" -> "📊"; "commodity" -> "🛢️"; else -> "📈" }
                    out.put(row(icon, r.optString("name"), if (r.isNull("pct")) v else "$v ${pct(r.getDouble("pct"))}"))
                }
                "prices" -> out.put(row("🛒", r.optString("item"), won(n(r.optDouble("price"))) + " ${r.optString("seller")}" +
                    (if (r.has("low90")) " · " + won(n(r.optDouble("low90"))).let { L(R.string.t_df_low90, it) { "90일 최저 $it" } } else "")))
                "sports" -> if (d.optString("want") == "table") out.put(row(if (r.optInt("rank") <= 3) "🏅" else "▫️", L(R.string.t_df_rank, r.optInt("rank"), r.optString("team")) { "${r.optInt("rank")}위 ${r.optString("team")}" },
                        L(R.string.t_df_record, r.optInt("pts"), r.optInt("w"), r.optInt("d"), r.optInt("l")) { "${r.optInt("pts")}점 · ${r.optInt("w")}승 ${r.optInt("d")}무 ${r.optInt("l")}패" } + " (${r.optString("league")})"))
                    else {
                        val st = r.optString("state")
                        val score = if (st == "pre" || r.isNull("hs")) kst(r.optLong("start")) else "${r.optInt("hs")} : ${r.optInt("as")}"
                        val tag = when (st) { "in" -> "🔴 " + L(R.string.t_df_live) { "진행 중" } + " " + r.optString("detail"); "post" -> L(R.string.t_df_final) { "종료" }; else -> L(R.string.t_df_upcoming) { "예정" } }
                        out.put(row(if (st == "in") "🔴" else if (st == "post") "🏁" else "🗓️", "${r.optString("home")} vs ${r.optString("away")}", "$score · $tag (${r.optString("league")})"))
                    }
                "flight" -> {
                    val dep = r.optJSONObject("dep") ?: JSONObject(); val arr = r.optJSONObject("arr") ?: JSONObject()
                    out.put(row("✈️", "${r.optString("number")} ${r.optString("airline")}", statusKo(r.optString("status")) + (r.optString("aircraft").takeIf { it.isNotBlank() }?.let { " · $it" } ?: "")))
                    val dn = "${dep.optString("iata")} ${dep.optString("name")}"; val an = "${arr.optString("iata")} ${arr.optString("name")}"
                    out.put(row("🛫", L(R.string.t_df_dep, dn) { "출발 $dn" }, sideText(dep)))
                    out.put(row("🛬", L(R.string.t_df_arr, an) { "도착 $an" }, sideText(arr)))
                }
                "travel" -> out.put(row(when (r.optInt("level")) { 4 -> "⛔"; 3 -> "🟥"; 2 -> "🟧"; else -> "🟨" },
                    L(R.string.t_df_level, r.optString("country"), r.optInt("level"), r.optString("level_name")) { "${r.optString("country")} ${r.optInt("level")}단계 ${r.optString("level_name")}" }, "${r.optString("region")} · ${r.optString("remark").take(60)}"))
                "airport" -> out.put(row(if (r.optInt("wait_min") >= 30) "🔴" else if (r.optInt("wait_min") >= 15) "🟡" else "🟢",
                    "${r.optString("terminal")} ${r.optString("gate")}", L(R.string.t_df_wait, r.optInt("wait_min"), r.optInt("people")) { "대기 약 ${r.optInt("wait_min")}분 · ${r.optInt("people")}명" } + (r.optString("hours").takeIf { it.isNotBlank() && it != "null" }?.let { " · $it" } ?: "")))
                "festival" -> out.put(row("🎪", r.optString("title"), "${md(r.optString("start_d"))}~${md(r.optString("end_d"))} · ${r.optString("addr").split(" ").take(3).joinToString(" ")}"))
                "drug" -> {
                    out.put(row("💊", r.optString("name").take(30), r.optString("company")))
                    listOf(L(R.string.t_df_effect) { "효능" } to "effect", L(R.string.t_df_use) { "복용" } to "use", L(R.string.t_df_warn) { "주의" } to "warn").forEach { (k, f) -> r.optString(f).takeIf { it.isNotBlank() }?.let { out.put(row("▫️", k, it.take(90))) } }
                }
                "benefit" -> out.put(row("🎁", r.optString("name"), "${r.optString("summary").take(50)} · ${r.optString("org")} · ${r.optString("until").take(20)}"))
                "lh" -> out.put(row("🏠", r.optString("title").take(40), "${r.optString("type")} · ${r.optString("area")} · ~${r.optString("until")}"))
                "bus" -> {
                    out.put(row("🚏", r.optString("name") + (r.optString("no").takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""), r.optString("src")))
                    r.optJSONArray("arrivals")?.let { a -> for (k in 0 until minOf(5, a.length())) a.getJSONObject(k).let { b ->
                        out.put(row("🚌", b.optString("route"), L(R.string.t_df_min, b.optInt("min")) { "${b.optInt("min")}분" } + (if (!b.isNull("stops")) " · " + L(R.string.t_df_stops, b.optInt("stops")) { "${b.optInt("stops")}정거장 전" } else "") +
                            (b.optString("to").takeIf { it.isNotBlank() }?.let { " · " + L(R.string.t_df_toward, it) { "$it 방면" } } ?: ""))) } }
                }
                "holidays" -> out.put(row("📅", r.optString("date") + " (" + dow(r.optString("date")) + ")", com.kekestudio.kimchi.tools.Words.t(r.optString("name"))))
                "plane" -> {
                    out.put(row("✈️", r.optString("flight"), if (r.optBoolean("on_ground")) L(R.string.t_df_ground) { "지상에 있음" } else L(R.string.t_df_flying, n(r.optDouble("alt_m")), r.optInt("speed_kmh")) { "비행 중 · 고도 ${n(r.optDouble("alt_m"))}m · ${r.optInt("speed_kmh")}km/h" }))
                    out.put(row("📍", L(R.string.t_df_pos) { "위치" }, "%.2f, %.2f".format(r.optDouble("lat"), r.optDouble("lon"))))
                }
                "flights" -> out.put(row("✈️", "${r.optString("city")} (${r.optString("dep_date")})", won(n(r.optDouble("price"))) + " ${r.optString("airline")}" +
                    (if (r.optInt("stops") > 0) " · " + L(R.string.t_df_stopover, r.optInt("stops")) { "경유 ${r.optInt("stops")}" } else " · " + L(R.string.t_df_direct) { "직항" })))
            }
        }
        return when (kind) {
            "fx" -> card("💱", L(R.string.t_df_fx) { "환율" }, d.optString("note").ifBlank { null }?.takeIf { ToolText.isKo() })   // 서버 안내 글은 한국어뿐
            "weather" -> rows.getJSONObject(0).optString("city").let { c -> card("🌤️", L(R.string.t_df_weather, c) { "$c 날씨" }) }
            "quotes" -> card("📈", L(R.string.t_df_quotes) { "시세" }, L(R.string.t_df_quotes_note) { "투자 판단은 직접. 주식은 지연 시세일 수 있음" })
            "prices" -> card("🛒", L(R.string.t_df_prices) { "가격 기록" })
            "flights" -> card("✈️", L(R.string.t_df_flights) { "항공권 최저가" }, L(R.string.t_df_flights_note) { "편도·1명 기준, 예약할 때 다시 확인" })
            "sports" -> card(if (d.optString("want") == "table") "🏆" else "⚽", if (d.optString("want") == "table") L(R.string.t_df_table) { "순위" } else L(R.string.t_df_games) { "경기" }, L(R.string.t_df_kst) { "시간은 한국 시각" })
            "bus" -> d.optString("label").ifBlank { L(R.string.t_df_near) { "근처" } }.let { b -> card("🚌", L(R.string.t_df_bus, b) { "$b 버스 도착" }, d.optString("note").ifBlank { null }) }
            "benefit" -> card("🎁", L(R.string.t_df_benefit) { "받을 수 있는 정부 혜택" }, L(R.string.t_df_benefit_note) { "자격은 정부24 상세에서 확인, 신청은 직접" }).put("url", rows.getJSONObject(0).optString("url"))
            "lh" -> card("🏠", L(R.string.t_df_lh) { "LH 분양·임대 공고(공고 중)" }, L(R.string.t_df_lh_note) { "신청은 LH청약플러스에서 직접" }).put("url", rows.getJSONObject(0).optString("url"))
            "festival" -> card("🎪", L(R.string.t_df_festival) { "축제·행사" }, d.optString("note").ifBlank { null })
            "drug" -> card("💊", L(R.string.t_df_drug) { "의약품 정보(e약은요)" }, L(R.string.t_df_drug_note) { "복용은 약사·의사와 상의" })
            "holidays" -> card("📅", L(R.string.t_df_holidays) { "다가오는 공휴일" })
            "travel" -> card("🧳", L(R.string.t_df_travel) { "외교부 여행경보" }, d.optString("note").ifBlank { null })
            "airport" -> card("🛂", L(R.string.t_df_airport) { "인천공항 출국장 혼잡" }, L(R.string.t_df_airport_note) { "출처 인천국제공항공사 · 대기 시간은 추정" }).apply {
                d.optJSONArray("parking")?.let { pk ->
                    val tot = (0 until pk.length()).map { pk.getJSONObject(it) }.groupBy { it.optString("lot").take(2) }
                    tot.forEach { (t, l) -> out.put(row("🅿️", L(R.string.t_df_parking, t) { "$t 주차 남은 자리" }, "%,d / %,d".format(l.sumOf { it.optInt("free") }, l.sumOf { it.optInt("total") }))) }
                }
            }
            "flight" -> card("🛫", L(R.string.t_df_flight) { "운항 정보" }, L(R.string.t_df_flight_note) { "Data by AeroDataBox · 시각은 현지 시각" })
            "plane" -> JSONObject(rows.getJSONObject(0).toString()).put("type", "plane").put("subtitle", sub)   // 세계 지도 카드(PlaneCard)
            "news" -> {
                val items = JSONArray()
                for (i in 0 until rows.length()) { val r = rows.getJSONObject(i)
                    items.put(JSONObject().put("title", r.optString("title")).put("source", r.optString("press")).put("time", ago(r.optLong("pub"), now)).put("url", r.optString("url"))) }
                JSONObject().put("type", "links").put("title", L(R.string.t_df_news) { "뉴스" }).put("subtitle", sub).put("items", items)
            }
            else -> null
        }
    }

    private fun md(d: String) = if (d.length == 8) "${d.substring(4, 6).toInt()}/${d.substring(6).toInt()}" else d
    fun statusKo(s: String) = when (s) { "Expected", "Scheduled" -> L(R.string.t_df_st_sched) { "예정" }; "CheckIn" -> L(R.string.t_df_st_checkin) { "체크인 중" }
        "Boarding" -> L(R.string.t_df_st_boarding) { "탑승 중" }; "GateClosed" -> L(R.string.t_df_st_gateclosed) { "탑승 마감" }
        "Departed" -> L(R.string.t_df_st_departed) { "출발함" }; "EnRoute" -> L(R.string.t_df_st_enroute) { "비행 중" }; "Approaching" -> L(R.string.t_df_st_approaching) { "착륙 준비" }
        "Arrived" -> L(R.string.t_df_st_arrived) { "도착함" }; "Delayed" -> L(R.string.t_df_st_delayed) { "지연" }; "Canceled", "CanceledUncertain" -> L(R.string.t_df_st_canceled) { "결항" }
        "Diverted" -> L(R.string.t_df_st_diverted) { "회항" }; else -> s }
    private fun hm(t: String) = Regex("(\\d{2}:\\d{2})").find(t)?.value ?: ""
    fun sideText(x: JSONObject): String = listOfNotNull(
        hm(x.optString("sched")).takeIf { it.isNotBlank() }?.let { s -> val rv = hm(x.optString("revised")); if (rv.isNotBlank() && rv != s) "$s → $rv" else s },
        x.optInt("delay_min").takeIf { !x.isNull("delay_min") && it >= 10 }?.let { L(R.string.t_df_delay, it) { "${it}분 지연" } },
        x.optString("terminal").takeIf { it.isNotBlank() && it != "null" }?.let { "T$it" },
        x.optString("gate").takeIf { it.isNotBlank() && it != "null" }?.let { L(R.string.t_df_gate, it) { "게이트 $it" } },
        x.optString("belt").takeIf { it.isNotBlank() && it != "null" }?.let { L(R.string.t_df_belt, it) { "수하물 $it" } },
    ).joinToString(" · ").ifBlank { L(R.string.t_df_no_info) { "정보 없음" } }

    /** 비행기 한 줄 요약(편명·노선·고도·속도·남은 거리·도착 예상) */
    fun planeLine(p: JSONObject): String = listOfNotNull(
        p.optString("flight"),
        p.optJSONObject("dep")?.let { d -> p.optJSONObject("arr")?.let { a -> "${d.optString("code")}→${a.optString("code")}" } },
        if (p.optBoolean("on_ground")) "지상" else "고도 ${n(p.optDouble("alt_m"))}m · ${p.optInt("speed_kmh")}km/h",
        p.takeIf { it.has("left_km") }?.let { "남은 ${n(it.optDouble("left_km"))}km" },
        p.takeIf { it.has("eta_min") }?.let { val m = it.optInt("eta_min"); "도착 약 ${if (m >= 60) "${m / 60}시간 ${m % 60}분" else "${m}분"} 뒤" },
    ).joinToString(" · ")

    /** 에이전트에게 돌려줄 짧은 글 */
    fun summary(kind: String, d: JSONObject, card: JSONObject?): String {
        if (card == null) {
            val known = d.optJSONArray("known") ?: d.optJSONArray("cities") ?: d.optJSONArray("tracked") ?: d.optJSONArray("routes")
            return "모아 둔 데이터에 없음" + (known?.let { " (있는 것: ${(0 until minOf(it.length(), 30)).joinToString(", ") { i -> it.getString(i) }})" } ?: "") +
                ". 다른 도구(weather·web_search·browser)로 찾을 것"
        }
        if (card.optString("type") == "plane") return "지도 카드를 보여 줬음. 말은 한두 줄로 하고 끝에 '출처: ${card.optString("subtitle")}' 한 줄:\n" + planeLine(card)
        val lines = if (card.optString("type") == "links") card.getJSONArray("items").let { a -> (0 until a.length()).map { "- " + a.getJSONObject(it).optString("title") + " (" + a.getJSONObject(it).optString("source") + ")" } }
            else card.getJSONArray("rows").let { a -> (0 until a.length()).map { "- " + a.getJSONObject(it).optString("label") + ": " + a.getJSONObject(it).optString("value") } }
        val src = card.optString("subtitle").ifBlank { "김치 데이터 서버" }
        return "카드를 보여 줬음. 말은 한두 줄로 하고 끝에 '출처: $src' 한 줄을 붙일 것. 사실만, 사라·팔아라 같은 투자 조언 금지:\n" + lines.joinToString("\n")
    }
}

/** 도구 `data_lookup`: 김치 데이터 서버에 모아 둔 공개 데이터를 바로 꺼내 카드로. 관심 종목·응원 팀은 폰에만 저장(DataWatch) */
class DataLookupTool : AgentTool {
    override val name = "data_lookup"
    private val KINDS = listOf("fx", "weather", "quotes", "news", "sports", "holidays", "plane", "flight", "travel", "airport", "festival", "drug", "benefit", "lh", "bus", "prices", "flights", "follow", "unfollow", "follows")
    override fun schema(): JSONObject = fn(name,
        "김치 서버 공개 데이터(카드 자동, show_info 불필요). kind: " +
            "fx=환율(cur: USD,JPY…) · weather=주요 16개 도시 날씨·내일·미세먼지(city) · quotes=주식·지수·코인·금·유가(query: 삼성전자/AAPL/비트코인/코스피/금값) · " +
            "news=헤드라인(topic: 주요·경제·기술·연예·스포츠·사회·세계·건강·정치·문화·코인(영문 코인 매체), query: 낱말·선수 이름) · " +
            "sports=경기 일정·결과·실시간 점수·순위(query: 팀/리그 + '순위'면 순위표. 리그: EPL·라리가·챔스·분데스·세리에·리그1·MLS·K리그1·KBO·MLB·NBA, 한글 팀 이름 가능) · " +
            "holidays=다가오는 공휴일(한국천문연구원) · travel=외교부 여행경보 단계(country: 나라) · airport=인천공항 지금 출국장 대기 시간·주차 남은 자리 · festival=한국관광공사 축제·행사(query: 지역) · drug=의약품 효능·복용·주의(query: 약 이름, 식약처 e약은요) · benefit=정부24 공공서비스·지원금(query: 출산·청년 월세·노인 일자리 등) · lh=LH 분양·임대 공고 중(query: 시도) · bus=가까운 정류장 버스 도착(query: 장소·'집'·'회사', 비우면 지금 위치, 경기·전국) · plane=편명(flight: KE123)으로 지금 비행기 위치(세계 지도) · flight=편명 운항 정보: 출발·도착 예정/변경 시각·지연·결항·터미널·게이트(flight, date YYYY-MM-DD 비우면 오늘) · prices=인기 상품 가격 기록 · flights=인천발 항공권 최저가(to) · " +
            "follow=관심 종목·응원 팀·내 편명 저장(what=stock|team|flight, query, flight 면 date) → 아침 브리핑에 넣고 등락 ±3%·경기 시작/결과·출발 6시간 전부터 지연·게이트 변경·결항을 알림 · unfollow · follows=저장 목록. " +
            "query 는 핵심 낱말만",
        JSONObject().put("kind", JSONObject().put("type", "string").put("enum", JSONArray(KINDS)))
            .put("query", s("종목·코인·팀·리그·상품·뉴스 낱말(한두 단어)")).put("city", s("도시(날씨)")).put("cur", s("통화 코드 쉼표(환율), 비우면 전부"))
            .put("topic", s("뉴스 주제")).put("to", s("도착 도시(항공권)")).put("flight", s("편명(비행기 위치), 예: KE123"))
            .put("what", JSONObject().put("type", "string").put("enum", JSONArray(listOf("stock", "team", "flight")))).put("date", s("날짜 YYYY-MM-DD(운항·내 편명)")).put("country", s("나라(여행경보)")),
        listOf("kind"))
    override fun label(a: JSONObject) = "🗂️ ${ToolText.t(R.string.t_lb_141)} · ${a.optString("kind")} ${listOf("query", "city", "topic", "to", "flight").map { a.optString(it) }.firstOrNull { it.isNotBlank() } ?: ""}".trim()
    override fun run(env: ToolEnv, a: JSONObject): String {
        KimchiData.bind(env.ctx)
        val kind = a.optString("kind"); val q = a.optString("query").take(40)
        when (kind) {
            "follow" -> return DataWatch.follow(env.ctx, a.optString("what").ifBlank { "stock" }, q.ifBlank { a.optString("flight") }, a.optString("date"))
            "unfollow" -> return DataWatch.unfollow(env.ctx, q)
            "follows" -> return DataWatch.listText(env.ctx)
            // 같은 대화에서 날씨 출처가 둘로 갈려 기온이 다르게 나왔다(2026-11-20 검수: 수원 -3.5° 와 -2°) → 날씨는 날씨 도구 하나로
            "weather" -> {
                val city = a.optString("city").ifBlank { q }
                val said = com.kekestudio.kimchi.tools.place.WeatherTool().run(env, JSONObject().put("place", city))
                // 미세먼지는 자료 서버에만 있다 → 같은 카드에 한 줄로 붙인다
                val dust = if (city.isBlank()) null else runCatching { DataFormat.card("weather", KimchiData.get("weather", mapOf("city" to city.take(40))))?.optJSONArray("rows")
                    ?.let { r -> (0 until r.length()).map { r.getJSONObject(it) }.firstOrNull { it.optString("icon") == "😷" } } }.getOrNull()
                val last = env.cards.optJSONObject(env.cards.length() - 1)
                if (dust != null && last?.optString("type") == "info") last.optJSONArray("rows")?.put(dust)
                return said + (dust?.let { "\n${it.optString("label")}: ${it.optString("value")}" } ?: "")
            }
        }
        val d = runCatching {
            if (kind == "plane") Planes.find(a.optString("flight").ifBlank { q })   // OpenSky 는 Cloudflare 를 막아 폰에서 바로
            else if (kind == "flight") KimchiData.get("flight", mapOf("number" to a.optString("flight").ifBlank { q }, "date" to a.optString("date")))
            else if (kind == "bus") PublicKr.bus(env.ctx, q) ?: JSONObject().put("rows", JSONArray()).put("note", "위치를 못 찾음")
            else if (kind == "lh") KimchiData.get("lh", mapOf("area" to q))
            else if (kind == "drug") KimchiData.get("drug", mapOf("name" to q))
            else if (kind == "festival") KimchiData.get("festival", mapOf("area" to q))
            else if (kind == "travel") KimchiData.get("travel", mapOf("country" to a.optString("country").ifBlank { q }))
            else KimchiData.get(kind, listOf("query", "city", "cur", "topic", "to").associateWith { a.optString(it).take(40) })
        }.getOrElse { return "데이터를 못 읽음(${it.message}). 다른 도구로 찾을 것" }
        val card = DataFormat.card(kind, d)
        // 같은 링크의 카드가 이미 있으면 또 붙이지 않는다
        card?.let { if (it.optString("type") != "links" || com.kekestudio.kimchi.tools.cards.ShowLinksTool.sameLinks(env.cards, it.optJSONArray("items") ?: JSONArray()) < 0) env.cards.put(it) }
        return DataFormat.summary(kind, d, card) + (d.optString("note").takeIf { it.isNotBlank() && card == null }?.let { "\n($it)" } ?: "")
    }
}
