package com.kekestudio.kimchi.cards

import android.annotation.SuppressLint
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.webkit.WebView
import android.widget.FrameLayout
import com.kekestudio.kimchi.*
import com.kekestudio.kimchi.Ui.MATCH
import com.kekestudio.kimchi.Ui.WRAP
import com.kekestudio.kimchi.Ui.c
import com.kekestudio.kimchi.Ui.dp
import com.kekestudio.kimchi.Ui.lp
import com.kekestudio.kimchi.Ui.pill
import com.kekestudio.kimchi.Ui.round
import com.kekestudio.kimchi.Ui.text
import org.json.JSONArray
import org.json.JSONObject

/**
 * 카드 `map`: "지도로 보여줘". 위도·경도가 있으면 작은 지도(OpenStreetMap)에 번호 핀, 없으면 네이버 지도 검색 화면.
 * 지도는 움직이지 않는 미리보기이고, 누르면 앱 안 브라우저로 네이버 지도를 크게 연다. 아래 줄마다 길안내.
 */
class MapCard(private val h: CardHost) : CardRenderer {
    override val type = "map"

    /** path=true 면 점을 순서대로 선으로 잇는다(경로선, 점마다 color·kind: 출발·승차·하차·도착) */
    private fun leaflet(items: JSONArray, path: Boolean = false): String {
        val pts = JSONArray()
        for (i in 0 until items.length()) {
            val p = items.getJSONObject(i)
            if (p.optDouble("lat", 0.0) != 0.0) pts.put(JSONObject().put("n", if (path) p.optString("label").ifBlank { pinLabel(p.optString("kind"), i) } else (i + 1).toString())
                .put("t", MapLinks.name(p)).put("lat", p.optDouble("lat")).put("lng", p.optDouble("lng")).put("c", p.optString("color").ifBlank { "#FF6B4A" }).put("kind", p.optString("kind")))
        }
        val data = pts.toString().replace("</", "<\\/")
        return """<!doctype html><html><head><meta name="viewport" content="width=device-width,initial-scale=1">
<link rel="stylesheet" href="https://unpkg.com/leaflet@1.9.4/dist/leaflet.css">
<script src="https://unpkg.com/leaflet@1.9.4/dist/leaflet.js"></script>
<style>html,body,#m{margin:0;height:100%}.pin{background:#FF6B4A;color:#fff;border-radius:12px;width:24px;height:24px;line-height:24px;text-align:center;font:bold 13px sans-serif;border:2px solid #fff;box-shadow:0 1px 3px rgba(0,0,0,.4)}</style>
</head><body><div id="m"></div><script>
var P=$data;
var m=L.map('m',{zoomControl:false,dragging:false,touchZoom:false,scrollWheelZoom:false,doubleClickZoom:false,boxZoom:false,keyboard:false,tap:false});
L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png',{maxZoom:19,attribution:'© OpenStreetMap'}).addTo(m);
var b=[];var PATH=$path;
if(PATH) for(var i=1;i<P.length;i++){var a=P[i-1],z=P[i];var walk=(a.kind=='하차'&&z.kind=='승차')||i==1||i==P.length-1;
  L.polyline([[a.lat,a.lng],[z.lat,z.lng]],{color:z.c=='#333333'?a.c:z.c,weight:walk?3:6,opacity:.9,dashArray:walk?'4 6':null}).addTo(m)}
if(PATH) P=P.filter(function(p){return p.kind!='출발'&&p.kind!='도착'}).concat(P.filter(function(p){return p.kind=='출발'||p.kind=='도착'}));
P.forEach(function(p){b.push([p.lat,p.lng]);L.marker([p.lat,p.lng],{icon:L.divIcon({className:'',html:'<div class="pin" style="background:'+(PATH?p.c:'#FF6B4A')+'">'+p.n+'</div>',iconSize:[24,24]})}).addTo(m)});
function fit(){m.invalidateSize(); if(b.length==1) m.setView(b[0],16); else m.fitBounds(b,{padding:[24,24],maxZoom:17});}
fit(); setTimeout(fit,400); window.addEventListener('resize',fit);
</script></body></html>"""
    }

    private fun pinLabel(kind: String, i: Int) = when (kind) { "출발" -> "S"; "도착" -> "E"; else -> "${(i + 1) / 2}" }

    /**
     * 지도를 화면 가득 크게 본다. 브라우저 칸을 열지 않고 이 대화 위에 뜨는 창에서 손가락으로 움직이고 키울 수 있다
     * (2026-11-20 사용자 "길 안내하면 그냥 브라우저를 연결하잖아"). 좌표가 없으면 지도 검색 화면을 같은 창 안에 띄운다.
     */
    @SuppressLint("SetJavaScriptEnabled")
    fun bigMap(items: JSONArray, fallbackUrl: String, path: Boolean = false) = with(h.act) {
        val dlg = android.app.Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        val root = FrameLayout(this).apply { setBackgroundColor(c(R.color.bg)) }
        val hasLL = (0 until items.length()).any { items.getJSONObject(it).optDouble("lat", 0.0) != 0.0 }
        val web = WebView(this).apply {
            webViewClient = com.kekestudio.kimchi.Browser.previewClient()
            settings.javaScriptEnabled = true; settings.domStorageEnabled = true
            if (hasLL) loadDataWithBaseURL("https://wms.visionventory.com/map", leaflet(items, path), "text/html", "utf-8", null) else loadUrl(fallbackUrl)
        }
        root.addView(web, FrameLayout.LayoutParams(MATCH, MATCH))
        root.addView(text("✕  " + tr(R.string.c_close), 15f, 0xFFFFFFFF.toInt(), true).apply {
            background = round(0xE6000000.toInt(), dp(22).toFloat()); setPadding(dp(18), dp(11), dp(18), dp(11)); contentDescription = tr(R.string.c_close)
            setOnClickListener { dlg.dismiss() }
        }, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.CENTER_HORIZONTAL or Gravity.BOTTOM).apply { bottomMargin = dp(36) })
        dlg.setOnDismissListener { runCatching { web.destroy() } }
        dlg.setContentView(root); dlg.show()
    }

    /** 지도 미리보기(누르면 같은 지도를 화면 가득 크게 — 브라우저로 넘기지 않는다). 경로 카드(RouteCard)도 이걸 쓴다 */
    @SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
    fun mapFrame(items: JSONArray, bigUrl: String, path: Boolean = false, height: Int = 230): FrameLayout = with(h.act) {
        val frame = FrameLayout(this).apply { background = round(c(R.color.soft), dp(14).toFloat()); clipToOutline = true }
        val hasLL = (0 until items.length()).any { items.getJSONObject(it).optDouble("lat", 0.0) != 0.0 }
        val web = WebView(this).apply {
            webViewClient = com.kekestudio.kimchi.Browser.previewClient()
            settings.javaScriptEnabled = true; settings.domStorageEnabled = true
            isVerticalScrollBarEnabled = false; isHorizontalScrollBarEnabled = false
            if (hasLL) loadDataWithBaseURL("https://wms.visionventory.com/map", leaflet(items, path), "text/html", "utf-8", null) else loadUrl(bigUrl)
        }
        frame.addView(web, FrameLayout.LayoutParams(MATCH, dp(height)))
        val cover = View(this).apply {
            setOnTouchListener { v, e -> if (e.action == MotionEvent.ACTION_UP) v.performClick(); true }
            setOnClickListener { bigMap(items, bigUrl, path) }
        }
        frame.addView(cover, FrameLayout.LayoutParams(MATCH, dp(height)))
        frame.addView(text(tr(R.string.c_view_large).removeSuffix("↗").trim(), 12f, 0xFF14151A.toInt(), true).apply {   // 흰 바탕이라 글자는 늘 어둡게(어두운 화면에서 글자가 안 보이던 것)
            background = round(0xEEFFFFFF.toInt(), dp(10).toFloat()); setPadding(dp(8), dp(3), dp(8), dp(3))
        }, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.END or Gravity.TOP).apply { setMargins(0, dp(8), dp(8), 0) })
        frame
    }

    @SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
    override fun render(a: JSONObject): View = with(h.act) {
        val items = a.optJSONArray("items") ?: JSONArray()
        val query = a.optString("query").ifBlank { items.optJSONObject(0)?.let { MapLinks.query(it) } ?: a.optString("title") }
        val bigUrl = if (items.length() == 1) MapLinks.naverMapWeb(items.getJSONObject(0)) else MapLinks.naverMapWeb(query)
        val card = Ui.vbox(this).apply {
            background = round(c(R.color.card), dp(20).toFloat()); elevation = 0f
            setPadding(dp(12), dp(12), dp(12), dp(12))
        }
        card.addView(text("🗺️ " + a.optString("title").ifEmpty { query }, 16f, c(R.color.ink), true), lp(MATCH, WRAP).apply { bottomMargin = dp(8) })
        val frame = mapFrame(items, a.optString("big_url").ifBlank { bigUrl }, a.optBoolean("path"))
        card.addView(frame, lp(MATCH, dp(230)))
        for (i in 0 until items.length()) {
            val p = items.getJSONObject(i)
            val row = Ui.hbox(this).apply { setPadding(0, dp(8), 0, 0) }
            row.addView(text("${i + 1}", 12f, 0xFFFFFFFF.toInt(), true).apply { gravity = Gravity.CENTER; background = round(c(R.color.brand), dp(11).toFloat()) }, lp(dp(22), dp(22)).apply { marginEnd = dp(8) })
            val info = Ui.vbox(this)
            info.addView(text(MapLinks.name(p), 14f, c(R.color.ink), true).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END })
            listOf(p.optString("open"), p.optString("address")).filter { it.isNotBlank() }.joinToString(" · ").takeIf { it.isNotBlank() }?.let {
                info.addView(text(it, 12f, c(R.color.sub)).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END })
            }
            row.addView(info, lp(0, WRAP, 1f))
            row.addView(pill(tr(R.string.c_directions), c(R.color.bg), c(R.color.ink)) { MapLinks.directions(h, p) }
                .apply { textSize = 12f; minHeight = dp(32); setPadding(dp(10), dp(4), dp(10), dp(4)) }, lp(WRAP, WRAP).apply { marginStart = dp(6) })
            card.addView(row, lp(MATCH, WRAP))
        }
        if (items.length() == 0) card.addView(pill(tr(R.string.c_view_large).removeSuffix("↗").trim(), c(R.color.bg), c(R.color.ink)) { bigMap(items, bigUrl) }, lp(WRAP, WRAP).apply { topMargin = dp(8) })
        card
    }
}
