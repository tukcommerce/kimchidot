package com.kekestudio.kimchi

import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolRegistry
import com.kekestudio.kimchi.tools.kskill.Katec
import org.json.JSONArray
import org.json.JSONObject

/**
 * "근처 최저가 주유소": AI 를 돌리지 않고 폰 위치 → 오피넷 반경 조회 → 싼 순 장소 카드 + 길안내.
 * 2026-11-22 사용자 "근처 최저가 주유소는 왜 또 물어보는 거야", "위치를 찾았으면 가는 방법을 알려 줘야지":
 * AI 에 맡기면 위치를 되묻거나 웹 검색으로 돌아 시 전체 최저가만 보여 줬다.
 */
object GasNearby {
    private val GAS = Regex("주유소|기름값|기름 ?넣")
    private val NEAR = Regex("근처|주변|가까운|이 근방|여기|내 위치|동네|최저가|싼|저렴")
    /** 다른 곳 이름을 말했으면(○○역·○○동·○○시) AI 가 그곳을 찾게 둔다 */
    private val ELSEWHERE = Regex("[가-힣]{2,}(역|동|구|시|군|읍|면|IC|휴게소)( |$|에서|근처|주변)")

    fun wants(ask: String) = GAS.containsMatchIn(ask) && NEAR.containsMatchIn(ask) && !ELSEWHERE.containsMatchIn(ask) && ask.length <= 40

    private fun product(ask: String) = when {
        ask.contains("경유") || ask.contains("디젤") -> "D047" to "경유"
        ask.contains("고급") -> "B034" to "고급휘발유"
        ask.contains("LPG", true) || ask.contains("가스") -> "K015" to "LPG"
        else -> "B027" to "휘발유"
    }

    /** 위치를 모르거나 조회가 안 되면 null → AI 가 이어서 처리한다 */
    fun run(env: ToolEnv, ask: String, onStep: (String) -> Unit): Reply? {
        val ctx = env.ctx
        val (lat, lon) = Device.locationOrAsk(ctx) ?: return null
        val (code, label) = product(ask)
        val step = "근처 $label 최저가 주유소 조회"
        onStep(step)
        val (x, y) = Katec.fromWgs84(lat, lon)
        var rows = fetch(env, x, y, 3000, code)
        if (rows.isNotEmpty() && rows.size < 3) rows = fetch(env, x, y, 5000, code).ifEmpty { rows }
        // 오피넷을 못 쓰면(서버에 키 없음 등) 카카오맵의 동네 주유소 목록에 나오는 가격으로 찾는다
        if (rows.isEmpty()) return byMap(env, lat, lon, label, step)
        val items = JSONArray()
        rows.sortedBy { it.optDouble("PRICE", 9e9) }.take(5).forEach { r ->
            val (la, lo) = Katec.toWgs84(r.optDouble("GIS_X_COOR"), r.optDouble("GIS_Y_COOR"))
            val won = "%,d".format(r.optDouble("PRICE").toInt())
            val m = r.optDouble("DISTANCE", 0.0)
            items.put(JSONObject().put("name", r.optString("OS_NM")).put("category", "주유소")
                .put("extra", "$label ${won}원/L").put("distance", if (m >= 1000) "%.1fkm".format(m / 1000) else "${m.toInt()}m")
                .put("lat", la).put("lng", lo))
        }
        val first = items.getJSONObject(0)
        val card = JSONObject().put("type", "places").put("title", "근처 $label 싼 주유소 ${items.length()}곳")
            .put("subtitle", "오피넷 · 반경 안 가격순").put("items", items)
        return Reply("가장 싼 곳은 ${first.optString("name")}, ${first.optString("extra")}예요. 길안내를 누르면 바로 안내해요.", JSONArray().put(card), listOf(step))
    }

    /** 카카오맵 "○○동 주유소" 목록의 가격(휘발유 1,7xx 등)으로 싼 순 */
    private fun byMap(env: ToolEnv, lat: Double, lon: Double, label: String, step: String): Reply? {
        val area = runCatching { com.kekestudio.kimchi.tools.data.PublicKr.region(env.ctx, lat, lon)?.second }.getOrNull().orEmpty()
        if (area.isBlank()) return null
        val priceRe = Regex(Regex.escape(label) + "\\s*([0-9],?[0-9]{3})")
        val found = LinkedHashMap<String, Pair<Int, JSONObject>>()
        // 동 이름으로 먼저, 적으면 구·시 이름으로 넓힌다
        val names = listOf(area, area.substringBeforeLast(" ", "")).filter { it.isNotBlank() }.distinct()
        for (name in names) {
            runCatching { ToolRegistry.run(env, "map_places", JSONObject().put("query", "$name 주유소").put("sources", "kakao")) }
            for (i in 0 until env.places.length()) {
                val p = env.places.getJSONObject(i)
                val won = priceRe.find(p.optString("extra"))?.groupValues?.get(1)?.replace(",", "")?.toIntOrNull() ?: continue
                if (p.optDouble("lat", 0.0) == 0.0) continue
                found.putIfAbsent(p.optString("name"), won to p)
            }
            if (found.size >= 3) break
        }
        if (found.isEmpty()) return null
        fun km(p: JSONObject): Double { val r = FloatArray(1); android.location.Location.distanceBetween(lat, lon, p.optDouble("lat"), p.optDouble("lng"), r); return r[0] / 1000.0 }
        val items = JSONArray()
        found.values.filter { km(it.second) <= 7.0 }.ifEmpty { found.values.toList() }.sortedBy { it.first }.take(5).forEach { (won, p) ->
            val d = km(p)
            items.put(JSONObject(p.toString()).put("category", "주유소").put("extra", "$label ${"%,d".format(won)}원/L")
                .put("distance", if (d >= 1) "%.1fkm".format(d) else "${(d * 1000).toInt()}m"))
        }
        val first = items.getJSONObject(0)
        val card = JSONObject().put("type", "places").put("title", "근처 $label 싼 주유소 ${items.length()}곳")
            .put("subtitle", "카카오맵 표시 가격 · 가격순").put("items", items)
        return Reply("가장 싼 곳은 ${first.optString("name")}, ${first.optString("extra")}예요. 길안내를 누르면 바로 안내해요.", JSONArray().put(card), listOf(step))
    }

    private fun fetch(env: ToolEnv, x: Double, y: Double, radius: Int, code: String): List<JSONObject> {
        if (com.kekestudio.kimchi.tools.kskill.KSkillTool.OUR.isEmpty()) return emptyList()   // [VVF 포크] 중계 서버 미설정
        val url = com.kekestudio.kimchi.tools.kskill.KSkillTool.OUR + "/v1/opinet/around?x=%.1f&y=%.1f&radius=%d&prodcd=%s&sort=1".format(java.util.Locale.US, x, y, radius, code)
        val out = runCatching { ToolRegistry.run(env, "k_skill", JSONObject().put("action", "get").put("url", url)) }.getOrDefault("")
        if (!out.startsWith("HTTP 200")) return emptyList()
        val oil = runCatching { JSONObject(out.substringAfter("\n")).optJSONObject("RESULT")?.optJSONArray("OIL") }.getOrNull() ?: return emptyList()
        return (0 until oil.length()).map { oil.getJSONObject(it) }.filter { it.optDouble("PRICE", 0.0) > 0 }
    }
}
