package com.kekestudio.kimchi

import com.kekestudio.kimchi.tools.briefing.BriefParts
import com.kekestudio.kimchi.tools.gifticon.Gifticons
import com.kekestudio.kimchi.tools.kakao.KakaoRooms
import com.kekestudio.kimchi.tools.ledger.PayParser
import com.kekestudio.kimchi.tools.spam.SpamCheck
import com.kekestudio.kimchi.tools.transit.Transit
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Locale

class GifticonParseTest {
    private val kakao = """
        카카오톡 선물하기
        스타벅스
        아이스 카페 아메리카노 T
        교환처 스타벅스
        유효기간 2026.12.31
        1234 5678 9012
    """.trimIndent()

    @Test fun expiryDots() = assertEquals("2026-12-31", Gifticons.parseExpiry(kakao))
    @Test fun expiryKorean() = assertEquals("2027-01-05", Gifticons.parseExpiry("사용기한 : 2027년 1월 5일까지"))
    @Test fun expiryRangeTakesLater() = assertEquals("2027-11-11", Gifticons.parseExpiry("유효기간 2026.11.12 ~ 2027.11.11"))
    @Test fun expiryAfterKeywordOnly() = assertEquals("2026-12-20", Gifticons.parseExpiry("주문일 2026-11-01\n교환기한 2026-12-20"))
    @Test fun expiryUntil() = assertEquals("2026-12-24", Gifticons.parseExpiry("2026/12/24 까지 사용 가능"))
    @Test fun expiryShortYear() = assertEquals("2026-03-09", Gifticons.parseExpiry("유효기간 26.03.09"))
    @Test fun expiryNone() = assertNull(Gifticons.parseExpiry("스타벅스 아메리카노"))
    @Test fun expiryBadDate() = assertNull(Gifticons.parseExpiry("유효기간 2026.13.40"))
    @Test fun brand() { assertEquals("스타벅스", Gifticons.parseBrand(kakao)); assertEquals("스타벅스", Gifticons.parseBrand("스벅")) }
    @Test fun brandShortEnglish() { assertEquals("CU", Gifticons.parseBrand("CU 모바일상품권 5천원")); assertNull(Gifticons.parseBrand("coupon discount")) }
    @Test fun brandBaskin() = assertEquals("배스킨라빈스", Gifticons.parseBrand("베라 파인트"))
    @Test fun code() = assertEquals("123456789012", Gifticons.parseCode(kakao))
    @Test fun item() = assertEquals("아이스 카페 아메리카노 T", Gifticons.parseItem(kakao, "스타벅스"))
    @Test fun daysLeft() {
        val now = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.KOREA).parse("2026-12-28 23:00")!!.time
        assertEquals(3, Gifticons.daysLeft("2026-12-31", now))
        assertEquals(-1, Gifticons.daysLeft("2026-12-27", now))
        assertEquals(9999, Gifticons.daysLeft("", now))
    }
    @Test fun matchesAlias() {
        val o = JSONObject().put("brand", "스타벅스").put("item", "아메리카노")
        assertTrue(Gifticons.matches(o, "스벅")); assertTrue(Gifticons.matches(o, "아메리카노")); assertFalse(Gifticons.matches(o, "투썸"))
    }
}

class PayParserTest {
    @Test fun shinhanOneLine() {
        val p = PayParser.parse("[Web발신]\n신한카드(1234)승인 홍*동 12,500원(일시불)11/12 13:45 배달의민족 누적1,234,000원")!!
        assertEquals("신한카드", p.card); assertEquals(12500L, p.amount); assertEquals("배달의민족", p.merchant)
        assertEquals("승인", p.kind); assertEquals("11/12 13:45", p.time); assertEquals("배달", p.category)
    }
    @Test fun kbMultiLine() {
        val p = PayParser.parse("[Web발신]\nKB국민카드1*2*승인\n홍*동님\n32,000원 일시불\n11/12 18:20\n쿠팡이츠\n누적1,500,000원")!!
        assertEquals("KB국민카드", p.card); assertEquals(32000L, p.amount); assertEquals("쿠팡이츠", p.merchant); assertEquals("배달", p.category)
    }
    @Test fun samsungCafe() {
        val p = PayParser.parse("삼성카드 승인 홍길동 8,900원 일시불 11/12 09:10 스타벅스")!!
        assertEquals("삼성카드", p.card); assertEquals("스타벅스", p.merchant); assertEquals("카페", p.category)
    }
    @Test fun hyundaiConvenience() {
        val p = PayParser.parse("[현대카드]승인 홍*동 15,000원 일시불 11/12 12:00 GS25역삼점 누적 300,000원")!!
        assertEquals("현대카드", p.card); assertEquals("GS25역삼점", p.merchant); assertEquals("편의점", p.category)
    }
    @Test fun installment() {
        val p = PayParser.parse("롯데카드 승인 1,290,000원 3개월 11/03 20:11 쿠팡")!!
        assertEquals(1290000L, p.amount); assertEquals("쿠팡", p.merchant); assertEquals("쇼핑", p.category)
    }
    @Test fun cancelIsNegative() {
        val p = PayParser.parse("신한카드(1234)승인취소 홍*동 12,500원 11/12 14:00 배달의민족")!!
        assertEquals("취소", p.kind); assertEquals(-12500L, p.amount)
    }
    @Test fun bankWithdraw() {
        val p = PayParser.parse("[카카오뱅크] 홍*동(1234) 11/12 10:00 출금 50,000원 김철수 잔액 1,000,000원")!!
        assertEquals("카카오뱅크", p.card); assertEquals("출금", p.kind); assertEquals("김철수", p.merchant); assertEquals(50000L, p.amount)
    }
    @Test fun ignoresAdsAndOtp() {
        assertNull(PayParser.parse("[Web발신] 신한카드 인증번호 [123456]"))
        assertNull(PayParser.parse("(광고) 삼성카드 10,000원 할인 이벤트 수신거부 080"))
        assertNull(PayParser.parse("엄마 저녁 뭐 먹어?"))
        assertNull(PayParser.parse("현대카드 11월 결제 예정 금액 320,000원"))
    }
    @Test fun summary() {
        val l = listOf(
            PayParser.parse("신한카드 승인 12,500원 11/12 13:45 배달의민족")!!,
            PayParser.parse("신한카드 승인 20,000원 11/13 19:00 요기요")!!,
            PayParser.parse("삼성카드 승인 4,500원 11/13 09:00 스타벅스")!!,
            PayParser.parse("신한카드 승인취소 12,500원 11/12 14:00 배달의민족")!!,
        )
        val s = PayParser.summarize(l)
        assertTrue(s, s.startsWith("합계 24,500원 · 3건"))
        assertTrue(s, s.contains("배달 20,000원")); assertTrue(s, s.contains("카페 4,500원")); assertTrue(s, s.contains("취소 1건"))
    }
}

class ToolRouterTest {
    private val R = com.kekestudio.kimchi.tools.ToolRouter
    private val all = com.kekestudio.kimchi.tools.ToolRegistry.all.map { it.name }
    private fun pick(t: String, pb: String = "") = R.pick(t, pb, all)
    @Test fun coreAndGroupsExist() {
        // 적어 둔 도구 이름이 실제로 있는 것이어야 한다(오타 방지)
        assertTrue("CORE 에 없는 도구: " + (R.CORE - all.toSet()), all.containsAll(R.CORE))
        listOf("홍대 맛집 찾아 줘" to "map_places", "오늘 날씨 어때" to "weather", "에어팟 최저가 찾아 줘" to "search_all_malls", "엄마한테 문자 보내 줘" to "sms_read",
            "병원에 전화해서 예약해 줘" to "ai_call_now", "내일 3시 치과 일정 넣어 줘" to "schedule_list", "넷플릭스 볼 만한 영화" to "movie_reco", "이 유튜브 요약해 줘" to "youtube_transcript",
            "이번 달 쓴 돈 정리해 줘" to "spending", "분리수거 날 알려 줘" to "trash_day", "지금 나오는 노래 뭐야" to "phone_more", "강남역 가는 길" to "route_find", "택배 어디쯤이야" to "parcel_track")
            .forEach { (t, tool) -> assertTrue("'$t' 에 $tool 이 없음", tool in pick(t)) }
    }
    @Test fun sendsFarFewerTools() {
        assertTrue(pick("안녕").size <= 25); assertTrue(pick("오늘 날씨 어때").size <= 30); assertTrue(pick("홍대 파스타 맛집 찾아 줘").size <= 40)
        assertFalse("movie_reco" in pick("홍대 맛집 찾아 줘"))
    }
    @Test fun playbookToolsAreIncluded() {
        val p = pick("해 줘", "memory_list 로 날짜 → lunar_to_solar 로 변환 → hometax yearend 조회")
        assertTrue("lunar_to_solar" in p); assertTrue("hometax" in p); assertFalse("movie_reco" in p)
    }
    @Test fun everyToolIsReachable() {
        // 어느 분야에도 없는 도구는 more_tools 로만 닿는다. 그런 도구가 너무 많으면 안 된다
        val covered = R.CORE + all.filter { n -> listOf("사 줘 쇼핑 가격 택배 맛집 근처 길 버스 예약 문자 카톡 전화 친구 일정 알람 날씨 영화 유튜브 가수 노래 메일 블로그 요약 가계부 구독 세금 청약 쓰레기 학교 약 사진 파일 기프티콘 스킬 로그인 취향").any { t -> n in pick(t) } }
        assertTrue("닿지 않는 도구: " + (all.toSet() - covered), (all.toSet() - covered).size <= 4)
    }
}

class PlaceMergeTest {
    private val M = com.kekestudio.kimchi.tools.map.MapPlacesTool
    private fun arr(vararg o: JSONObject) = JSONArray().apply { o.forEach { put(it) } }
    private fun pl(name: String, rating: String = "", reviews: String = "") = JSONObject().put("name", name).apply { if (rating.isNotEmpty()) put("rating", rating); if (reviews.isNotEmpty()) put("reviews", reviews) }
    @Test fun sameShop() {
        assertTrue(M.same("일선 인계점", "일선인계점")); assertTrue(M.same("이토 이자카야", "이토이자카야 인계점")); assertFalse(M.same("이토", "이토이자카야"))   // 너무 짧은 이름은 품는 것만으로 같다고 보지 않는다
        assertFalse(M.same("스타벅스 홍대역점", "스타벅스 합정점")); assertFalse(M.same("", "가게"))
    }
    @Test fun mergesThreeSourcesAndRanks() {
        val got = linkedMapOf(
            "카카오" to arr(pl("야키토리잔잔 나혜석본점", "4.8", "395").put("lat", 37.26).put("phone", "0312345678"), pl("훈성", "4.1", "20")),
            "네이버" to arr(pl("야키토리잔잔 나혜석본점").put("open", "영업 종료"), pl("모미지 수원인계점")),
            "구글" to arr(pl("야키토리 잔잔 나혜석본점", "4.7", "247"), pl("훈성", "4.3", "11")))
        val m = M.merge(got)
        assertEquals(3, m.length())
        val top = m.getJSONObject(0)
        assertEquals("야키토리잔잔 나혜석본점", top.getString("name")); assertEquals("카카오·네이버·구글", top.getString("sources"))
        assertEquals("카카오 4.8(395) · 구글 4.7(247)", top.getString("extra")); assertEquals("4.7", top.getString("rating")); assertEquals(37.26, top.getDouble("lat"), 0.001); assertEquals("영업 종료", top.getString("open"))
        assertEquals("훈성", m.getJSONObject(1).getString("name")); assertEquals("카카오·구글", m.getJSONObject(1).getString("sources"))
        assertEquals("네이버", m.getJSONObject(2).getString("sources")); assertFalse(top.has("_rv")); assertEquals(1, top.getInt("id"))
    }
}

class ShopTest {
    // 2026-11-16 은 월요일
    private val p = JSONObject().put("name", "홍대 헤어").put("kind", "미용실").put("open", "10:00").put("close", "20:00").put("closed", "일").put("slot", 30).put("cap", 1)
        .put("menu", "커트 30분 20000원\n펌 120분 80000원")
    private fun b(date: String, time: String, menu: String = "커트", number: String = "01011112222", status: String = "ok", id: String = "b1") =
        JSONObject().put("id", id).put("number", number).put("date", date).put("time", time).put("menu", menu).put("status", status).put("people", 1)
    private fun ask(intent: String, date: String = "", time: String = "", menu: String = "", missing: String = "", reply: String = "확정 문구") = Shop.Ask(intent, date, time, 1, menu, "김민수", missing, reply)

    @Test fun menuParsing() {
        val m = Shop.menu("커트 30분 20,000원\n\n펌 120분 80000원\n상담")
        assertEquals(listOf("커트", "펌", "상담"), m.map { it.name }); assertEquals(30, m[0].min); assertEquals(20000, m[0].price); assertEquals(0, m[2].min)
    }
    @Test fun whichTextsAreBookings() {
        assertTrue(Shop.wants("내일 2시 커트 예약 되나요?", "01012345678", false))
        assertFalse(Shop.wants("안녕하세요", "01012345678", false)); assertTrue(Shop.wants("안녕하세요", "01012345678", true))   // 이야기 중이면 받는다
        assertFalse(Shop.wants("[Web발신] 인증번호 123456", "01012345678", true)); assertFalse(Shop.wants("(광고) 예약 할인", "01012345678", false))
        assertFalse(Shop.wants("예약 문의", "15881234", false)); assertFalse(Shop.wants("예약 문의", "0212345678", false))   // 대표 번호·유선은 받지 않는다
        assertTrue(Shop.wants("예약 취소할게요", "+821012345678", false))
    }
    @Test fun slotRules() {
        val none = emptyList<JSONObject>()
        assertEquals(null, Shop.why(p, none, "2026-11-16", "14:00", "커트", 1, "2026-11-14", 600))
        assertTrue(Shop.why(p, none, "2026-11-15", "14:00", "커트", 1, "2026-11-14", 600)!!.startsWith("휴무"))          // 일요일
        assertTrue(Shop.why(p, none, "2026-11-16", "09:00", "커트", 1, "2026-11-14", 600)!!.startsWith("영업시간"))
        assertTrue(Shop.why(p, none, "2026-11-16", "19:00", "펌", 1, "2026-11-14", 600)!!.startsWith("영업시간"))         // 펌 2시간은 닫는 시각을 넘음
        assertEquals("지난 시각", Shop.why(p, none, "2026-11-14", "09:30", "커트", 1, "2026-11-14", 600))
        // 14:00 펌(2시간)이 있으면 14:30·15:30 커트는 안 되고 16:00 은 된다
        val has = listOf(b("2026-11-16", "14:00", "펌"))
        assertEquals("예약이 찼음", Shop.why(p, has, "2026-11-16", "14:30", "커트", 1, "2026-11-14", 600)); assertEquals("예약이 찼음", Shop.why(p, has, "2026-11-16", "15:30", "커트", 1, "2026-11-14", 600))
        assertEquals(null, Shop.why(p, has, "2026-11-16", "16:00", "커트", 1, "2026-11-14", 600)); assertEquals(null, Shop.why(p, has, "2026-11-16", "13:30", "커트", 1, "2026-11-14", 600))
        assertEquals(null, Shop.why(p, listOf(b("2026-11-16", "14:00", status = "cancel")), "2026-11-16", "14:00", "커트", 1, "2026-11-14", 600))   // 취소된 예약은 자리를 막지 않는다
        // 같은 시간에 2팀 받는 가게
        assertEquals(null, Shop.why(JSONObject(p.toString()).put("cap", 2), listOf(b("2026-11-16", "14:00")), "2026-11-16", "14:00", "커트", 1, "2026-11-14", 600))
    }
    @Test fun freeSlotsNearTheWish() {
        val has = listOf(b("2026-11-16", "14:00", "펌"))
        assertEquals(listOf("13:00", "13:30", "16:00"), Shop.free(p, has, "2026-11-16", "커트", 1, "2026-11-14", 600, near = "14:30"))
    }
    @Test fun decisions() {
        val has = listOf(b("2026-11-16", "14:00", "펌", number = "01099998888"))
        val ok = Shop.decide(p, has, "01011112222", ask("book", "2026-11-16", "16:00", "커트"), "2026-11-14", 600)
        assertEquals("book", ok.act); assertEquals("확정 문구", ok.reply)
        val full = Shop.decide(p, has, "01011112222", ask("book", "2026-11-16", "14:30", "커트"), "2026-11-14", 600)
        assertEquals("none", full.act); assertTrue(full.reply.contains("예약이 찼습니다")); assertTrue(full.reply.contains("오후 4시"))   // AI 가 확정이라 써도 앱이 막고 대안을 준다
        val closed = Shop.decide(p, has, "01011112222", ask("book", "2026-11-15", "14:00", "커트"), "2026-11-14", 600)
        assertEquals("none", closed.act); assertTrue(closed.reply.contains("쉬는 날"))
        val miss = Shop.decide(p, has, "01011112222", ask("book", "2026-11-16", "", "커트", missing = "시각", reply = "몇 시가 좋으세요?"), "2026-11-14", 600)
        assertEquals("none", miss.act); assertEquals("몇 시가 좋으세요?", miss.reply)
        assertEquals("none", Shop.decide(p, has, "01011112222", ask("cancel"), "2026-11-14", 600).act)   // 예약이 없는 손님의 취소
        val mine = has + b("2026-11-17", "11:00", number = "01011112222", id = "b9")
        val cancel = Shop.decide(p, mine, "01011112222", ask("cancel"), "2026-11-14", 600); assertEquals("cancel", cancel.act); assertEquals("b9", cancel.bookingId); assertTrue(cancel.reply.contains("11월 17일(화)"))
        val change = Shop.decide(p, mine, "010-1111-2222", ask("change", "2026-11-17", "11:30", "커트"), "2026-11-14", 600); assertEquals("change", change.act); assertEquals("b9", change.bookingId)
        assertEquals("", Shop.decide(p, has, "01011112222", ask("other", reply = ""), "2026-11-14", 600).reply)
    }
    @Test fun doesNotAskPeopleAtAHairShop() {
        val d = Shop.decide(p, emptyList(), "01011112222", ask("book", "2026-11-16", "14:00", "커트", missing = "인원", reply = "인원은 몇 분인가요?"), "2026-11-14", 600)
        assertEquals("book", d.act); assertEquals("11월 16일(월) 오후 2시 커트 예약되었습니다. 감사합니다.", d.reply)
        // 식당은 인원을 물어야 한다
        val r = JSONObject(p.toString()).put("kind", "식당·카페")
        assertEquals("none", Shop.decide(r, emptyList(), "01011112222", ask("book", "2026-11-16", "14:00", "", missing = "인원", reply = "몇 분이세요?"), "2026-11-14", 600).act)
    }
    @Test fun parseAndReminders() {
        val a = Shop.parse("여기요 {\"intent\":\"book\",\"date\":\"2026-11-16\",\"time\":\"14:00\",\"people\":2,\"menu\":\"커트\",\"name\":\"\",\"missing\":\"\",\"reply\":\"네\"} 끝")!!
        assertEquals("book", a.intent); assertEquals(2, a.people); assertEquals(null, Shop.parse("JSON 아님"))
        val due = Shop.dueReminders(listOf(b("2026-11-15", "14:00"), b("2026-11-15", "15:00", status = "req"), b("2026-11-15", "16:00").put("reminded", true), b("2026-11-16", "14:00")), "2026-11-15")
        assertEquals(1, due.size)
        assertTrue(Shop.remindText(p, b("2026-11-15", "14:00")).contains("내일 오후 2시")); assertTrue(Shop.remindText(p, b("2026-11-15", "14:00")).startsWith("[홍대 헤어]"))
        assertEquals("14:00 · 손님 2222 · 커트", Shop.line(b("2026-11-15", "14:00")))
    }
}

class AndroidFeaturesTest {
    @Test fun shareShortcutPressesTheMatchingButton() {
        val shop = Share.card("https://zigzag.kr/catalog/products/1", false)
        assertEquals("값 내리거나 재입고되면 알림", Share.quickPick(shop, "sh_watch")!!.label); assertEquals(null, Share.quickPick(shop, "sh_cal")); assertEquals(null, Share.quickPick(shop, null))
        assertEquals("세 줄 요약", Share.quickPick(Share.card("https://youtu.be/x", false), "sh_sum")!!.label)
        assertEquals("일정에 넣기", Share.quickPick(Share.imageCard("11월 20일 오후 2시", emptyList()), "sh_cal")!!.label)
    }
    @Test fun screenTextIsTidied() {
        val t = com.kekestudio.kimchi.assist.ScreenText
        assertEquals("오버핏 후드\n39,000원", t.tidy(listOf("오버핏  후드", "39,000원", "오버핏 후드", " ", "a")))
        assertEquals("https://zigzag.kr/p/1\n오버핏 후드", t.compose("https://zigzag.kr/p/1", "오버핏 후드")); assertEquals("글만", t.compose("", "글만"))
        assertEquals(Share.Kind.SHOP, Share.classify(t.compose("https://zigzag.kr/catalog/products/1", "오버핏 후드 39,000원"), false))
    }
    @Test fun callLogLines() {
        val r = com.kekestudio.kimchi.tools.phone.CallLogTool.Row("01012345678", "", android.provider.CallLog.Calls.MISSED_TYPE, 0L, 0L)
        val line = com.kekestudio.kimchi.tools.phone.CallLogTool.format(listOf(r))
        assertTrue(line.contains("놓침")); assertTrue(line.contains("모르는 번호 01012345678"))
        assertEquals("(해당하는 통화 기록 없음)", com.kekestudio.kimchi.tools.phone.CallLogTool.format(emptyList()))
    }
    @Test fun nowPlayingLine() =
        assertEquals("밤편지 · 아이유 — 멜론 · 재생 중", com.kekestudio.kimchi.tools.phone.NowPlayingTool.line("밤편지", "아이유", null, "멜론", true))
    @Test fun spamCallOnlyWhenWorthIt() {
        assertTrue(SpamScreen.worth(11, false, "위험 · 대출 권유")); assertTrue(SpamScreen.worth(10, false, "주의"))
        assertFalse(SpamScreen.worth(11, true, "위험")); assertFalse(SpamScreen.worth(11, false, "신고 없음")); assertFalse(SpamScreen.worth(4, false, "위험"))
    }
    @Test fun geocodeParse() {
        assertEquals(37.5571 to 126.9236, com.kekestudio.kimchi.tools.phone.ArriveTool.parse("""{"documents":[{"x":"126.9236","y":"37.5571"}]}"""))
        assertEquals(null, com.kekestudio.kimchi.tools.phone.ArriveTool.parse("""{"documents":[]}""")); assertEquals(null, com.kekestudio.kimchi.tools.phone.ArriveTool.parse("오류"))
    }
    @Test fun workNoticeText() { assertEquals("일하는 중", WorkNotice.title(" ")); assertEquals("45초째", WorkNotice.sub(45)); assertEquals("2분 5초째", WorkNotice.sub(125)) }
}

class LocalReadTest {
    private fun w(t: String, c: List<String> = emptyList()) = com.kekestudio.kimchi.phone.LocalRead.what(t, c)
    @Test fun captureKinds() {
        assertEquals(com.kekestudio.kimchi.phone.LocalRead.What.PARCEL, w("[CJ대한통운] 운송장번호 123456789012 고객님의 상품이 배송 출발"))
        assertEquals(com.kekestudio.kimchi.phone.LocalRead.What.RECEIPT, w("스타벅스 홍대입구역점\n아메리카노 4,500\n합계 9,000\n카드승인"))
        assertEquals(com.kekestudio.kimchi.phone.LocalRead.What.COUPON, w("아이스 아메리카노 T 교환권\n유효기간 2026.12.31", listOf("1234567890123")))
        assertEquals(com.kekestudio.kimchi.phone.LocalRead.What.SCHEDULE, w("학부모 총회 안내\n11월 20일(금) 오후 2시 본관 강당"))
        assertEquals(com.kekestudio.kimchi.phone.LocalRead.What.SCHEDULE, w("예약이 확정되었습니다 2026-11-21 19:00 명동교자"))
        assertEquals(com.kekestudio.kimchi.phone.LocalRead.What.OTHER, w("오버핏 후드 화이트"))
    }
    @Test fun imageCardPicksButton() {
        assertEquals("일정에 넣기", Share.imageCard("11월 20일(금) 오후 2시 총회", emptyList()).main!!.label)
        assertEquals("도착하면 알림", Share.imageCard("운송장번호 123456789012 배송 출발", emptyList()).main!!.label)
        assertEquals("가계부에 넣기", Share.imageCard("합계 12,000 카드승인", emptyList()).main!!.label)
        assertEquals(null, Share.imageCard("", emptyList()).main)
        assertTrue(Share.imageCard("11월 20일 2시", emptyList()).main!!.ask.contains("[폰이 읽은 글자]"))
    }
}

class ShareTest {
    private fun k(t: String, img: Boolean = false) = Share.classify(t, img)
    @Test fun kinds() {
        assertEquals(Share.Kind.SHOP, k("오버핏 후드 https://zigzag.kr/catalog/products/123456 지그재그에서 보기"))
        assertEquals(Share.Kind.SHOP, k("https://www.coupang.com/vp/products/9749250492?itemId=1"))
        assertEquals(Share.Kind.SHOP, k("https://m.smartstore.naver.com/shop/products/1"))
        assertEquals(Share.Kind.YOUTUBE, k("https://youtu.be/dQw4w9WgXcQ?si=x")); assertEquals(Share.Kind.YOUTUBE, k("https://m.youtube.com/watch?v=1"))
        assertEquals(Share.Kind.TICKET, k("https://tickets.interpark.com/goods/25001234"))
        assertEquals(Share.Kind.PARCEL, k("[CJ대한통운] 운송장번호 123456789012 배송 출발")); assertEquals(Share.Kind.PARCEL, k("https://tracker.delivery/#/kr.cjlogistics/1"))
        assertEquals(Share.Kind.PAGE, k("기사 제목 https://n.news.naver.com/article/001/0001"))
        assertEquals(Share.Kind.IMAGE, k("", true)); assertEquals(Share.Kind.IMAGE, k("https://zigzag.kr/x", true))
        assertEquals(Share.Kind.TEXT, k("내일 3시에 치과"))
    }
    @Test fun urlAndHost() {
        assertEquals("https://zigzag.kr/a/1", Share.url("이거 봐 https://zigzag.kr/a/1.")); assertEquals(null, Share.url("주소 없음"))
        assertEquals("coupang.com", Share.host("https://www.coupang.com/vp")); assertEquals("smartstore.naver.com", Share.host("https://m.smartstore.naver.com/x"))
    }
    @Test fun cardsFollowTheRules() {
        for (t in listOf("https://zigzag.kr/catalog/products/1", "https://youtu.be/x", "https://tickets.interpark.com/goods/1", "운송장 123456789012", "https://n.news.naver.com/a", "내일 3시에 치과")) {
            val c = Share.card(t, false)
            assertTrue(c.small.size <= 3); assertTrue(c.title.isNotBlank())
            (listOfNotNull(c.main) + c.small).forEach { assertTrue(it.label.length <= 16) }   // 버튼 글은 짧게
        }
        // 읽기만 하는 일은 바로 시작, 남기는 일은 눌러야 한다
        assertTrue(Share.card("https://youtu.be/x", false).auto!!.now); assertEquals(null, Share.card("https://zigzag.kr/catalog/products/1", false).auto)
        assertFalse(Share.card("https://zigzag.kr/catalog/products/1", false).main!!.now)
        assertEquals("일정에 넣기", Share.card("", true).main!!.label)
    }
    @Test fun resultWord() {
        assertEquals("지켜보는 중", Share.word("값 내리거나 재입고되면 알림", true)); assertEquals("넣었어요", Share.word("일정에 넣기", true)); assertEquals("못 했어요", Share.word("일정에 넣기", false))
    }
}

class ModalNoteTest {
    @Test fun noteListsTextAndButtons() {
        val n = Browser.modalNote("""{"text":"첫 구매 쿠폰을 받으세요","buttons":["쿠폰 받기","닫기"]}""")
        assertTrue(n.startsWith("[화면을 가리는 팝업] \"첫 구매 쿠폰을 받으세요\" · 버튼: 쿠폰 받기, 닫기")); assertTrue(n.contains("[팝업 대처]"))
    }
    @Test fun emptyWhenNoModal() { assertEquals("", Browser.modalNote("")); assertEquals("", Browser.modalNote("없음")) }
    // [VVF 포크] 중계 서버 주소는 Hosts.KSKILL(기본 빈칸). 빈칸이면 k_skill get 자체가 꺼지므로 브라우저 우회 판정도 없다
    @Test fun kakaoPlaceSearchGoesToBrowserButGeocodeStays() {
        val k = com.kekestudio.kimchi.tools.kskill.KSkillTool
        if (k.OUR.isEmpty()) { assertEquals(null, k.kakaoByBrowser("https://kskill.example/v1/kakao-map/search?q=x")); return }
        assertTrue(k.kakaoByBrowser("${k.OUR}/v1/kakao-map/search?q=x")!!.contains("map_places"))
        assertEquals(null, k.kakaoByBrowser("${k.OUR}/v1/kakao-local/geocode?query=x"))
        assertEquals(null, k.kakaoByBrowser("${k.OUR}/v1/kakao-mobility/directions?a=1"))
        assertEquals(null, k.kakaoByBrowser("${k.OUR}/v1/fine-dust/report"))
    }
    @Test fun signsTheEncodedAddress() {
        val k = com.kekestudio.kimchi.tools.kskill.KSkillTool
        assertEquals("/v1/parking-lots/search?q=%EC%88%98%EC%9B%90%20%EC%8B%A0%EB%8F%99", k.signPath("https://kskill.gimchi.app/v1/parking-lots/search?q=수원 신동"))
        assertEquals("/v1/fine-dust/report?x=1", k.signPath("https://kskill.gimchi.app/v1/fine-dust/report?x=1")); assertEquals("/health", k.signPath("https://kskill.gimchi.app/health"))
    }
    @Test fun oldProxyAddressGoesToOurs() =
        assertEquals(com.kekestudio.kimchi.tools.kskill.KSkillTool.OUR + "/v1/fine-dust/report?x=1", com.kekestudio.kimchi.tools.kskill.KSkillTool.ours("https://k-skill-proxy.nomadamas.org/v1/fine-dust/report?x=1"))
}

class PolishTest {
    private fun cards(vararg t: String) = JSONArray().apply { t.forEach { put(JSONObject().put("type", it)) } }
    @Test fun shortTextUntouched() { val c = cards("info"); assertEquals("지금 11°C에 비 와요.", Agent.polish("지금 11°C에 비 와요.", c)); assertEquals(1, c.length()) }
    @Test fun longTextWithCardCutBySentenceKeepsSource() {
        val long = "비트코인 9,374만 9,000원으로 2.94% 내렸고, 뉴스는 12주 최저·ETF 자금 유출 쪽이에요. 지켜볼게요: 관심 종목에 담아서 ±3% 넘게 움직이면 알려드릴게요. 그리고 내일 아침에도 한 번 더 확인해서 정리해 드릴게요.\n출처: 25분 전 수집 · 업비트"
        val r = Agent.polish(long, cards("info", "links"))
        assertTrue(r.lines().first().length <= 118); assertTrue(r.startsWith("비트코인 9,374만")); assertTrue(r.endsWith("출처: 25분 전 수집 · 업비트"))
    }
    @Test fun innerNamesAreRemoved() {
        assertEquals("실거래가 찾았어요.", Agent.polish("k-skill로 실거래가 찾았어요.", JSONArray()))
        assertEquals("공공 자료 봤어요", Agent.polish("공공 자료(K-skill) 봤어요", JSONArray()))
        assertEquals("주유소 가격이에요", Agent.polish("k_skill 도구로 주유소 가격이에요", JSONArray()))
        assertEquals("오늘 날씨 맑아요", Agent.polish("오늘 날씨 맑아요", JSONArray()))
    }
    @Test fun longTextWithoutCardKept() { val t = "가".repeat(300); assertEquals(t, Agent.polish(t, JSONArray())) }
    @Test fun yesNoQuestionGetsChoices() {
        val c = cards("products"); Agent.polish("다이소엔 본체는 없어요. 쿠팡으로 다시 찾아볼까요?", c)
        assertEquals("choices", c.getJSONObject(1).getString("type")); assertEquals("쿠팡으로 다시 찾아볼까요?", c.getJSONObject(1).getString("question"))
    }
    @Test fun openQuestionOrExistingChoicesLeftAlone() {
        val a = cards("info"); Agent.polish("몇 시로 할까요?", a); assertEquals(1, a.length())
        val b = cards("choices"); Agent.polish("어느 걸 끊을까요?", b); assertEquals(1, b.length())
        val c = cards("places"); Agent.polish("여기로 할까요?", c); assertEquals(1, c.length())
    }
}

class ProductImagesTest {
    @Test fun noThumbnailFromAnUnrelatedEarlierPage() {
        ProductImages.remember("""{"page":"https://test.example/p/12345","product":"상품 A","image":"https://test.example/a.jpg","items":[]}""")
        val unrelated = JSONObject().put("title", "고유 제목 Z").put("url", "https://other.example/87654")
        ProductImages.fill(unrelated)
        assertEquals("", unrelated.optString("image"))
    }
    @Test fun explicitKreamLookupDoesNotCaptureOtherIntents() {
        val mall = com.kekestudio.kimchi.tools.shop.SearchAllMallsTool
        assertEquals("크림" to "나이키 덩크 로우", mall.explicitPriceQuery("크림에서 나이키 덩크 로우 가격 알려줘"))
        assertEquals("다나와" to "갤럭시 버즈3 프로", mall.explicitPriceQuery("다나와에서 갤럭시 버즈3 프로 최저가 알려줘"))
        assertEquals("11번가" to "USB-C 케이블", mall.explicitPriceQuery("11번가에서 USB-C 케이블 싼 거 찾아줘"))
        assertTrue(mall.modelMatches("갤럭시 버즈3 프로", "삼성전자 갤럭시 버즈3 프로 SM-R630N"))
        assertFalse(mall.modelMatches("갤럭시 버즈3 프로", "삼성전자 갤럭시 버즈4 프로"))
        assertFalse(mall.modelMatches("갤럭시 버즈3 프로", "삼성전자 갤럭시 버즈3"))
        assertFalse(ProductImages.isPhoto("http://c.m.011st.com/MW/img/product/no_image_100.gif"))
        assertFalse(ProductImages.isPhoto("https://img.danawa.com/new/tour/img/logo/sns_danawa.jpg"))
        assertNull(mall.explicitPriceQuery("크림에서 나이키 가격 떨어지면 알려줘"))
        assertNull(mall.explicitPriceQuery("크림에서 나이키 가격 보고 장바구니에 넣어줘"))
    }

    @Test fun startsFashionCartOnlyForAnExplicitFirstItem() {
        val shop = com.kekestudio.kimchi.tools.shop.SearchAllMallsTool
        assertEquals("지그재그" to "스트라이프 셔츠", shop.firstCartQuery("지그재그에서 스트라이프 셔츠 검색해서 첫 번째 상품을 열고 사이즈를 골라 장바구니에 담아줘"))
        assertNull(shop.firstCartQuery("지그재그에서 스트라이프 셔츠 중 저렴한 걸 골라 장바구니에 담아줘"))
        assertTrue(shop.isFashionProduct("에이블리", "https://m.a-bly.com/goods/5728227"))
        assertFalse(shop.isFashionProduct("에이블리", "https://m.a-bly.com/search/search-result?query=셔츠"))
        assertFalse(shop.isFashionProduct("지그재그", "https://another.example/catalog/products/123"))
    }

    @Test fun recognizesOnlyUnfilteredNearbyMapRequests() {
        val map = com.kekestudio.kimchi.tools.map.MapPlacesTool
        assertTrue(map.isSimpleNearbyMap("江南駅の近くの薬局を地図で見せて"))
        assertTrue(map.isSimpleNearbyMap("강남역 주변 카페를 지도로 보여 줘"))
        assertTrue(map.isSimpleNearbyMap("Show pharmacies near Gangnam Station on a map"))
        assertTrue(map.isSimpleNearbyMap("在地圖上顯示江南站附近的藥局"))
        assertFalse(map.isSimpleNearbyMap("江南駅の近くの営業中の薬局を地図で見せて"))
        assertFalse(map.isSimpleNearbyMap("강남역 주변 카페를 지도로 보여 주고 예약해 줘"))
    }

    @Test fun translatesAnEnglishMapReplyForJapaneseReaders() {
        assertTrue(Lang.needsTranslation("Here are the pharmacies near Gangnam Station.", "ja"))
        assertFalse(Lang.needsTranslation("江南駅の近くにある薬局です。", "ja"))
        assertFalse(Lang.needsTranslation("Here are the pharmacies near Gangnam Station.", "en"))
    }

    @Test fun remembersArrayAndProductsShapes() {
        ProductImages.remember("""[{"title":"사진 시험 상품 하나","url":"https://a.test/1","image":"https://img.test/1.jpg"}]""")
        ProductImages.remember("""{"products":[{"title":"사진 시험 상품 둘","url":"https://a.test/2","image":"https://img.test/2.jpg"}]}""")
        val a = JSONObject().put("title", "줄인 이름").put("url", "https://a.test/1"); ProductImages.fill(a)
        val b = JSONObject().put("title", "줄인 이름 둘").put("url", "https://a.test/2"); ProductImages.fill(b)
        assertEquals("https://img.test/1.jpg", a.optString("image")); assertEquals("https://img.test/2.jpg", b.optString("image"))
    }
    @Test fun matchesWhenTrackingParamsDroppedOrTitleShortened() {
        ProductImages.remember("""{"items":[{"title":"Apple 에어팟 프로 2 액티브 노이즈 캔슬링 블루투스 이어폰 중고 C타입 화이트 세트","url":"https://www.coupang.com/vp/products/9677340915?itemId=1&vendorItemId=2&q=abc&rank=3","image":"https://img.test/c.jpg"},
            {"title":"삼성 갤럭시 버즈3 프로 화이트 정품","url":"https://shop.test/search?q=1","image":"https://img.test/s.jpg"}]}""")
        val a = JSONObject().put("title", "다른 이름").put("url", "https://www.coupang.com/vp/products/9677340915?itemId=1"); ProductImages.fill(a)
        assertEquals("https://img.test/c.jpg", a.optString("image"))
        val b = JSONObject().put("title", "Apple 에어팟 프로 2 C타입 중고 세트").put("url", "https://cr.shopping.test/adcr?x=1"); ProductImages.fill(b)
        assertEquals("https://img.test/c.jpg", b.optString("image"))
        val c = JSONObject().put("title", "소니 헤드폰 블랙").put("url", "https://none.test/x"); ProductImages.fill(c)
        assertEquals("", c.optString("image"))
    }
}

class FoundLineTest {
    @Test fun pageTitle() = assertEquals("네이버 호텔", Agent.found("browser_open", "URL: https://hotels.naver.com\n제목: 네이버 호텔\n--- 본문 ---\nNaver"))
    @Test fun valueLine() = assertEquals("2026 년: 2026-04-21 (화)", Agent.found("lunar_to_solar", "음력 3월 5일의 양력 날짜\n2026 년: 2026-04-21 (화)"))
    @Test fun hidesInstructionsAndErrors() {
        assertEquals("", Agent.found("messenger_read", "메신저 연결이 꺼져 있음. 사용자에게 연결을 켜 달라고 할 것"))
        assertEquals("", Agent.found("web_read", "오류: timeout")); assertEquals("", Agent.found("browser_click", "눌렀음: 3번"))
        assertEquals("", Agent.found("taste_get", "신발: 270"))   // 부탁과 상관없는 내 취향 값
    }
}

class KakaoTest {
    @Test fun convNameGroupUsesConversationTitle() = assertEquals("가족방", Messengers.convName("com.kakao.talk", "가족방", "엄마", null))
    @Test fun convNameKakaoSubText() = assertEquals("회사 동기", Messengers.convName("com.kakao.talk", null, "김민수", "회사 동기"))
    @Test fun convNameKakaoUnreadSubTextIgnored() = assertEquals("김민수", Messengers.convName("com.kakao.talk", null, "김민수", "3개의 안 읽은 메시지"))
    @Test fun convNameOneToOne() = assertEquals("김민수", Messengers.convName("com.kakao.talk", null, "김민수", ""))
    @Test fun convNameOtherAppIgnoresSubText() = assertEquals("dev", Messengers.convName("com.Slack", null, "dev", "워크스페이스"))

    @Test fun appNameAliases() {
        assertEquals("슬랙", Messengers.normApp("Slack")); assertEquals("슬랙", Messengers.normApp(" 슬랙 "))
        assertEquals("인스타", Messengers.normApp("인스타 DM")); assertEquals("카톡", Messengers.normApp("카카오톡"))
        assertEquals("왓츠앱 비즈니스", Messengers.normApp("왓츠앱 비즈니스")); assertEquals("왓츠앱", Messengers.normApp("WhatsApp"))
    }
    @Test fun replyKeyIgnoresHashCaseSpace() {
        val keys = listOf("슬랙|#Dev  Team", "슬랙|general", "카톡|가족방")
        assertEquals("슬랙|#Dev  Team", Messengers.matchKey(keys, "Slack", "dev team"))
        assertEquals("슬랙|general", Messengers.matchKey(keys, "슬랙", "#general"))
        assertEquals(null, Messengers.matchKey(keys, "슬랙", "가족방"))   // 다른 앱의 방
        assertEquals(null, Messengers.matchKey(keys, "카톡", "가족"))     // 이름 일부만 같으면 보내지 않는다
    }
    @Test fun mergeKeepsEveryBundledMessageOnce() {
        val log = JSONArray()
        val first = listOf(Triple("a", "배포했어요", 10L), Triple("b", "확인", 20L))
        assertEquals(2, Messengers.merge(log, "슬랙", "dev", first, 99))
        // 같은 알림이 한 줄 늘어 다시 올라옴 → 새 것만
        assertEquals(1, Messengers.merge(log, "슬랙", "dev", first + Triple("b", "확인", 30L), 99))
        // 다른 대화가 사이에 끼어도 겹쳐 쌓이지 않는다
        assertEquals(1, Messengers.merge(log, "슬랙", "general", listOf(Triple("c", "점심?", 40L)), 99))
        assertEquals(0, Messengers.merge(log, "슬랙", "dev", first, 99))
        assertEquals(4, log.length()); assertEquals(30L, log.getJSONObject(2).getLong("at"))
    }
    @Test fun mergeWithoutTimeComparesLastOfConversation() {
        val log = JSONArray()
        assertEquals(1, Messengers.merge(log, "슬랙", "dev", listOf(Triple("a", "ㅇㅇ", 0L)), 5))
        assertEquals(0, Messengers.merge(log, "슬랙", "dev", listOf(Triple("a", "ㅇㅇ", 0L)), 6))
        assertEquals(1, Messengers.merge(log, "슬랙", "dev", listOf(Triple("a", "네", 0L)), 7))
        assertEquals(1, Messengers.merge(log, "슬랙", "dev", listOf(Triple("a", "ㅇㅇ", 0L)), 8))
        assertEquals(5L, log.getJSONObject(0).getLong("at"))
    }
    @Test fun mergeCapsAt200() {
        val log = JSONArray()
        Messengers.merge(log, "슬랙", "dev", (1..230).map { Triple("a", "m$it", it.toLong()) }, 0)
        assertEquals(200, log.length()); assertEquals("m31", log.getJSONObject(0).getString("text"))
    }

    private fun m(conv: String, from: String, text: String, at: Long, app: String = "카톡") =
        JSONObject().put("app", app).put("conv", conv).put("from", from).put("text", text).put("at", at)

    @Test fun groupByRoomRecentFirst() {
        val log = JSONArray().put(m("가족방", "엄마", "저녁 7시", 100)).put(m("김민수", "김민수", "내일 봐", 200))
            .put(m("가족방", "아빠", "늦어", 300)).put(m("dev", "a", "slack", 400, "슬랙"))
        val r = KakaoRooms.group(log, 0, "")
        assertEquals(listOf("가족방", "김민수"), r.map { it.name })
        assertEquals(2, r[0].count); assertTrue(KakaoRooms.isGroup(r[0])); assertFalse(KakaoRooms.isGroup(r[1]))
    }
    @Test fun groupSinceAndQuery() {
        val log = JSONArray().put(m("가족방", "엄마", "저녁 7시", 100)).put(m("동기방", "철수", "회식 장소", 500))
        assertEquals(listOf("동기방"), KakaoRooms.group(log, 200, "").map { it.name })
        assertEquals(listOf("가족방"), KakaoRooms.group(log, 0, "저녁").map { it.name })
    }
}

class TransitTest {
    private val favs = JSONArray()
        .put(JSONObject().put("label", "회사 가는 버스").put("stop", "역삼역 정류장").put("route", "146").put("kind", "bus"))
        .put(JSONObject().put("label", "집 가는 지하철").put("stop", "강남역").put("route", "2호선").put("kind", "subway"))

    @Test fun resolveLabel() = assertEquals("146", Transit.resolve(favs, "회사 가는 버스")!!.optString("route"))
    @Test fun resolveLoose() = assertEquals("146", Transit.resolve(favs, "출근 회사 버스 언제 와")!!.optString("route"))
    @Test fun resolveHome() = assertEquals("강남역", Transit.resolve(favs, "집")!!.optString("stop"))
    @Test fun resolveNone() = assertNull(Transit.resolve(favs, "부산역"))
    @Test fun kind() { assertEquals("subway", Transit.kindOf("강남역", "")); assertEquals("bus", Transit.kindOf("강남역 정류장", "")); assertEquals("bus", Transit.kindOf("국기원", "")) }
    @Test fun station() { assertEquals("강남", Transit.stationName("강남역 2호선")); assertEquals("서울", Transit.stationName("서울역")) }
    @Test fun parseSubway() {
        val j = """{"realtimeArrivalList":[
          {"subwayId":"1002","updnLine":"내선","trainLineNm":"성수행 - 역삼방면","barvlDt":"125","arvlMsg2":"전역 도착","btrainSttus":"일반"},
          {"subwayId":"1077","updnLine":"하행","trainLineNm":"광교행 - 양재방면","barvlDt":"0","arvlMsg2":"곧 도착","btrainSttus":""}]}"""
        val all = Transit.parseSubway(j)
        assertEquals(2, all.size)
        assertEquals("2호선 성수행 - 역삼방면 · 2분 5초 (전역 도착)", all[0])
        assertEquals("신분당선 광교행 - 양재방면 · 곧 도착", all[1])
        assertEquals(1, Transit.parseSubway(j, "신분당").size)
        assertEquals(1, Transit.parseSubway(j, dir = "역삼").size)
        assertTrue(Transit.parseSubway("{\"status\":500}").isEmpty())
    }
    @Test fun openLinkApps() {
        val all = { _: String -> true }; val none = { _: String -> false }
        assertEquals("app:com.kakao.bus", Transit.openLink("bus", "역삼역", "", "", all).second)
        assertEquals("app:com.kakao.metro", Transit.openLink("subway", "강남역", "", "", all).second)
        assertTrue(Transit.openLink("bus", "역삼역", "", "", { it == Transit.PKG_MAP }).second.startsWith("kakaomap://search?q="))
        assertTrue(Transit.openLink("subway", "강남역", "", "", none).second.startsWith("https://m.map.kakao.com/actions/searchView?q="))
        val r = Transit.openLink("route", "", "강남역", "판교역", none)
        assertTrue(r.second, r.second.startsWith("https://map.kakao.com/?sName=") && r.second.contains("eName="))
        assertTrue(r.first.contains("강남역 → 판교역"))
    }
    @Test fun arrivalLinesKakaoStyle() {
        val page = "강남역 2호선\n성수행 3분 후 (2정거장 전)\n신도림행 곧 도착\n첫차 05:30 막차 00:52\n지도 보기"
        val l = Transit.arrivalLines(page)
        assertEquals(3, l.size); assertTrue(l.any { it.contains("막차") })
    }
    @Test fun arrivalLines() {
        val page = "역삼역 정류장\n146 3분 20초 2번째 전\n341 곧 도착\n블로그 버스 10분 후기\n지도"
        val l = Transit.arrivalLines(page, "341")
        assertEquals("341 곧 도착", l[0]); assertEquals(2, l.size)
    }
}

class BriefPartsTest {
    @Test fun pm10() { assertEquals("좋음", BriefParts.pm10Grade(30.0)); assertEquals("보통", BriefParts.pm10Grade(31.0)); assertEquals("나쁨", BriefParts.pm10Grade(120.0)); assertEquals("매우나쁨", BriefParts.pm10Grade(151.0)) }
    @Test fun pm25() { assertEquals("좋음", BriefParts.pm25Grade(15.0)); assertEquals("보통", BriefParts.pm25Grade(28.6)); assertEquals("나쁨", BriefParts.pm25Grade(50.0)); assertEquals("매우나쁨", BriefParts.pm25Grade(80.0)) }
    @Test fun worse() { assertEquals("나쁨", BriefParts.worse("보통", "나쁨")); assertEquals("나쁨", BriefParts.worse("나쁨", "좋음")) }
    @Test fun umbrella() {
        assertTrue(BriefParts.umbrella(60, "흐림")); assertTrue(BriefParts.umbrella(10, "현재 위치 지금 12°C, 비")); assertFalse(BriefParts.umbrella(20, "맑음"))
    }
    @Test fun rainProbFromWeatherText() {
        val w = "현재 위치 지금 12.0°C(체감 10.0°C), 흐림, 바람 5km/h\n2026-11-12: 8.0~15.0°C, 비, 비 확률 70%\n2026-11-13: 5.0~12.0°C, 맑음, 비 확률 10%\n"
        assertEquals(70, BriefParts.rainProbToday(w)); assertEquals(-1, BriefParts.rainProbToday("날씨 없음"))
    }
}

class SpamCheckTest {
    @Test fun format() {
        assertEquals("010-1234-5678", SpamCheck.format("01012345678")); assertEquals("02-123-4567", SpamCheck.format("021234567"))
        assertEquals("02-1234-5678", SpamCheck.format("02-1234-5678")); assertEquals("1588-5000", SpamCheck.format("15885000"))
        assertEquals("010-1234-5678", SpamCheck.format("+82 10-1234-5678")); assertEquals("031-123-4567", SpamCheck.format("0311234567"))
    }
    @Test fun loanSpam() {
        val page = "070-1234-5678 스팸 신고 12건 대출 광고 전화입니다. 저금리 대환대출 권유, 받지 마세요"
        val r = SpamCheck.analyze("07012345678", page)
        assertEquals(12, r.reports); assertTrue(r.kinds.contains("대출 광고")); assertTrue(r.verdict, r.verdict.startsWith("주의"))
        assertTrue(r.line(), r.line().contains("대출 광고") && r.line().contains("신고 12건"))
    }
    @Test fun phishing() {
        val r = SpamCheck.analyze("01099998888", "010-9999-8888 검찰청 사칭 보이스피싱 신고 3건")
        assertTrue(r.verdict, r.verdict.startsWith("위험"))
    }
    @Test fun official() {
        val r = SpamCheck.analyze("15885000", "1588-5000 번호 조회 결과 - 1588-5000은 공식 확인된 번호입니다. 우리은행 공식 고객센터 대표번호이며, 이 번호를 사칭한 보이스피싱·스미싱에 주의해야 합니다.")
        assertEquals("공식 번호로 보임", r.verdict); assertTrue(r.kinds.isEmpty())
    }
    @Test fun noInfo() {
        assertEquals("정보 없음", SpamCheck.analyze("01011112222", "검색 결과가 없습니다 다른 글 대출 광고").verdict)
    }
}
