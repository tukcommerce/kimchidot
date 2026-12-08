package com.kekestudio.kimchi.tools.wms

import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONObject

/**
 * [VVF 포크] 창고 WMS 도구 `wms` 하나. op 로 조회(me·stock·asns·picks·alerts·report, 2단계)와 쓰기(receive·pick·ship, 3단계)를 가른다.
 * 조회는 `/api/agent/<path>` GET 결과 data JSON 을 AI 에 그대로(숫자 가공 없음, 규칙은 서버 한 곳). 쓰기는 WmsAction: 확인 카드를 내고 사용자가 누를 때만 서버에 보낸다.
 * 도구 하나에 op 를 둔 까닭: AI 에 한 번에 보낼 수 있는 도구가 128개까지라(ToolSchemaTest) 갈래마다 도구를 만들면 넘친다.
 * 경로·인수·응답은 visionventory-wms 의 docs/agent-api.md 와 같다.
 */
class WmsTool : AgentTool {
    override val name = NAME

    /** 조회 갈래: 서버 경로, 진행 표시 아이콘·제목, AI 가 넣는 쿼리 인수, 비었을 때 기본값, 늘 붙이는 고정 쿼리 */
    class Kind(val path: String, val icon: String, val title: String, val params: Set<String>,
               val defaults: Map<String, String> = emptyMap(), val fixed: Map<String, String> = emptyMap())

    companion object {
        const val NAME = "wms"
        val KINDS: Map<String, Kind> = linkedMapOf(
            "me" to Kind("me", "🏭", "내 창고", emptySet()),
            "stock" to Kind("stock", "📦", "재고", setOf("sku", "location", "q")),
            "asns" to Kind("asns", "🚚", "입고 예정", setOf("status", "date"), mapOf("status" to "pending")),
            // 서버는 assignee=me 만 받고, 담당자 칼럼이 없어 창고 전체를 돌려준다(agent-api.md 6절) → AI 에겐 status 만 열고 assignee 는 고정
            "picks" to Kind("picks", "🧺", "피킹", setOf("status"), fixed = mapOf("assignee" to "me")),
            "alerts" to Kind("notifications", "🔔", "창고 알림", setOf("unread"), mapOf("unread" to "1")),
            "report" to Kind("report", "📊", "처리량", setOf("date")),
        )
        /** 조회 인수 → 쿼리. 빈 인수는 기본값, 그것도 없으면 WmsApi.url 이 뺀다. 모르는 op 면 null */
        fun query(op: String, a: JSONObject): Map<String, String>? =
            KINDS[op]?.let { k -> k.fixed + k.params.associateWith { p -> a.optString(p).ifBlank { k.defaults[p].orEmpty() } } }

        private fun int(desc: String) = JSONObject().put("type", "integer").put("description", desc)
    }

    override fun schema(): JSONObject = fn(NAME,
        "창고 WMS. 조회 op: stock 재고·로케이션(sku|location|q 중 하나 이상: '1234 재고 몇 개', 'A-03 선반에 뭐 있어', '생수 어디 있어'. 바코드를 찍었으면 q=바코드) · " +
            "asns 입고 예정(status 비면 pending, date=예정일) · picks 피킹 할 일(창고 전체, status 로 좁힘) · alerts 창고 알림(unread 비면 1=안 읽은 것만) · " +
            "report 하루 처리량(date 비면 오늘) · me 내 계정·역할·창고. " +
            "쓰기 op(확인 카드가 나오고 사용자가 누를 때 서버에 반영): receive 입고 확정(asn_item_id=asns 결과 items[].id, qty, location, lot?, expiry?) · " +
            "pick 피킹 확정(order_item_id=picks 결과 items[].id, qty, mode add|set; remaining=남은 수량(quantity-picked_qty)을 함께 주면 qty 와 같을 때 확인 없이 바로) · " +
            "ship 출고 확정(order_id=picks 결과 orders[].id, tracking?; 주문이 packing 일 때만). 쓰기에는 product_name·code(SKU·주문번호)를 넣어 카드에 보일 것. 결과 숫자·코드는 그대로 쓸 것",
        JSONObject().put("op", s("me | stock | asns | picks | alerts | report | receive | pick | ship"))
            .put("sku", s("stock: 품목(SKU) 코드(정확히)")).put("location", s("stock: 로케이션(빈) 이름 · receive: 넣을 로케이션, 예 A-03")).put("q", s("stock: SKU·상품명·바코드 일부"))
            .put("status", s("asns: pending(기본)|in_progress|completed|cancelled · picks: pending|picking")).put("date", s("asns·report: YYYY-MM-DD, 비면 오늘"))
            .put("unread", s("alerts: 1(기본)|0"))
            .put("asn_item_id", s("receive: 입고 품목 id")).put("order_item_id", s("pick: 주문 품목 id")).put("order_id", s("ship: 주문 id"))
            .put("qty", int("receive·pick: 수량(1 이상)")).put("mode", s("pick: add(기본, 더 집음)|set(이 값으로)")).put("remaining", int("pick: 남은 수량(quantity-picked_qty)"))
            .put("lot", s("receive: 로트 번호")).put("expiry", s("receive: 유통기한 YYYY-MM-DD")).put("tracking", s("ship: 송장 번호"))
            .put("product_name", s("쓰기: 카드에 보일 상품명")).put("code", s("쓰기: 카드에 보일 SKU 또는 주문번호")),
        listOf("op"))

    override fun label(a: JSONObject): String {
        val op = a.optString("op")
        WmsAction.SPECS[op]?.let { return "${it.icon} ${it.title} " + a.optString("code").ifBlank { a.optString("product_name") } + (if (a.has("qty")) " ${a.optInt("qty")}개" else "") }
        val k = KINDS[op] ?: return "🏭 창고 조회"
        return "${k.icon} ${k.title} " + k.params.map { a.optString(it) }.firstOrNull { it.isNotBlank() }.orEmpty()
    }

    override fun run(env: ToolEnv, a: JSONObject): String {
        val op = a.optString("op")
        if (op in WmsAction.WRITES) return write(env, op, a)
        val k = KINDS[op] ?: return "op 는 " + (KINDS.keys + WmsAction.WRITES).joinToString("·")
        return WmsApi.get(env.ctx, k.path, query(op, a)!!)
    }

    private fun write(env: ToolEnv, op: String, a: JSONObject): String {
        if (!WmsApi.connected(env.ctx)) return WmsApi.NOT_CONNECTED
        val body = WmsAction.body(op, a).getOrElse { return "인수 오류: ${it.message}" }
        if (WmsAction.quickPick(op, a)) return WmsAction.resultLine(op, WmsApi.post(env.ctx, "pick", body))
        if (env.cards.length() >= 3) return "카드는 3개까지만"
        env.cards.put(WmsAction.card(op, a, body))
        return "확인 카드를 냈음(사용자가 '${WmsAction.SPECS[op]!!.button}'을 누르면 서버에 반영됨). 답은 한 줄로: 무엇을 몇 개 어디에 처리할지 말하고 카드를 눌러 달라고 할 것. 같은 일로 다시 부르지 말 것"
    }
}
