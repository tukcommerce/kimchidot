package com.kekestudio.kimchi.tools.movie

import android.content.Context
import com.kekestudio.kimchi.SecureBox
import com.kekestudio.kimchi.tools.life.LifeStore
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.time.LocalDate
import java.util.concurrent.TimeUnit

/**
 * 영화 자료 받기. 키는 앱에 넣지 않는다:
 * ① 김치 데이터 서버(data.gimchi.app, 키는 서버 secret) ② 설정에 사용자가 넣은 TMDB·KOBIS 키
 */
object MovieApi {
    /** [VVF 포크] 데이터 서버 주소는 Hosts.DATA(기본 빈칸 → ② 사용자 키만 쓴다) */
    private val SERVER: String get() = com.kekestudio.kimchi.Hosts.DATA + "/movie"
    private val http = OkHttpClient.Builder().callTimeout(15, TimeUnit.SECONDS).build()
    private val quick = OkHttpClient.Builder().callTimeout(5, TimeUnit.SECONDS).build()
    /** 서버 주소가 없거나(404) 실패한 뒤 10분은 그 주소를 건너뛴다(한도 아끼기 429 포함) */
    private val serverDownUntil = java.util.concurrent.ConcurrentHashMap<String, Long>()

    fun tmdbKey(ctx: Context) = SecureBox.get(ctx, "tmdb_key").trim()
    fun kobisKey(ctx: Context) = SecureBox.get(ctx, "kobis_key").trim()
    fun omdbKey(ctx: Context) = SecureBox.get(ctx, "omdb_key").trim()

    class NoKey : Exception("영화 정보 키 없음")

    const val NO_KEY = "영화 정보 서버·키가 아직 없음(넷플릭스·디즈니+ '어디서 봐?'는 ott_where 로 됨) → 사용자에게 '설정 → 영화·OTT 에 TMDB 키를 넣으면 포스터·볼 수 있는 곳이 나와요(무료, themoviedb.org)'라고 짧게 알리고, " +
        "지금은 web_search 로 찾아 show_links 카드로 보여 준다"

    private fun body(c: OkHttpClient, r: Request): String? = runCatching {
        c.newCall(r).execute().use { if (it.isSuccessful) it.body?.string() else null }
    }.getOrNull()

    private fun server(path: String, q: Map<String, String>): String? {
        if (com.kekestudio.kimchi.Hosts.DATA.isEmpty()) return null
        if (System.currentTimeMillis() < (serverDownUntil[path] ?: 0L)) return null
        val u = "$SERVER$path".toHttpUrl().newBuilder().apply { q.forEach { (k, v) -> addQueryParameter(k, v) } }.build()
        // 데이터 서버 인증: data_lookup 과 같은 HMAC 서명 v2
        val key = com.kekestudio.kimchi.BuildConfig.DATA_KEY
        if (key.isBlank()) return null
        val pq = u.encodedPath + (u.encodedQuery?.let { "?$it" } ?: "")
        // 서명 v2(시각·논스·기기) — data_lookup 과 같은 머리글
        val s = body(quick, Request.Builder().url(u).apply { com.kekestudio.kimchi.tools.data.KimchiData.authHeaders(pq, key).forEach { (k, v) -> header(k, v) } }.build())
        if (s == null || !(s.trimStart().startsWith("{") || s.trimStart().startsWith("["))) { serverDownUntil[path] = System.currentTimeMillis() + 600_000; return null }
        return s
    }

    /** TMDB v3 GET. path 예: /search/multi. 언어는 ko-KR, 지역 KR 기본 */
    fun tmdb(ctx: Context, path: String, params: Map<String, String> = emptyMap()): String {
        val q = linkedMapOf("language" to "ko-KR") + params
        val cacheKey = "tmdb:" + path + q.entries.joinToString("&") { "${it.key}=${it.value}" }
        cached(ctx, cacheKey)?.let { return it }
        val got = server("/tmdb", mapOf("path" to path) + q) ?: run {
            val key = tmdbKey(ctx).ifEmpty { throw NoKey() }
            val u = "https://api.themoviedb.org/3$path".toHttpUrl().newBuilder().apply {
                q.forEach { (k, v) -> addQueryParameter(k, v) }
                if (!key.startsWith("eyJ")) addQueryParameter("api_key", key)
            }.build()
            val r = Request.Builder().url(u).apply { if (key.startsWith("eyJ")) header("Authorization", "Bearer $key") }.build()
            body(http, r) ?: throw IllegalStateException("TMDB 응답 없음(키 확인)")
        }
        keep(ctx, cacheKey, got); return got
    }

    /** 어제 일별 박스오피스 제목들(서버 → KOBIS 키 → 없으면 빈 목록) */
    fun boxoffice(ctx: Context): List<MovieParse.Box> {
        val day = LocalDate.now().minusDays(1).toString().replace("-", "")
        // KOBIS 이용약관 6조 2항: 결과 저장 금지 → 캐시하지 않고 그때그때 조회
        val raw = server("/boxoffice", mapOf("date" to day)) ?: kobisKey(ctx).takeIf { it.isNotEmpty() }?.let { k ->
            body(http, Request.Builder().url("https://www.kobis.or.kr/kobisopenapi/webservice/rest/boxoffice/searchDailyBoxOfficeList.json?key=$k&targetDt=$day").build())
        } ?: return emptyList()
        return MovieParse.boxoffice(raw)
    }

    /** OMDb(IMDb·로튼토마토·메타크리틱 점수). CC BY-NC 라 폰·서버 어디에도 쌓지 않고 그때그때 조회. 키 없으면 null */
    fun omdb(ctx: Context, imdbId: String): MovieParse.Scores? {
        if (!imdbId.startsWith("tt")) return null
        // OMDb 무료 키는 비상업(CC BY-NC) → 스토어(상업) 빌드에서는 끈다. 유료·상업 허락을 받으면 이 줄을 푼다
        if (com.kekestudio.kimchi.BuildConfig.STORE) return null
        val raw = server("/omdb", mapOf("i" to imdbId)) ?: omdbKey(ctx).takeIf { it.isNotEmpty() }?.let { k ->
            body(quick, Request.Builder().url("https://www.omdbapi.com/".toHttpUrl().newBuilder().addQueryParameter("apikey", k).addQueryParameter("i", imdbId).build()).build())
        } ?: return null
        return MovieParse.omdb(raw)
    }
    /** 카드에 IMDb·로튼·메타 점수를 붙인다(키·서버 없으면 그대로) */
    fun scored(ctx: Context, card: JSONObject): JSONObject = koTitled(ctx, MovieParse.withScores(card, runCatching { omdb(ctx, card.optString("imdb")) }.getOrNull()))

    /** 한국어 사용자에게 외국 영화 제목을 한국어로(2026-11-20 검수: 답은 "월-E"인데 카드는 "WALL·E"). 영화 자료에 한국어 제목이 없어 위키데이터(IMDb 번호 → 한국어 이름표)에서 받는다. 폰에 계속 기억 */
    /** 한국어 사용자에게는 한국어 제목(위키데이터). 다른 언어 사용자는 받은 제목 그대로 — 작품 이름은 번역하지 않는다 */
    fun koTitled(ctx: Context, card: JSONObject): JSONObject {
        val imdb = card.optString("imdb"); val title = card.optString("title")
        if (!com.kekestudio.kimchi.tools.ToolText.isKo() || !imdb.startsWith("tt") || Regex("[가-힣]").containsMatchIn(title)) return card
        val ko = koTitle(ctx, imdb) ?: return card
        if (ko.isBlank() || ko == title) return card
        return card.put("title", ko).put("original", title)
    }
    private fun koTitle(ctx: Context, imdb: String): String? {
        val store = LifeStore.obj(ctx, "movie_ko_title")
        if (store.has(imdb)) return store.optString(imdb)
        val u = "https://www.wikidata.org/w/api.php?action=query&format=json&generator=search&gsrsearch=haswbstatement:P345=$imdb&gsrlimit=1&prop=entityterms&wbetlanguage=ko&wbetterms=label"
        val raw = body(quick, Request.Builder().url(u).header("User-Agent", "KimchiDot/1.0 (Android app)").build()) ?: return null
        val ko = runCatching { JSONObject(raw).optJSONObject("query")?.optJSONObject("pages")?.let { p -> p.keys().asSequence().firstOrNull()?.let { p.optJSONObject(it) } }
            ?.optJSONObject("entityterms")?.optJSONArray("label")?.optString(0) }.getOrNull().orEmpty().takeIf { Regex("[가-힣]").containsMatchIn(it) }.orEmpty()
        if (store.length() > 400) store.keys().asSequence().toList().take(100).forEach { store.remove(it) }
        store.put(imdb, ko); LifeStore.putObj(ctx, "movie_ko_title", store)
        return ko
    }
    fun imdbId(ctx: Context, t: Title): String = runCatching {
        val o = JSONObject(tmdb(ctx, "/${t.kind}/${t.id}/external_ids", emptyMap())); o.optString("imdb_id")
    }.getOrDefault("")

    // ---- RapidAPI(구독: Streaming Availability 월 1,000회, Netflix 월 100회) — 키는 서버에만, 앱은 중계만 부른다 ----
    /** 한국 OTT 검색(SA). 서버 없으면 빈 목록 */
    fun saSearch(ctx: Context, title: String, kind: String = ""): List<JSONObject> {
        val st = when (kind) { "movie" -> "movie"; "tv" -> "series"; else -> "" }
        val ck = "sa:" + title.lowercase().trim() + ":" + st
        val raw = cached(ctx, ck) ?: server("/sa/search", mapOf("title" to title.trim()) + (if (st.isEmpty()) emptyMap() else mapOf("show_type" to st)))?.also { keep(ctx, ck, it) }
        return raw?.let { MovieParse.saList(it) }.orEmpty()
    }
    /** OTT 최근 신작(SA changes). catalog: netflix|disney|prime|apple */
    fun saNew(ctx: Context, catalog: String, kind: String = "", itemType: String = "show"): List<Pair<String, JSONObject>> {
        val st = when (kind) { "movie" -> "movie"; "tv" -> "series"; else -> "" }
        val ck = "sanew:$catalog:$st:$itemType"
        val q = linkedMapOf("catalog" to catalog); if (st.isNotEmpty()) q["show_type"] = st; if (itemType != "show") q["item_type"] = itemType
        val raw = cached(ctx, ck) ?: server("/sa/new", q)?.also { keep(ctx, ck, it) }
        return raw?.let { MovieParse.saNew(it) }.orEmpty()
    }
    /** 넷플릭스 작품 상세 한 줄(오리지널·등급). 월 100회라 폰에서도 하루 캐시 */
    fun netflixNote(ctx: Context, id: String): String {
        if (id.isEmpty()) return ""
        val ck = "nf:$id"
        val raw = cached(ctx, ck) ?: server("/netflix/title", mapOf("id" to id))?.also { keep(ctx, ck, it) } ?: return ""
        return MovieParse.netflixNote(raw)
    }
    /** 추천 후보(SA filters): 한국에서 볼 수 있는 것 중 평점순 */
    fun saFilters(ctx: Context, genres: List<String>, kind: String, catalogs: String, orderBy: String = ""): List<JSONObject> {
        val st = if (kind == "tv") "series" else "movie"
        val q = linkedMapOf("show_type" to st, "catalogs" to catalogs)
        if (orderBy.isNotEmpty()) q["order_by"] = orderBy
        if (genres.isNotEmpty()) q["genres"] = genres.joinToString(",")
        val ck = "safil:" + q.entries.joinToString("&") { "${it.key}=${it.value}" }
        val raw = cached(ctx, ck) ?: server("/sa/filters", q)?.also { keep(ctx, ck, it) }
        return raw?.let { MovieParse.saList(it) }.orEmpty()
    }

    /** KMDb(한국영상자료원) 영화 검색: 서버 중계 → 설정의 KMDb 키. 둘 다 없으면 빈 목록 */
    fun kmdbKey(ctx: Context) = SecureBox.get(ctx, "kmdb_key").trim()
    /** KMDb 영화 정보는 뺐다(2026-11-14 사용자 지시 "영화 정보는 빼 줘": 서버에 키가 없어 503). 영화는 스트리밍 자료만으로 답한다 */
    @Suppress("UNUSED_PARAMETER")
    fun kmdb(ctx: Context, title: String, year: String = ""): List<JSONObject> = emptyList()

    fun saCatalog(service: String) = when (service) { "넷플릭스" -> "netflix"; "디즈니+" -> "disney"; "프라임 비디오" -> "prime"; "애플TV" -> "apple"; else -> null }

    // 하루 캐시(TMDB 만: 약관상 6개월까지 허용)(폰 안에만). 같은 질문이 되풀이돼도 API 를 다시 부르지 않는다
    private fun cached(ctx: Context, k: String): String? {
        val o = LifeStore.obj(ctx, "movie_cache")
        val e = o.optJSONObject(k) ?: return null
        return if (e.optString("day") == LocalDate.now().toString()) e.optString("v") else null
    }
    private fun keep(ctx: Context, k: String, v: String) {
        if (v.length > 120_000) return
        val o = LifeStore.obj(ctx, "movie_cache"); val today = LocalDate.now().toString()
        o.keys().asSequence().toList().forEach { if (o.optJSONObject(it)?.optString("day") != today) o.remove(it) }
        if (o.length() > 80) o.keys().asSequence().toList().take(20).forEach { o.remove(it) }
        o.put(k, JSONObject().put("day", today).put("v", v)); LifeStore.putObj(ctx, "movie_cache", o)
    }

    // ---- 자주 쓰는 묶음 ----
    fun search(ctx: Context, query: String, kind: String = ""): List<Title> = when (kind) {
        "movie", "tv" -> MovieParse.results(tmdb(ctx, "/search/$kind", mapOf("query" to query, "region" to "KR")), kind)
        else -> MovieParse.results(tmdb(ctx, "/search/multi", mapOf("query" to query, "region" to "KR")))
    }

    fun detail(ctx: Context, t: Title, inTheaters: Boolean = false): org.json.JSONObject? {
        val extra = if (t.kind == "tv") "credits,videos,watch/providers,content_ratings,external_ids" else "credits,videos,watch/providers,release_dates"
        return MovieParse.detail(tmdb(ctx, "/${t.kind}/${t.id}", mapOf("append_to_response" to extra, "include_video_language" to "ko,en")), t.kind, inTheaters)
    }

    fun providers(ctx: Context, t: Title): List<Provider> =
        MovieParse.providers(runCatching { JSONObject(tmdb(ctx, "/${t.kind}/${t.id}/watch/providers", emptyMap())) }.getOrNull())

    /** 한국에서 쓰는 OTT 이름 → TMDB provider_id (한국 목록을 받아 이름으로 맞춘다) */
    fun providerId(ctx: Context, service: String, kind: String): Int? {
        val raw = runCatching { tmdb(ctx, "/watch/providers/$kind", mapOf("watch_region" to "KR")) }.getOrNull() ?: return null
        val a = runCatching { JSONObject(raw).optJSONArray("results") }.getOrNull() ?: return null
        for (i in 0 until a.length()) { val o = a.getJSONObject(i); if (MovieParse.service(o.optString("provider_name")) == service) return o.optInt("provider_id") }
        return null
    }
}
