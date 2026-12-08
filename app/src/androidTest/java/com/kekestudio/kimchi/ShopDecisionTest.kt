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

@RunWith(AndroidJUnit4::class)
class ShopDecisionTest {
    @Test fun naverPaySinglePurchase() = exercise(false, false)
    @Test fun cancellationReceiptAndDuplicateProtection() = exercise(true, false)
    @Test fun decliningCancellationPreservesTheOrder() = exercise(true, true)

    private fun exercise(cancel: Boolean, decline: Boolean) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val previous = Browser.web
        val active = Browser.uiActive
        val label = if (cancel) "주문 취소하기" else "결제하기"
        val receipt = if (cancel) "취소 신청 접수" else "주문 완료"
        val workers = Executors.newSingleThreadExecutor()
        ActivityScenario.launch(ReservationActivity::class.java).use { screen ->
            try {
                screen.onActivity { activity ->
                    val view = WebView(activity)
                    activity.setContentView(view)
                    Browser.attach(view)
                    Browser.uiActive = true
                    val page = """<meta name="viewport" content="width=device-width">
                        <main><h1>주문 확인</h1><div class="productName">검수용 음료</div>
                        <p>주문번호 202611181111</p><p>수량 1개</p>
                        <p>${if (cancel) "환불 예정 금액" else "최종 결제 금액"} 4,890원</p>
                        <button data-kb="1" onclick="document.title=String(Number(document.title||0)+1);document.querySelector('h1').textContent='$receipt'">$label</button></main>"""
                    view.webViewClient = object : WebViewClient() {
                        override fun shouldInterceptRequest(v: WebView, r: WebResourceRequest) =
                            WebResourceResponse("text/html", "UTF-8", page.byteInputStream())
                    }
                    view.loadUrl("https://order.pay.naver.com/test")
                }
                val deadline = SystemClock.elapsedRealtime() + 10000
                while (Browser.evalJs("typeof window.__kimchiShopDecision") != "function" && SystemClock.elapsedRealtime() < deadline) Thread.sleep(100)
                val request = ShopDecision(if (cancel) "이 주문 취소해 줘" else "이 상품 구매해 줘")
                val response = workers.submit<String> { Browser.click(1, request) }
                val choice = if (decline) "돌아가기" else if (cancel) "주문 취소하기" else "4,890원 구매하기"
                var decided = false
                val until = SystemClock.elapsedRealtime() + 12000
                while (!decided && SystemClock.elapsedRealtime() < until) {
                    val button = instrumentation.uiAutomation.rootInActiveWindow?.findAccessibilityNodeInfosByText(choice)
                        ?.firstOrNull { it.className == "android.widget.Button" && it.packageName == com.kekestudio.kimchi.BuildConfig.APPLICATION_ID && it.viewIdResourceName?.startsWith("android:id/button") == true }
                    if (button != null) decided = button.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                    else SystemClock.sleep(150)
                }
                assertTrue("decision was presented", decided)
                val say = response.get(14, TimeUnit.SECONDS)
                assertTrue(say, if (decline) "승인을 확인하지" in say else if (cancel) "취소 신청 접수" in say else "주문 완료" in say)
                assertEquals(if (decline) "0" else "1", Browser.evalJs("String(Number(document.title||0))"))
                assertTrue("이미 결정" in Browser.click(1, request))
            } finally { workers.shutdownNow(); Browser.web = previous; Browser.uiActive = active }
        }
    }
}
