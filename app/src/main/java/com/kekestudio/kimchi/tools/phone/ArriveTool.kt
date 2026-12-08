package com.kekestudio.kimchi.tools.phone

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingEvent
import com.google.android.gms.location.GeofencingRequest
import com.google.android.gms.location.LocationServices
import com.google.android.gms.tasks.Tasks
import com.kekestudio.kimchi.MainActivity
import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.phone.PhoneHub
import com.kekestudio.kimchi.tools.AgentTool
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.ToolKit.fn
import com.kekestudio.kimchi.tools.ToolKit.s
import com.kekestudio.kimchi.tools.ToolText
import com.kekestudio.kimchi.tools.data.KimchiData
import com.kekestudio.kimchi.tools.kskill.KSkillTool
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/** 도구 `arrive_alert`: 어떤 곳에 도착하거나 떠날 때 알림(폰이 직접 위치를 본다, 우리 서버로 위치를 보내지 않는다) */
class ArriveTool : AgentTool {
    override val name = "arrive_alert"
    override fun schema(): JSONObject = fn(name,
        "어떤 곳에 도착하면(또는 떠나면) 알림. action=add(place 이름, address 주소 또는 lat·lng, text 알릴 말, on=enter|exit, radius 미터 기본 200) | list | remove(place). " +
            "'집에 도착하면 빨래 꺼내라고 알려 줘', '회사 나서면 엄마한테 전화하라고'에 쓴다. 주소만 있으면 좌표는 알아서 찾는다.",
        JSONObject().put("action", s("add | list | remove")).put("place", s("곳 이름")).put("address", s("주소")).put("lat", JSONObject().put("type", "number")).put("lng", JSONObject().put("type", "number"))
            .put("text", s("알릴 말")).put("on", s("enter | exit")).put("radius", JSONObject().put("type", "integer")), listOf("action"))
    override fun label(a: JSONObject) = "📍 ${ToolText.t(R.string.t_lb_arrive)}" + a.optString("place").let { if (it.isBlank()) "" else " · $it" }

    @SuppressLint("MissingPermission")
    override fun run(env: ToolEnv, a: JSONObject): String {
        val ctx = env.ctx
        when (a.optString("action", "add")) {
            "list" -> return list(ctx).let { l -> if (l.length() == 0) "(도착 알림 없음)" else (0 until l.length()).joinToString("\n") { l.getJSONObject(it).let { o -> "${o.optString("place")} · ${if (o.optString("on") == "exit") "떠날 때" else "도착하면"} · ${o.optString("text")}" } } }
            "remove" -> {
                val p = a.optString("place"); val l = list(ctx); val keep = JSONArray(); val ids = ArrayList<String>()
                for (i in 0 until l.length()) l.getJSONObject(i).let { if (it.optString("place") == p) ids.add(it.optString("id")) else keep.put(it) }
                if (ids.isEmpty()) return "그 이름의 도착 알림이 없음"
                runCatching { LocationServices.getGeofencingClient(ctx).removeGeofences(ids) }; save(ctx, keep); return "$p 도착 알림을 지웠음"
            }
        }
        val place = a.optString("place").ifBlank { return "곳 이름이 필요" }
        var lat = a.optDouble("lat", Double.NaN); var lng = a.optDouble("lng", Double.NaN)
        if (lat.isNaN() || lng.isNaN()) geocode(a.optString("address").ifBlank { place })?.let { lat = it.first; lng = it.second }
        if (lat.isNaN() || lng.isNaN()) return "그 곳의 위치를 찾지 못함. 주소를 ask_choices 로 물어볼 것"
        if (!PhoneHub.ensure(ctx, listOf(Manifest.permission.ACCESS_FINE_LOCATION))) return "정확한 위치 허락이 없음"
        if (Build.VERSION.SDK_INT >= 29 && !PhoneHub.ensure(ctx, listOf(Manifest.permission.ACCESS_BACKGROUND_LOCATION)))
            return "'항상 허용' 위치 허락이 없어 앱을 닫으면 도착을 알 수 없음. 사용자에게 설정 > 위치 > 항상 허용을 켜 달라고 할 것"
        val exit = a.optString("on") == "exit"; val id = "arr_" + System.currentTimeMillis()
        val g = Geofence.Builder().setRequestId(id).setCircularRegion(lat, lng, a.optInt("radius", 200).coerceIn(100, 2000).toFloat())
            .setExpirationDuration(30L * 86_400_000).setTransitionTypes(if (exit) Geofence.GEOFENCE_TRANSITION_EXIT else Geofence.GEOFENCE_TRANSITION_ENTER).build()
        val req = GeofencingRequest.Builder().setInitialTrigger(0).addGeofence(g).build()
        val pi = PendingIntent.getBroadcast(ctx, 31, Intent(ctx, ArriveReceiver::class.java), PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        runCatching { Tasks.await(LocationServices.getGeofencingClient(ctx).addGeofences(req, pi), 15, TimeUnit.SECONDS) }.onFailure { return "도착 알림을 걸지 못함: ${it.message}" }
        save(ctx, list(ctx).put(JSONObject().put("id", id).put("place", place).put("text", a.optString("text")).put("on", if (exit) "exit" else "enter").put("lat", lat).put("lng", lng)))
        return "$place ${if (exit) "떠날 때" else "도착하면"} 알림을 걸었음(30일 동안)"
    }

    companion object {
        private val http by lazy { OkHttpClient.Builder().callTimeout(12, TimeUnit.SECONDS).build() }
        fun list(ctx: Context): JSONArray = runCatching { JSONArray(ctx.getSharedPreferences("kimchi_prefs", Context.MODE_PRIVATE).getString("arrive_alerts", "[]")) }.getOrDefault(JSONArray())
        fun save(ctx: Context, a: JSONArray) = ctx.getSharedPreferences("kimchi_prefs", Context.MODE_PRIVATE).edit().putString("arrive_alerts", a.toString()).apply()

        /** 주소·곳 이름 → 좌표(우리 중계 서버의 카카오 주소 찾기). 보내는 것은 주소 글자뿐 */
        fun geocode(q: String): Pair<Double, Double>? = if (KSkillTool.OUR.isEmpty()) null else runCatching {   // [VVF 포크] 중계 서버 미설정이면 못 찾는다
            val pq = "/v1/kakao-local/geocode?query=" + URLEncoder.encode(q, "UTF-8").replace("+", "%20")
            val rb = Request.Builder().url(KSkillTool.OUR + pq); KimchiData.authHeaders(pq).forEach { (k, v) -> rb.header(k, v) }
            http.newCall(rb.build()).execute().use { r -> parse(r.body?.string().orEmpty()) }
        }.getOrNull()
        fun parse(body: String): Pair<Double, Double>? = runCatching {
            val d = JSONObject(body).optJSONArray("documents")?.optJSONObject(0) ?: return null
            val y = d.optString("y").toDoubleOrNull() ?: return null; val x = d.optString("x").toDoubleOrNull() ?: return null
            y to x
        }.getOrNull()
    }
}

/** 도착·떠남을 폰이 알아챘을 때: 걸어 둔 말로 알림 */
class ArriveReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) {
        val ev = GeofencingEvent.fromIntent(i) ?: return; if (ev.hasError()) return
        val ids = ev.triggeringGeofences?.map { it.requestId }.orEmpty(); val l = ArriveTool.list(ctx)
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("arrive", "도착 알림", NotificationManager.IMPORTANCE_HIGH))
        val pi = PendingIntent.getActivity(ctx, 32, com.kekestudio.kimchi.Trusted.main(ctx), PendingIntent.FLAG_IMMUTABLE)
        for (k in 0 until l.length()) { val o = l.getJSONObject(k); if (o.optString("id") !in ids) continue
            runCatching { nm.notify(o.optString("id").hashCode(), NotificationCompat.Builder(ctx, "arrive").setSmallIcon(android.R.drawable.ic_menu_mylocation)
                .setContentTitle("📍 " + o.optString("place") + if (o.optString("on") == "exit") " 떠남" else " 도착").setContentText(o.optString("text"))
                .setContentIntent(pi).setAutoCancel(true).build()) }
        }
    }
}
