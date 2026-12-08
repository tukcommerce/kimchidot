package com.kekestudio.kimchi

import com.kekestudio.kimchi.tools.ToolRegistry
import com.kekestudio.kimchi.tools.ToolRouter
import com.kekestudio.kimchi.tools.wms.WmsApi
import com.kekestudio.kimchi.tools.wms.WmsLookupTool
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

/** [VVF 포크] 창고 WMS 클라이언트·조회 도구: 주소 모양, 응답 봉투 해석, 토큰 갱신 시점, 등록·라우팅, kind 별 쿼리 */
class WmsTest {
    @Test fun baseIsNormalized() {
        assertEquals("", WmsApi.normalizeBase("  "))
        assertEquals("https://wms.example.com", WmsApi.normalizeBase(" wms.example.com/ "))
        assertEquals("http://10.0.0.5:3000", WmsApi.normalizeBase("http://10.0.0.5:3000/"))
    }

    @Test fun urlGoesUnderApiAgentAndDropsBlankParams() {
        assertEquals("https://wms.example.com/api/agent/stock?sku=A-1", WmsApi.url("wms.example.com/", "stock", mapOf("sku" to "A-1", "location" to "", "q" to " ")))
        assertEquals("https://wms.example.com/api/agent/me", WmsApi.url("https://wms.example.com", "/me/"))
        assertEquals("https://wms.example.com/api/agent/stock?q=%EC%83%9D%EC%88%98", WmsApi.url("https://wms.example.com", "stock", mapOf("q" to "생수")))
    }

    @Test fun renderUnwrapsEnvelope() {
        assertTrue(WmsApi.render("""{"ok":true,"data":{"sku":"A","qty":3}}""", 200).contains("\"qty\": 3"))
        assertEquals("(결과 없음)", WmsApi.render("""{"ok":true,"data":[]}""", 200))
        assertEquals("(결과 없음)", WmsApi.render("""{"ok":true}""", 200))
        assertEquals("오류(HTTP 403): 다른 창고 자원", WmsApi.render("""{"ok":false,"error":"다른 창고 자원"}""", 403))
        assertEquals("오류(HTTP 404 NOT_FOUND): 없는 SKU", WmsApi.render("""{"ok":false,"error":{"code":"NOT_FOUND","message":"없는 SKU"}}""", 404))
        assertTrue(WmsApi.render("<html>Bad Gateway</html>", 502).startsWith("HTTP 502: <html>"))
        assertTrue(WmsApi.render("""{"ok":true,"data":{"big":"${"x".repeat(9000)}"}}""", 200).endsWith("다시 조회할 것)"))
    }

    @Test fun refreshOneMinuteBeforeExpiry() {
        val now = 1_000_000_000_000L
        assertFalse(WmsApi.needsRefresh(0, now))
        assertFalse(WmsApi.needsRefresh(now + 5 * 60_000, now))
        assertTrue(WmsApi.needsRefresh(now + 30_000, now))
        assertTrue(WmsApi.needsRefresh(now - 1, now))
    }

    @Test fun registeredAndRoutedByWarehouseWords() {
        assertTrue(ToolRegistry.names.contains("wms_lookup"))
        assertTrue(ToolRouter.pick("SKU 1234 재고 몇 개야", "", ToolRegistry.names).contains("wms_lookup"))
        assertTrue(ToolRouter.pick("A-03 선반에 뭐 있어", "", ToolRegistry.names).contains("wms_lookup"))
        assertTrue(ToolRouter.pick("오늘 입고 예정 뭐야", "", ToolRegistry.names).contains("wms_lookup"))
        assertFalse(ToolRouter.pick("내일 날씨 어때", "", ToolRegistry.names).contains("wms_lookup"))
    }

    @Test fun kindQueryUsesDefaults() {
        assertEquals(mapOf("assignee" to "me", "status" to ""), WmsLookupTool.query("picks", JSONObject()))   // 서버는 assignee=me 만 받는다
        assertEquals(mapOf("assignee" to "me", "status" to "picking"), WmsLookupTool.query("picks", JSONObject().put("assignee", "all").put("status", "picking")))   // AI 가 all 을 넣어도 me
        assertEquals(mapOf("status" to "pending", "date" to "2026-12-09"), WmsLookupTool.query("asns", JSONObject().put("date", "2026-12-09")))
        assertEquals(mapOf("unread" to "1"), WmsLookupTool.query("alerts", JSONObject()))
        assertEquals(emptyMap<String, String>(), WmsLookupTool.query("me", JSONObject()))
        assertNull(WmsLookupTool.query("nope", JSONObject()))
        assertEquals("notifications", WmsLookupTool.KINDS["alerts"]!!.path)   // 서버 경로는 /api/agent/notifications
    }

    @Test fun schemaAndLabel() {
        val t = WmsLookupTool(); val sch = t.schema()
        assertEquals("wms_lookup", sch.getString("name"))
        val p = sch.getJSONObject("parameters")
        assertEquals(setOf("kind", "sku", "location", "q", "status", "date", "unread"), p.getJSONObject("properties").keys().asSequence().toSet())
        assertEquals("kind", p.getJSONArray("required").getString(0))
        assertEquals("📦 재고 A-03", t.label(JSONObject().put("kind", "stock").put("location", "A-03")))
        assertEquals("🏭 창고 조회", t.label(JSONObject()))
    }
}
