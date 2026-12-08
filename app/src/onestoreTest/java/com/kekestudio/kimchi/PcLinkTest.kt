package com.kekestudio.kimchi

import android.content.Intent
import android.os.Bundle
import android.util.Base64
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.kekestudio.kimchi.pc.PcLink
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

/** PC 웹 화면(gimchi.app/pc) 연결 실기 시험.
 *  link: PC 화면이 만든 코드(-e code)·PC 아이디(-e pc)로 짝짓고(QR 을 찍고 "연결"을 누른 것과 같은 길), 대화 화면을 -e hold 초 동안 열어 둔다.
 *        그동안 PC 브라우저에서 보낸 부탁이 이 폰에서 실행돼 PC 로 돌아가는지 본다. 대화 내용은 남기지 않고 개수만 낸다. */
@RunWith(AndroidJUnit4::class)
class PcLinkTest {
    private val inst get() = InstrumentationRegistry.getInstrumentation()
    private fun out(o: JSONObject) = inst.sendStatus(0, Bundle().apply { putString("result64", Base64.encodeToString(o.toString().toByteArray(), Base64.NO_WRAP)) })

    @Test fun parse() {
        // [VVF 포크] https 주소는 Hosts.SITE 의 호스트일 때만 받는다(비어 있으면 앱 링크만). 원저자 주소(gimchi.app)는 더 이상 받지 않는다
        val site = Hosts.SITE
        if (site.isNotEmpty()) {
            assertEquals("ABCD2345" to "abcdefghijklmnop", PcLink.parse("$site/pc/?c=ABCD2345&p=abcdefghijklmnop"))
            assertNull(PcLink.parse("$site/pc/?c=ABCD2345"))
            assertNull(PcLink.parse("$site/download/?c=ABCD2345&p=abcdefghijklmnop"))
        }
        assertEquals("ABCD2345" to "abcdefghijklmnop", PcLink.parse("kimchidot://pc?c=abcd2345&p=abcdefghijklmnop"))
        assertNull(PcLink.parse("https://evil.example/pc/?c=ABCD2345&p=abcdefghijklmnop"))
        assertNull(PcLink.parse("https://gimchi.app/pc/?c=ABCD2345&p=abcdefghijklmnop"))
    }

    @Test fun link() {
        val a = InstrumentationRegistry.getArguments()
        val code = a.getString("code").orEmpty(); val pcId = a.getString("pc").orEmpty(); val hold = a.getString("hold", "240").toLong()
        val ctx = inst.targetContext
        val act = inst.startActivitySync(Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        inst.runOnMainSync { act.window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
        Thread.sleep(3000)
        val before = Store(ctx).messages().size
        val r = runCatching { PcLink.link(ctx, code, pcId) }
        out(JSONObject().put("step", "link").put("ok", r.isSuccess).put("error", r.exceptionOrNull()?.message.orEmpty())
            .put("name", r.getOrNull()?.name.orEmpty()).put("safety", r.getOrNull()?.let { PcLink.safetyCode(ctx, it.id) }.orEmpty())
            .put("pcs", PcLink.list(ctx).size).put("in_friends", com.kekestudio.kimchi.friends.Friends.list(ctx).any { it.id == pcId }))
        if (r.isFailure) return
        val end = System.currentTimeMillis() + hold * 1000
        while (System.currentTimeMillis() < end && PcLink.list(ctx).any { it.id == pcId }) Thread.sleep(2000)
        out(JSONObject().put("step", "end").put("new_messages", Store(ctx).messages().size - before).put("still_linked", PcLink.list(ctx).any { it.id == pcId }))
    }

    @Test fun unlinkAll() {
        val ctx = inst.targetContext
        PcLink.list(ctx).forEach { PcLink.unlink(ctx, it.id) }
        out(JSONObject().put("step", "unlinkAll").put("pcs", PcLink.list(ctx).size))
    }
}
