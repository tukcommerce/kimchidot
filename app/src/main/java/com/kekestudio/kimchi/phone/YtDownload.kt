package com.kekestudio.kimchi.phone

import android.content.Context
import android.net.Uri

/**
 * [VVF 포크] 빈 껍데기만 남겼다: 유튜브 영상 받기(GPLv3 NewPipeExtractor 기반 src/full 구현)는 라이선스·YouTube 정책 때문에 포크에서 뺐다.
 * 모든 빌드에서 enabled=false 이고 override 로도 켜지지 않는다. video_download 도구는 ToolRegistry.STORE_OFF 로 등록 목록에서 빠진다.
 */
object YtDownload {
    data class Result(val uri: Uri?, val message: String, val title: String = "", val channel: String = "")
    @Volatile internal var override: Boolean? = null
    val enabled: Boolean get() = false
    @Volatile var running = false
    fun download(ctx: Context, url: String, quality: String = "720", progress: (String) -> Unit = {}): Result = Result(null, YtLink.OFF_MESSAGE)
    fun firstNotice(ctx: Context): String? = null
}
