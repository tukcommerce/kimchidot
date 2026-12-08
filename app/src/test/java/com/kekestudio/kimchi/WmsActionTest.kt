package com.kekestudio.kimchi

import com.kekestudio.kimchi.tools.wms.WmsAction
import com.kekestudio.kimchi.tools.wms.WmsTool
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

/** [VVF 포크] 창고 쓰기(입고·피킹·출고): 본문 검증, 바로 처리 조건, 승인 카드 모양, 결과 한 줄 */
class WmsActionTest {
    @Test fun receiveBodyNeedsItemQtyLocation() {
        assertTrue(WmsAction.body("receive", JSONObject().put("qty", 5).put("location", "A-01")).exceptionOrNull()!!.message!!.contains("asn_item_id"))
        assertTrue(WmsAction.body("receive", JSONObject().put("asn_item_id", "e1").put("qty", 0).put("location", "A-01")).exceptionOrNull()!!.message!!.contains("qty"))
        assertTrue(WmsAction.body("receive", JSONObject().put("asn_item_id", "e1").put("qty", 5)).exceptionOrNull()!!.message!!.contains("location"))
        val b = WmsAction.body("receive", JSONObject().put("asn_item_id", " e1 ").put("qty", 5).put("location", "A-01").put("lot", "").put("expiry", "2027-06-30")).getOrThrow()
        assertEquals("e1", b.getString("asn_item_id")); assertEquals(5, b.getInt("qty")); assertEquals("A-01", b.getString("location")); assertEquals("2027-06-30", b.getString("expiry"))
        assertFalse(b.has("lot")); assertEquals(4, b.length())   // 빈 lot 은 안 보낸다
    }

    @Test fun pickAndShipBodies() {
        val p = WmsAction.body("pick", JSONObject().put("order_item_id", "i1").put("qty", 2)).getOrThrow()
        assertEquals("i1", p.getString("order_item_id")); assertEquals(2, p.getInt("qty")); assertEquals("add", p.getString("mode")); assertEquals(3, p.length())
        assertTrue(WmsAction.body("pick", JSONObject().put("order_item_id", "i1").put("qty", 2).put("mode", "replace")).isFailure)
        assertEquals("""{"order_id":"o1"}""", WmsAction.body("ship", JSONObject().put("order_id", "o1")).getOrThrow().toString())
        val sh = WmsAction.body("ship", JSONObject().put("order_id", "o1").put("tracking", "CJ-1")).getOrThrow()
        assertEquals("o1", sh.getString("order_id")); assertEquals("CJ-1", sh.getString("tracking")); assertEquals(2, sh.length())
        assertTrue(WmsAction.body("delete", JSONObject()).isFailure)
    }

    @Test fun quickPickOnlyWhenQtyEqualsRemaining() {
        assertTrue(WmsAction.quickPick("pick", JSONObject().put("qty", 3).put("remaining", 3)))
        assertFalse(WmsAction.quickPick("pick", JSONObject().put("qty", 2).put("remaining", 3)))   // 수량 불일치 → 카드
        assertFalse(WmsAction.quickPick("pick", JSONObject().put("qty", 3)))                       // remaining 모름 → 카드
        assertFalse(WmsAction.quickPick("pick", JSONObject().put("qty", 3).put("remaining", 3).put("mode", "set")))
        assertFalse(WmsAction.quickPick("receive", JSONObject().put("qty", 3).put("remaining", 3)))   // 입고는 늘 카드
    }

    @Test fun cardIsConfirmOnlyAndReadable() {
        val a = JSONObject().put("op", "receive").put("asn_item_id", "e1").put("qty", 5).put("location", "A-01").put("lot", "L-26").put("product_name", "물건 A").put("code", "SKU-001")
        val c = WmsAction.card("receive", a, WmsAction.body("receive", a).getOrThrow())
        assertEquals("wms", c.getString("type")); assertTrue(c.getBoolean("confirm"))   // 끝까지 모드도 스스로 누르지 않는다
        assertEquals("📥 입고 확정", WmsAction.title(c))
        assertEquals("SKU-001 · 물건 A\n5개 → A-01\n로트 L-26", WmsAction.detail(c))
        val ship = WmsAction.card("ship", JSONObject().put("code", "ORD-002"), WmsAction.body("ship", JSONObject().put("order_id", "o2")).getOrThrow())
        assertEquals("ORD-002\n송장 없이 출고", WmsAction.detail(ship))
        assertEquals("🏭 창고 작업", WmsAction.title(JSONObject()))
    }

    @Test fun resultLines() {
        assertEquals("입고 5개 완료 · A-01 가용 55 · 받은 5/20", WmsAction.resultLine("receive",
            """{"asn_item":{"expected_qty":20,"received_qty":5},"inventory":{"location":"A-01","moved":5,"onhand_stock":55,"warning":null}}"""))
        assertEquals("피킹 2/3", WmsAction.resultLine("pick", """{"order_item":{"quantity":3,"picked_qty":2},"all_picked":false}"""))
        assertEquals("피킹 3/3 · 전 품목 완료 → 포장", WmsAction.resultLine("pick", """{"order_item":{"quantity":3,"picked_qty":3},"all_picked":true}"""))
        assertEquals("출고 완료 · ORD-002 · 송장 CJ-1", WmsAction.resultLine("ship", """{"order":{"order_number":"ORD-002","status":"shipped"},"tracking":"CJ-1"}"""))
        assertEquals("오류(HTTP 409 INVALID_TRANSITION): packing 이 아님", WmsAction.resultLine("ship", "오류(HTTP 409 INVALID_TRANSITION): packing 이 아님"))
        assertTrue(WmsAction.failed("오류(HTTP 409 X): y")); assertTrue(WmsAction.failed("WMS 서버 연결 실패: timeout")); assertFalse(WmsAction.failed("출고 완료"))
    }

    @Test fun toolLabelsWrites() {
        val t = WmsTool()
        assertEquals("📥 입고 확정 SKU-001 5개", t.label(JSONObject().put("op", "receive").put("code", "SKU-001").put("qty", 5)))
        assertEquals("📤 출고 확정 ORD-002", t.label(JSONObject().put("op", "ship").put("code", "ORD-002")))
        assertEquals("📦 재고 A-03", t.label(JSONObject().put("op", "stock").put("location", "A-03")))
    }
}
