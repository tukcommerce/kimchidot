package com.kekestudio.kimchi.cards

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.webkit.WebView
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.kekestudio.kimchi.*
import com.kekestudio.kimchi.Ui.MATCH
import com.kekestudio.kimchi.Ui.WRAP
import com.kekestudio.kimchi.Ui.c
import com.kekestudio.kimchi.Ui.dp
import com.kekestudio.kimchi.Ui.lp
import com.kekestudio.kimchi.Ui.round
import com.kekestudio.kimchi.Ui.text
import com.kekestudio.kimchi.tools.data.DataFormat
import com.kekestudio.kimchi.tools.data.Planes
import org.json.JSONArray
import org.json.JSONObject

/**
 * 세계 지도 위 비행기: MapLibre GL + OpenFreeMap 타일(키 없음·무료·상업 이용 가능, 표기 'OpenFreeMap © OpenMapTiles Data from OpenStreetMap').
 * 비행기 아이콘은 진행 방향으로 돌리고, 지나온 경로(실선)·남은 길(점선, 대권 항로)·출발/도착 공항을 그린다.
 * 카드는 미리보기(30초마다 위치 갱신, 10분까지), 누르면 PlaneMapActivity 에서 확대·이동·주변 비행기.
 */
object PlaneMap {
    fun html(p: JSONObject, interactive: Boolean): String {
        val data = p.toString().replace("</", "<\\/")
        return """<!doctype html><html><head><meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1">
<link rel="stylesheet" href="https://unpkg.com/maplibre-gl@4.7.1/dist/maplibre-gl.css">
<script src="https://unpkg.com/maplibre-gl@4.7.1/dist/maplibre-gl.js"></script>
<style>html,body,#m{margin:0;height:100%;background:#cfe3f3}
.pl svg{display:block;filter:drop-shadow(0 1px 2px rgba(0,0,0,.45))}
.ap{background:#fff;border:2px solid #E8412C;border-radius:9px;padding:1px 6px;font:bold 11px sans-serif;color:#222;white-space:nowrap}
.nb{opacity:.75}.maplibregl-ctrl-attrib{font-size:9px}</style></head><body><div id="m"></div><script>
var P=$data, INTER=$interactive;
var SVG=function(c,s){return '<svg width="'+s+'" height="'+s+'" viewBox="0 0 24 24"><path fill="'+c+'" stroke="#fff" stroke-width="1" d="M12 1.5c.9 0 1.5 1 1.5 2.2V9l8 4.6v2.1l-8-2.4v5.1l2.4 1.8v1.6L12 21l-3.9 .8v-1.6l2.4-1.8v-5.1l-8 2.4v-2.1l8-4.6V3.7C10.5 2.5 11.1 1.5 12 1.5z"/></svg>'};
function unwrap(lon,ref){while(lon-ref>180)lon-=360;while(ref-lon>180)lon+=360;return lon}
function gc(a,b,n){var r=Math.PI/180,la1=a[1]*r,lo1=a[0]*r,la2=b[1]*r,lo2=b[0]*r;
 var d=2*Math.asin(Math.sqrt(Math.pow(Math.sin((la2-la1)/2),2)+Math.cos(la1)*Math.cos(la2)*Math.pow(Math.sin((lo2-lo1)/2),2)));if(d<1e-6)return[a,b];
 var out=[],prev=a[0];for(var i=0;i<=n;i++){var f=i/n,A=Math.sin((1-f)*d)/Math.sin(d),B=Math.sin(f*d)/Math.sin(d);
  var x=A*Math.cos(la1)*Math.cos(lo1)+B*Math.cos(la2)*Math.cos(lo2),y=A*Math.cos(la1)*Math.sin(lo1)+B*Math.cos(la2)*Math.sin(lo2),z=A*Math.sin(la1)+B*Math.sin(la2);
  var lo=unwrap(Math.atan2(y,x)/r,prev);prev=lo;out.push([lo,Math.atan2(z,Math.sqrt(x*x+y*y))/r])}return out}
var ref=P.lon;
function pt(lat,lon){return [unwrap(lon,ref),lat]}
var map=new maplibregl.Map({container:'m',style:'https://tiles.openfreemap.org/styles/liberty',center:[P.lon,P.lat],zoom:3,interactive:INTER,attributionControl:false,renderWorldCopies:true,fadeDuration:0});
map.addControl(new maplibregl.AttributionControl({compact:true}),'top-left');
function fold(){document.querySelectorAll('.maplibregl-ctrl-attrib').forEach(function(e){e.classList.remove('maplibregl-compact-show')})}
var el=document.createElement('div');el.className='pl';el.innerHTML=SVG('#E8412C',INTER?34:30);
var me=new maplibregl.Marker({element:el,rotationAlignment:'map',rotation:P.heading||0}).setLngLat(pt(P.lat,P.lon)).addTo(map);
function apMark(a){if(!a)return;var d=document.createElement('div');d.className='ap';d.textContent=a.code||a.name;new maplibregl.Marker({element:d,anchor:'bottom'}).setLngLat(pt(a.lat,a.lon)).addTo(map)}
apMark(P.dep);apMark(P.arr);
function trackLine(){var t=(P.track||[]).map(function(q){return pt(q[0],q[1])});t.push(pt(P.lat,P.lon));return t}
function restLine(){return P.arr?gc(pt(P.lat,P.lon),pt(P.arr.lat,P.arr.lon),64):[]}
function gj(c){return{type:'Feature',geometry:{type:'LineString',coordinates:c.length>1?c:[[0,0],[0,0]]}}}
function fit(){var b=new maplibregl.LngLatBounds();b.extend(pt(P.lat,P.lon));(P.track||[]).forEach(function(q){b.extend(pt(q[0],q[1]))});
 if(P.dep)b.extend(pt(P.dep.lat,P.dep.lon));if(P.arr)b.extend(pt(P.arr.lat,P.arr.lon));
 map.fitBounds(b,{padding:INTER?60:34,maxZoom:7,duration:0})}
map.on('load',function(){
 map.addSource('trk',{type:'geojson',data:gj(trackLine())});map.addSource('rest',{type:'geojson',data:gj(restLine())});
 map.addLayer({id:'rest',type:'line',source:'rest',paint:{'line-color':'#E8412C','line-width':2,'line-opacity':.7,'line-dasharray':[2,2]}});
 map.addLayer({id:'trk',type:'line',source:'trk',paint:{'line-color':'#E8412C','line-width':3.5}});
 fit();fold();setTimeout(fold,800)});
// 위치 갱신(앱이 30초마다 부른다)
function upd(q){if(!q)return;P.lat=q.lat;P.lon=q.lon;P.heading=q.heading;(P.track=P.track||[]).push([q.lat,q.lon]);
 me.setLngLat(pt(q.lat,q.lon));me.setRotation(q.heading||0);
 if(map.getSource('trk')){map.getSource('trk').setData(gj(trackLine()));map.getSource('rest').setData(gj(restLine()))}}
// 주변 비행기(크게 보기)
var NB=[];function nearby(list){NB.forEach(function(m){m.remove()});NB=[];
 list.forEach(function(q){if(q.icao24==P.icao24)return;var d=document.createElement('div');d.className='pl nb';d.innerHTML=SVG('#4A6A8A',18);d.title=q.call;
  NB.push(new maplibregl.Marker({element:d,rotationAlignment:'map',rotation:q.heading||0}).setLngLat(pt(q.lat,q.lon)).addTo(map))})}
function follow(){map.easeTo({center:pt(P.lat,P.lon),zoom:Math.max(map.getZoom(),6)})}
</script></body></html>"""
    }

    /** 카드·크게 보기 아래 숫자 줄 */
    fun facts(ctx: android.content.Context, p: JSONObject): List<Pair<String, String>> = buildList {
        val route = listOfNotNull(p.optJSONObject("dep"), p.optJSONObject("arr"))
        if (route.size == 2) add("🛫" to "${route[0].optString("code")} ${route[0].optString("name")} → ${route[1].optString("code")} ${route[1].optString("name")}")
        add("📏" to if (p.optBoolean("on_ground")) ctx.tr(R.string.c_pl_ground) else ctx.tr(R.string.c_pl_alt, "%,d".format(p.optDouble("alt_m").toInt()), "%,d".format(p.optInt("speed_kmh"))))
        if (p.has("left_km")) add("🛬" to ctx.tr(R.string.c_pl_left, "%,d".format(p.optInt("left_km"))) + (p.takeIf { it.has("eta_min") }?.let { q ->
            val m = q.optInt("eta_min"); ctx.tr(R.string.c_pl_eta, if (m >= 60) ctx.tr(R.string.c_pl_hm, m / 60, m % 60) else ctx.tr(R.string.c_min, m)) } ?: ""))
    }
}

class PlaneCard(private val h: CardHost) : CardRenderer {
    override val type = "plane"

    @SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
    override fun render(a: JSONObject): View = with(h.act) {
        val p = JSONObject(a.toString())
        val card = Ui.vbox(this).apply { background = round(c(R.color.card), dp(20).toFloat()); setPadding(dp(12), dp(12), dp(12), dp(12)) }
        card.addView(text("✈️ ${p.optString("flight")}", 16f, c(R.color.ink), true), lp(MATCH, WRAP))
        card.addView(text(p.optString("subtitle"), 12f, c(R.color.sub)), lp(MATCH, WRAP).apply { bottomMargin = dp(8) })
        val frame = FrameLayout(this).apply { background = round(c(R.color.soft), dp(14).toFloat()); clipToOutline = true }
        val web = WebView(this).apply {
            webViewClient = com.kekestudio.kimchi.Browser.previewClient()
            settings.javaScriptEnabled = true; settings.domStorageEnabled = true
            loadDataWithBaseURL("https://wms.visionventory.com/plane", PlaneMap.html(p, false), "text/html", "utf-8", null)
        }
        frame.addView(web, FrameLayout.LayoutParams(MATCH, dp(240)))
        frame.addView(View(this).apply {
            setOnTouchListener { v, e -> if (e.action == MotionEvent.ACTION_UP) v.performClick(); true }
            setOnClickListener { PlaneMapActivity.open(this@with, p) }
        }, FrameLayout.LayoutParams(MATCH, dp(240)))
        frame.addView(text(tr(R.string.c_view_large), 12f, c(R.color.ink), true).apply { background = round(0xEEFFFFFF.toInt(), dp(10).toFloat()); setPadding(dp(8), dp(3), dp(8), dp(3)) },
            FrameLayout.LayoutParams(WRAP, WRAP, Gravity.END or Gravity.TOP).apply { setMargins(0, dp(8), dp(8), 0) })
        card.addView(frame, lp(MATCH, dp(240)))
        val rows = Ui.vbox(this); card.addView(rows, lp(MATCH, WRAP))
        fun fill() { rows.removeAllViews(); PlaneMap.facts(this, p).forEach { (i, t) -> rows.addView(text("$i  $t", 13f, c(R.color.ink)), lp(MATCH, WRAP).apply { topMargin = dp(6) }) } }
        fill()
        // 30초마다 위치 갱신(보이는 동안, 최대 10분 — OpenSky 익명 하루 400크레딧)
        val main = Handler(Looper.getMainLooper()); var n = 0
        val tick = object : Runnable { override fun run() {
            if (!card.isAttachedToWindow || n++ >= 20) return
            Thread {
                val q = runCatching { Planes.refresh(p.optString("icao24"), p.optDouble("lat"), p.optDouble("lon")) }.getOrNull()
                main.post {
                    if (q != null) {
                        listOf("lat", "lon", "heading", "alt_m", "speed_kmh", "on_ground").forEach { k -> p.put(k, q.opt(k)) }
                        Planes.enrich(p, p.optJSONObject("dep"), p.optJSONObject("arr"), p.optJSONArray("track") ?: JSONArray())
                        web.evaluateJavascript("upd(${q})", null); fill()
                    }
                    main.postDelayed(this, 30_000)
                }
            }.start()
        } }
        main.postDelayed(tick, 30_000)
        card
    }
}

/** 크게 보기: 확대·이동, 주변 비행기, 30초마다 갱신(최대 20분) */
class PlaneMapActivity : AppCompatActivity() {
    companion object {
        fun open(ctx: Context, p: JSONObject) = ctx.startActivity(Intent(ctx, PlaneMapActivity::class.java).putExtra("p", p.toString()))
    }
    private val main = Handler(Looper.getMainLooper())
    private var n = 0
    private lateinit var web: WebView
    private lateinit var p: JSONObject
    private lateinit var info: TextView

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        p = JSONObject(intent.getStringExtra("p") ?: "{}")
        val root = FrameLayout(this)
        web = WebView(this).apply {
            webViewClient = com.kekestudio.kimchi.Browser.previewClient()
            settings.javaScriptEnabled = true; settings.domStorageEnabled = true
            loadDataWithBaseURL("https://wms.visionventory.com/plane", PlaneMap.html(p, true), "text/html", "utf-8", null) }
        root.addView(web, FrameLayout.LayoutParams(MATCH, MATCH))
        val panel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = round(0xF2FFFFFF.toInt(), dp(18).toFloat()); setPadding(dp(14), dp(12), dp(14), dp(12)) }
        val head = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        head.addView(text("✈️ ${p.optString("flight")}", 17f, 0xFF222222.toInt(), true), LinearLayout.LayoutParams(0, WRAP, 1f))
        head.addView(text(tr(R.string.c_pl_follow), 13f, 0xFF222222.toInt(), true).apply { setPadding(dp(10), dp(6), dp(10), dp(6)); background = round(0xFFF1F1F1.toInt(), dp(12).toFloat())
            setOnClickListener { web.evaluateJavascript("follow()", null) } })
        head.addView(text("✕", 18f, 0xFF222222.toInt(), true).apply { setPadding(dp(14), dp(4), dp(4), dp(4)); setOnClickListener { finish() } })
        panel.addView(head)
        info = text("", 13f, 0xFF333333.toInt()); panel.addView(info)
        root.addView(panel, FrameLayout.LayoutParams(MATCH, WRAP, Gravity.BOTTOM).apply { setMargins(dp(12), 0, dp(12), dp(20)) })
        setContentView(root)
        show(); main.postDelayed({ tick() }, 1500)
    }

    private fun show() { info.text = (PlaneMap.facts(this, p).map { "${it.first}  ${it.second}" } + tr(R.string.c_pl_refresh)).joinToString("\n") }

    private fun tick() {
        if (isFinishing || n++ >= 40) return
        Thread {
            val lat = p.optDouble("lat"); val lon = p.optDouble("lon")
            val list = runCatching { Planes.area(lat - 3, lon - 3, lat + 3, lon + 3) }.getOrDefault(JSONArray())   // 36㎡도 = 2크레딧
            val me = (0 until list.length()).map { list.getJSONObject(it) }.firstOrNull { it.optString("icao24") == p.optString("icao24") }
            main.post {
                if (isFinishing) return@post
                if (me != null) {
                    listOf("lat", "lon", "heading", "alt_m", "speed_kmh", "on_ground").forEach { k -> p.put(k, me.opt(k)) }
                    Planes.enrich(p, p.optJSONObject("dep"), p.optJSONObject("arr"), p.optJSONArray("track") ?: JSONArray())
                    web.evaluateJavascript("upd($me)", null); show()
                }
                web.evaluateJavascript("nearby($list)", null)
                main.postDelayed({ tick() }, 30_000)
            }
        }.start()
    }

    override fun onDestroy() { main.removeCallbacksAndMessages(null); web.destroy(); super.onDestroy() }
}
