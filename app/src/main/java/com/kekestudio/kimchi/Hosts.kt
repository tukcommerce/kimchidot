package com.kekestudio.kimchi

/**
 * [VVF 포크] 바깥 서버 주소 한곳. 값은 빌드 때 local.properties(wms.*)에서 들어오고, 기본은 전부 빈칸이다.
 * 빈칸이면 그 기능은 "서버 미설정"으로 조용히 꺼진다 — 원저자(gimchi.app·kekestudio.app) 서버로는 아무것도 보내지 않는다.
 * 자체 서버를 세우면(저장소의 relay/·kskill-api/·data/·site/ 를 그대로 올릴 수 있다) 주소만 넣으면 그 기능이 다시 켜진다.
 */
object Hosts {
    /** 친구·PC 중계(relay/) */
    val RELAY: String get() = BuildConfig.RELAY_URL.trimEnd('/')
    /** 한국형 스킬 중계(kskill-api/) */
    val KSKILL: String get() = BuildConfig.KSKILL_URL.trimEnd('/')
    /** 공개 데이터 서버(data/) */
    val DATA: String get() = BuildConfig.DATA_URL.trimEnd('/')
    /** 홈페이지(PC 화면 /pc, 개인정보 처리방침 /privacy, 설치 파일 /dl) */
    val SITE: String get() = BuildConfig.SITE_URL.trimEnd('/')
    /** 문의 메일 */
    val SUPPORT_EMAIL: String get() = BuildConfig.SUPPORT_EMAIL.trim()

    /** 주소의 호스트만(https://a.b/c → a.b). 빈칸이면 빈칸 */
    fun host(url: String): String = runCatching { android.net.Uri.parse(url).host.orEmpty() }.getOrDefault("")
    const val OFF = "이 기능의 서버가 설정되지 않음(관리자가 서버 주소를 넣어야 함). 사용자에게 짧게 알리고 다른 방법(web_search 등)으로 답할 것"
}
