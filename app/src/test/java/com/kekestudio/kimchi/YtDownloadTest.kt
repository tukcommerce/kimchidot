package com.kekestudio.kimchi

import com.kekestudio.kimchi.phone.YtDownload
import com.kekestudio.kimchi.phone.YtLink
import com.kekestudio.kimchi.tools.youtube.VideoDownloadTool
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

/** ⬇ 유튜브 영상 받기: 주소 풀기·화질 고르기·스위치 */
class YtDownloadTest {
    @After fun reset() { YtDownload.override = null }

    @Test fun ids() {
        assertEquals("dQw4w9WgXcQ", YtLink.idOf("https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=10s"))
        assertEquals("dQw4w9WgXcQ", YtLink.idOf("https://m.youtube.com/watch?feature=share&v=dQw4w9WgXcQ"))
        assertEquals("dQw4w9WgXcQ", YtLink.idOf("https://youtu.be/dQw4w9WgXcQ?si=abc"))
        assertEquals("HSCGx_8Xv6I", YtLink.idOf("https://youtube.com/shorts/HSCGx_8Xv6I"))
        assertEquals("abcdefghijk", YtLink.idOf("https://www.youtube.com/live/abcdefghijk"))
        assertEquals("abcdefghijk", YtLink.idOf("https://www.youtube-nocookie.com/embed/abcdefghijk"))
        assertEquals("Kn_U9j6ZC34", YtLink.idOf(" Kn_U9j6ZC34 "))
    }

    @Test fun notYoutube() {
        assertNull(YtLink.idOf("https://vimeo.com/watch?v=dQw4w9WgXcQ"))
        assertNull(YtLink.idOf("https://naver.com"))
        assertNull(YtLink.idOf("영상"))
        assertNull(YtLink.idOf("https://www.youtube.com/watch?v=short"))
        assertNull(YtLink.idOf("https://www.youtube.com/@channel"))
    }

    private val opts = listOf(
        YtLink.Opt(1080, 60, "avc1.64002A", 0), YtLink.Opt(1080, 30, "av01.0.09M.08", 1),
        YtLink.Opt(720, 60, "avc1.4D4020", 2), YtLink.Opt(720, 30, "av01.0.08M.08", 3),
        YtLink.Opt(480, 30, "avc1.4D401F", 4), YtLink.Opt(360, 30, "avc1.4D401E", 5))

    @Test fun pickDefault720Avc() = assertEquals(2, YtLink.pick(opts, "720")!!.idx)
    @Test fun pick1080() = assertEquals(0, YtLink.pick(opts, "1080")!!.idx)
    @Test fun pickBest() = assertEquals(0, YtLink.pick(opts, "best")!!.idx)
    @Test fun pick480() = assertEquals(4, YtLink.pick(opts, "480")!!.idx)
    @Test fun pickBelowAll() = assertEquals(5, YtLink.pick(opts, "144")!!.idx)
    @Test fun pickAv1Only() = assertEquals(3, YtLink.pick(listOf(YtLink.Opt(720, 30, "av01", 3), YtLink.Opt(1080, 30, "av01", 1)), "720")!!.idx)
    @Test fun pickNone() = assertNull(YtLink.pick(emptyList(), "720"))

    @Test fun resParse() {
        assertEquals(720, YtLink.heightOf("720p60")); assertEquals(60, YtLink.fpsOf("720p60"))
        assertEquals(360, YtLink.heightOf("360p")); assertEquals(30, YtLink.fpsOf("360p"))
        assertEquals(1234L, YtLink.totalOf("bytes 0-99/1234")); assertNull(YtLink.totalOf(null))
    }

    @Test fun switchOff() {
        YtDownload.override = false
        assertEquals(YtLink.OFF_MESSAGE, VideoDownloadTool().gate("https://youtu.be/dQw4w9WgXcQ"))
    }

    /** [VVF 포크] GPL 구현을 뺐으므로 어느 빌드에서도 꺼져 있고, override 로도 켜지지 않는다 */
    @Test fun alwaysOff() {
        assertFalse(YtDownload.enabled)
        YtDownload.override = true
        assertFalse(YtDownload.enabled)
        assertEquals(YtLink.OFF_MESSAGE, VideoDownloadTool().gate("https://youtu.be/dQw4w9WgXcQ"))
    }
}
