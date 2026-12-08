package com.kekestudio.kimchi.tools.wms

import android.content.Context
import org.json.JSONObject

/**
 * [VVF 포크] 창고 WMS 쓰기(입고·피킹·출고 확정, 3단계). 본문 검증·승인 카드·실행·결과 한 줄은 여기, 화면은 cards/WmsCard.
 * 규칙(visionventory-wms docs/agent-api.md 9~11절·앱 메모): receive·ship 은 늘 확인 카드, pick 은 집은 수량이 남은 수량과 같을 때만 바로.
 * 서버에 멱등 키가 없어 재전송하면 두 번 반영된다 → 응답을 못 받았으면 다시 보내지 않고 조회로 확인한다(카드는 한 번만 누를 수 있게 busy 상태를 둔다).
 */
object WmsAction {
    const val CARD = "wms"
    val WRITES = setOf("receive", "pick", "ship")

    class Spec(val path: String, val icon: String, val title: String, val button: String)
    val SPECS: Map<String, Spec> = mapOf(
        "receive" to Spec("receive", "📥", "입고 확정", "입고 확정"),
        "pick" to Spec("pick", "🧺", "피킹 확정", "피킹 확정"),
        "ship" to Spec("ship", "📤", "출고 확정", "출고 확정"),
    )

    /** AI 인수 → 서버 본문. 빠졌거나 틀리면 failure(까닭) */
    fun body(op: String, a: JSONObject): Result<JSONObject> = runCatching {
        val qty = a.optInt("qty", 0)
        fun opt(o: JSONObject, k: String) = a.optString(k).trim().takeIf { it.isNotEmpty() }?.let { o.put(k, it) } ?: o
        when (op) {
            "receive" -> {
                val id = a.optString("asn_item_id").trim(); require(id.isNotEmpty()) { "asn_item_id 가 필요(wms op=asns 결과의 items[].id)" }
                require(qty > 0) { "qty 는 1 이상" }
                val loc = a.optString("location").trim(); require(loc.isNotEmpty()) { "location(넣을 로케이션)이 필요" }
                opt(opt(JSONObject().put("asn_item_id", id).put("qty", qty).put("location", loc), "lot"), "expiry")
            }
            "pick" -> {
                val id = a.optString("order_item_id").trim(); require(id.isNotEmpty()) { "order_item_id 가 필요(wms op=picks 결과의 items[].id)" }
                require(qty > 0) { "qty 는 1 이상" }
                val mode = a.optString("mode").ifBlank { "add" }; require(mode in setOf("add", "set")) { "mode 는 add|set" }
                JSONObject().put("order_item_id", id).put("qty", qty).put("mode", mode)
            }
            "ship" -> {
                val id = a.optString("order_id").trim(); require(id.isNotEmpty()) { "order_id 가 필요(wms op=picks 결과의 orders[].id)" }
                opt(JSONObject().put("order_id", id), "tracking")
            }
            else -> error("op 는 receive|pick|ship")
        }
    }

    /** 피킹은 집은 수량이 남은 수량과 같으면 확인 없이 바로. remaining 은 AI 가 picks 결과의 quantity-picked_qty 를 넘긴 것(없으면 카드) */
    fun quickPick(op: String, a: JSONObject): Boolean =
        op == "pick" && a.optString("mode").ifBlank { "add" } == "add" && a.optInt("remaining", -1) > 0 && a.optInt("remaining") == a.optInt("qty", 0)

    /** 승인 카드. confirm=true 라 끝까지 모드도 스스로 누르지 않는다(MainActivity 자동 실행 규칙) */
    fun card(op: String, a: JSONObject, body: JSONObject): JSONObject = JSONObject().put("type", CARD).put("confirm", true).put("op", op).put("body", body)
        .put("name", a.optString("product_name")).put("code", a.optString("code"))

    fun title(c: JSONObject): String = SPECS[c.optString("op")]?.let { "${it.icon} ${it.title}" } ?: "🏭 창고 작업"

    /** 카드 본문: 사람이 눌러도 되는지 보는 것만(품목·수량·로케이션·송장) */
    fun detail(c: JSONObject): String {
        val b = c.optJSONObject("body") ?: JSONObject()
        val what = listOf(c.optString("code"), c.optString("name")).filter { it.isNotBlank() }.joinToString(" · ")
        fun has(k: String) = b.optString(k).let { it.isNotEmpty() && it != "null" }
        return when (c.optString("op")) {
            "receive" -> listOf(what, "${b.optInt("qty")}개 → ${b.optString("location")}",
                if (has("lot")) "로트 ${b.optString("lot")}" else "", if (has("expiry")) "유통기한 ${b.optString("expiry")}" else "")
            "pick" -> listOf(what, if (b.optString("mode") == "set") "집은 수량을 ${b.optInt("qty")}개로" else "${b.optInt("qty")}개 집음")
            "ship" -> listOf(what, if (has("tracking")) "송장 ${b.optString("tracking")}" else "송장 없이 출고")
            else -> emptyList()
        }.filter { it.isNotBlank() }.joinToString("\n")
    }

    /** 카드에서 눌렀을 때. 네트워크를 타므로 메인 스레드에서 부르지 않는다 */
    fun execute(ctx: Context, c: JSONObject): String {
        val s = SPECS[c.optString("op")] ?: return "모르는 작업"
        return resultLine(c.optString("op"), WmsApi.post(ctx, s.path, c.optJSONObject("body") ?: JSONObject()))
    }

    /** 성공·실패 판정(카드 색·재시도 버튼). 서버 오류·연결 실패는 WmsApi 가 "오류"·"WMS" 로 시작하는 글을 준다 */
    fun failed(result: String) = result.startsWith("오류") || result.startsWith("WMS") || result.startsWith("HTTP")

    /** 서버 결과(WmsApi.render 글) → 사람이 읽을 한 줄. 오류 글은 그대로 */
    fun resultLine(op: String, text: String): String {
        val d = runCatching { JSONObject(text) }.getOrNull() ?: return text
        fun str(o: JSONObject?, k: String) = o?.optString(k).orEmpty().takeIf { it != "null" }.orEmpty()
        return when (op) {
            "receive" -> {
                val inv = d.optJSONObject("inventory"); val item = d.optJSONObject("asn_item")
                "입고 ${inv?.optInt("moved") ?: d.optJSONObject("body")?.optInt("qty") ?: 0}개 완료" +
                    (inv?.let { " · ${str(it, "location")} 가용 ${it.optInt("onhand_stock")}" } ?: "") +
                    (item?.let { " · 받은 ${it.optInt("received_qty")}/${it.optInt("expected_qty")}" } ?: "") +
                    str(inv, "warning").takeIf { it.isNotEmpty() }?.let { " · 주의 $it" }.orEmpty()
            }
            "pick" -> {
                val item = d.optJSONObject("order_item")
                (item?.let { "피킹 ${it.optInt("picked_qty")}/${it.optInt("quantity")}" } ?: "피킹 완료") + (if (d.optBoolean("all_picked")) " · 전 품목 완료 → 포장" else "")
            }
            "ship" -> "출고 완료" + str(d.optJSONObject("order"), "order_number").takeIf { it.isNotEmpty() }?.let { " · $it" }.orEmpty() +
                str(d, "tracking").takeIf { it.isNotEmpty() }?.let { " · 송장 $it" }.orEmpty()
            else -> text.take(200)
        }
    }
}
