package com.kekestudio.kimchi.cards

import android.view.View
import com.kekestudio.kimchi.*
import com.kekestudio.kimchi.Ui.MATCH
import com.kekestudio.kimchi.Ui.WRAP
import com.kekestudio.kimchi.Ui.c
import com.kekestudio.kimchi.Ui.dp
import com.kekestudio.kimchi.Ui.lp
import com.kekestudio.kimchi.Ui.pill
import com.kekestudio.kimchi.Ui.round
import com.kekestudio.kimchi.Ui.text
import com.kekestudio.kimchi.tools.wms.WmsAction
import org.json.JSONObject

/**
 * [VVF 포크] 창고 쓰기 승인 카드(입고·피킹·출고 확정). 사용자가 버튼을 누를 때만 서버에 보낸다.
 * 서버 호출은 다른 스레드에서, 보내는 동안은 busy 로 버튼을 숨겨 두 번 눌리지 않게(멱등 키 없음, agent-api.md 앱 메모).
 * 서버가 오류를 돌려주면(4xx·연결 실패) 버튼을 다시 보여 고쳐서 다시 누를 수 있게 한다.
 */
class WmsCard(private val h: CardHost) : CardRenderer {
    override val type = WmsAction.CARD
    override fun render(a: JSONObject): View = with(h.act) {
        val card = Ui.vbox(this).apply {
            background = round(c(R.color.card), dp(20).toFloat()); elevation = 0f
            setPadding(dp(16), dp(14), dp(16), dp(14))
        }
        card.addView(text(WmsAction.title(a), 17f, c(R.color.ink), true))
        val d = WmsAction.detail(a)
        if (d.isNotBlank()) card.addView(text(d, 15f, c(R.color.ink)).apply { background = round(c(R.color.soft), dp(14).toFloat()); setPadding(dp(12), dp(10), dp(12), dp(10)) },
            lp(MATCH, WRAP).apply { topMargin = dp(8) })
        val st = a.optString("status")
        if (st.isNotEmpty()) {
            card.addView(text(when (st) { "cancel" -> "취소함"; "busy" -> "서버에 보내는 중…"; else -> "✔ ${a.optString("result")}" }, 14f,
                c(if (st == "done") R.color.ok else R.color.sub), true), lp(MATCH, WRAP).apply { topMargin = dp(10) })
            card.alpha = if (st == "cancel") 0.5f else 1f
            return card
        }
        a.optString("error").takeIf { it.isNotEmpty() }?.let { card.addView(text("✖ $it", 14f, c(R.color.sub), true), lp(MATCH, WRAP).apply { topMargin = dp(10) }) }
        val row = Ui.hbox(this)
        row.addView(pill(WmsAction.SPECS[a.optString("op")]?.button ?: "확정", c(R.color.brand), 0xFFFFFFFF.toInt()) {
            a.put("status", "busy"); h.save(); h.refresh()
            Thread {
                val r = WmsAction.execute(this, a)
                runOnUiThread {
                    if (WmsAction.failed(r)) { a.remove("status"); a.put("error", r) } else { a.remove("error"); a.put("status", "done").put("result", r) }
                    h.save(); h.refresh()
                }
            }.start()
        }, lp(0, WRAP, 1f))
        row.addView(pill("취소", c(R.color.bg), c(R.color.sub)) { a.put("status", "cancel"); h.save(); h.refresh() }, lp(0, WRAP, 1f).apply { marginStart = dp(8) })
        card.addView(row, lp(MATCH, WRAP).apply { topMargin = dp(12) })
        card
    }
}
