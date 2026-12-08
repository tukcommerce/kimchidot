package com.kekestudio.kimchi

import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** 가짜 판매처 화면으로: 주문목록 → 주문 찾기 → 사유 → 다음 → 승인 창 → 접수 확인. 실제 주문·환불은 없다. */
@RunWith(AndroidJUnit4::class)
class OrderCancelFlowTest {
    @Test fun findsOrderAndCancelsAfterOneApproval() = exercise(decline = false)
    @Test fun decliningKeepsTheOrder() = exercise(decline = true)
    /** 실제 쿠팡 주문목록 모양: 목록엔 '배송 · 주문 관리'만 있고 취소는 그 안 화면에 있다 */
    @Test fun coupangStyleListGoesThroughManagePage() = exercise(decline = false, managed = true)

    private fun exercise(decline: Boolean, managed: Boolean = false) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val previous = Browser.web
        val active = Browser.uiActive
        val workers = Executors.newSingleThreadExecutor()
        val list = """<meta name="viewport" content="width=device-width"><main><h1>주문목록</h1>
            <div class="order"><div>2026. 11. 19 주문</div><div>다른 상품 사이다 1개 · 배송중</div><a href="#">배송조회</a></div>
            <div class="order"><div>2026. 11. 19 주문</div><div>검수용 콜라 6캔 · 결제완료 · 5,000원</div>
              <a href="https://mc.coupang.com/test-cancel">주문취소</a></div></main>"""
        val managedList = """<meta name="viewport" content="width=device-width"><main>
            <div><div>2026. 11. 18</div><div><div>배송완료</div><div>어제(목) 도착</div><div class="goods-bundle"><div>검수용 콜라 오리지널 한 상자 4,890 원 1개</div><div><button onclick="location.href='https://mc.coupang.com/test-done'">배송 · 주문 관리</button></div></div></div></div>
            <div><div>2026. 11. 20</div><div><div>결제완료</div><div>내일(토) 도착 예정</div><div class="goods-bundle"><div>검수용 콜라 6캔 묶음 상품 5,000 원 1개</div><div><button onclick="location.href='https://mc.coupang.com/test-manage'">배송 · 주문 관리</button></div></div></div></div></main>"""
        val managePage = """<meta name="viewport" content="width=device-width"><main><div>검수용 콜라 6캔</div>
            <div onclick="location.href='https://mc.coupang.com/test-cancel'"><span>주문 취소</span></div><div>배송 조회</div></main>"""
        val cancel = """<meta name="viewport" content="width=device-width"><main><h1>취소 신청</h1>
            <div id="a"><label><input type="radio" name="r"> 배송 지연</label><br><label><input type="radio" name="r"> 단순 변심</label><br>
              <button onclick="if(document.querySelector('input:checked')){a.hidden=true;b.hidden=false}">다음 단계</button></div>
            <div id="b" hidden><div class="productName">검수용 콜라 6캔</div><p>주문번호 202611190001</p><p>수량 1개</p><p>환불 예정 금액 5,000원</p>
              <button onclick="document.title=String(Number(document.title||0)+1);document.querySelector('h1').textContent='취소 신청 접수'">취소 신청하기</button></div></main>"""
        ActivityScenario.launch(ReservationActivity::class.java).use { screen ->
            try {
                screen.onActivity { activity ->
                    val view = WebView(activity)
                    activity.setContentView(view)
                    Browser.attach(view)
                    Browser.uiActive = true
                    view.webViewClient = object : WebViewClient() {
                        override fun shouldInterceptRequest(v: WebView, r: WebResourceRequest) =
                            WebResourceResponse("text/html", "UTF-8", (when (r.url.path) { "/test-cancel" -> cancel; "/test-manage" -> managePage; else -> if (managed) managedList else list }).byteInputStream())
                    }
                }
                // 주문목록은 로그인 쿠키가 있어야 열린다(LoginGate). 시험용 값만 넣었다가 지운다
                val cookies = android.webkit.CookieManager.getInstance()
                val had = cookies.getCookie("https://coupang.com").orEmpty().contains("CT_AT=")
                if (!had) cookies.setCookie("https://coupang.com", "CT_AT=qa; Max-Age=120")
                val ask = OrderCancel.parse("쿠팡 콜라 주문 취소해줘")!!
                val steps = mutableListOf<String>()
                val response = workers.submit<Reply> { OrderCancel.run("쿠팡 콜라 주문 취소해줘", ask, { steps.add(it) }) { false } }
                val choice = if (decline) "돌아가기" else "주문 취소하기"
                var decided = false
                val until = SystemClock.elapsedRealtime() + 40000
                while (!decided && SystemClock.elapsedRealtime() < until) {
                    val button = instrumentation.uiAutomation.rootInActiveWindow?.findAccessibilityNodeInfosByText(choice)
                        ?.firstOrNull { it.className == "android.widget.Button" && it.packageName == com.kekestudio.kimchi.BuildConfig.APPLICATION_ID && it.viewIdResourceName?.startsWith("android:id/button") == true }
                    if (button != null) decided = button.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                    else SystemClock.sleep(150)
                }
                assertTrue("approval was presented; steps=$steps url=${Browser.currentUrl()}", decided)
                val say = response.get(20, TimeUnit.SECONDS).say
                android.util.Log.i("CancelQA", "say=$say steps=$steps")
                assertTrue(say, if (decline) "그대로 뒀어요" in say else "취소 신청 접수" in say)
                assertTrue(say, "검수용 콜라 6캔" in say && "사이다" !in say)
                assertEquals(if (decline) "0" else "1", Browser.evalJs("String(Number(document.title||0))"))
            } finally { workers.shutdownNow(); Browser.web = previous; Browser.uiActive = active }
        }
    }
}
