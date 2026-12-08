package com.kekestudio.kimchi.tools.wms

import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import org.json.JSONObject

/**
 * [VVF 포크] 창고 WMS 조회 도구 `wms_lookup`(2단계, 읽기만). kind 로 갈래를 고르고 `/api/agent/<path>` 를 GET 해 서버가 준 data JSON 을 AI 에 그대로 넘긴다.
 * 숫자를 여기서 가공하지 않는다(웹 화면과 숫자가 갈라지지 않게, 규칙은 서버 한 곳). 경로·인수는 visionventory-wms 의 docs/agent-api.md 4~8절과 같다.
 * 도구 하나에 kind 를 둔 까닭: AI 에 한 번에 보낼 수 있는 도구가 128개까지라(ToolSchemaTest) 갈래마다 도구를 만들면 넘친다. 쓰기(입고·피킹·출고 확정)는 3단계 `wms_action` 하나로.
 */
class WmsLookupTool : AgentTool {
    override val name = NAME

    /** 갈래: 서버 경로, 진행 표시 아이콘·제목, AI 가 넣는 쿼리 인수, 비었을 때 기본값, 늘 붙이는 고정 쿼리 */
    class Kind(val path: String, val icon: String, val title: String, val params: Set<String>,
               val defaults: Map<String, String> = emptyMap(), val fixed: Map<String, String> = emptyMap())

    companion object {
        const val NAME = "wms_lookup"
        val KINDS: Map<String, Kind> = linkedMapOf(
            "me" to Kind("me", "🏭", "내 창고", emptySet()),
            "stock" to Kind("stock", "📦", "재고", setOf("sku", "location", "q")),
            "asns" to Kind("asns", "🚚", "입고 예정", setOf("status", "date"), mapOf("status" to "pending")),
            // 서버는 assignee=me 만 받고, 담당자 칼럼이 없어 창고 전체를 돌려준다(agent-api.md 6절) → AI 에겐 status 만 열고 assignee 는 고정
            "picks" to Kind("picks", "🧺", "피킹", setOf("status"), fixed = mapOf("assignee" to "me")),
            "alerts" to Kind("notifications", "🔔", "창고 알림", setOf("unread"), mapOf("unread" to "1")),
            "report" to Kind("report", "📊", "처리량", setOf("date")),
        )
        /** 인수 → 쿼리. 빈 인수는 기본값, 그것도 없으면 WmsApi.url 이 뺀다. 모르는 kind 면 null */
        fun query(kind: String, a: JSONObject): Map<String, String>? =
            KINDS[kind]?.let { k -> k.fixed + k.params.associateWith { p -> a.optString(p).ifBlank { k.defaults[p].orEmpty() } } }
    }

    override fun schema(): JSONObject = fn(NAME,
        "창고 WMS 조회(읽기만). kind=stock 재고·로케이션(sku|location|q 중 하나 이상: '1234 재고 몇 개', 'A-03 선반에 뭐 있어', '생수 어디 있어'. 바코드를 찍었으면 q=바코드) · " +
            "asns 입고 예정(status 비면 pending, date=예정일) · picks 피킹 할 일(창고 전체, status 로 좁힘) · alerts 창고 알림(unread 비면 1=안 읽은 것만, 0=전부) · " +
            "report 하루 처리량 입고·피킹·출고 건수(date 비면 오늘) · me 내 계정·역할·창고. 결과 숫자·코드는 그대로 쓸 것. 입고·피킹·출고 확정 같은 쓰기는 아직 없음",
        JSONObject().put("kind", s("me | stock | asns | picks | alerts | report"))
            .put("sku", s("stock: 품목(SKU) 코드(정확히)")).put("location", s("stock: 로케이션(빈) 이름, 예 A-03")).put("q", s("stock: SKU·상품명·바코드 일부"))
            .put("status", s("asns: pending(기본)|in_progress|completed|cancelled · picks: pending|picking")).put("date", s("asns·report: YYYY-MM-DD, 비면 오늘"))
            .put("unread", s("alerts: 1(기본)|0")),
        listOf("kind"))

    override fun label(a: JSONObject): String {
        val k = KINDS[a.optString("kind")] ?: return "🏭 창고 조회"
        return "${k.icon} ${k.title} " + k.params.map { a.optString(it) }.firstOrNull { it.isNotBlank() }.orEmpty()
    }

    override fun run(env: ToolEnv, a: JSONObject): String {
        val kind = a.optString("kind"); val k = KINDS[kind] ?: return "kind 는 " + KINDS.keys.joinToString("·")
        return WmsApi.get(env.ctx, k.path, query(kind, a)!!)
    }
}
