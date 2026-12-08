package com.kekestudio.kimchi

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters

/** 원스토어판 실기 시험: 기본 어시스턴트 지정 없이 문자 읽기·보내기가 되는지.
 *  권한 허용은 사람이 폰에서 누른다(시험은 창만 띄우고 기다린다). 문자 내용은 로그에 남기지 않고 개수만 남긴다. */
@RunWith(AndroidJUnit4::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class OnestoreSmsTest {
    private val inst get() = InstrumentationRegistry.getInstrumentation()
    private val ctx get() = inst.targetContext
    private fun granted(p: String) = ctx.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED

    @Test fun a_buildFlags() {
        assertEquals("com.visionventory.wmsagent.one", ctx.packageName)
        assertTrue(BuildConfig.STORE); assertFalse(BuildConfig.SMS_NEEDS_ASSISTANT); assertTrue(BuildConfig.ACCESS_NOTICE)
        Log.i("OneSms", "isAssistant=${Sms.isAssistant(ctx)} allowed=${Sms.allowed(ctx)}")
        assertTrue("기본 어시스턴트가 아니어도 문자가 허용돼야 함", Sms.allowed(ctx))
    }

    /** 권한 창을 띄우고 사람이 허용을 누를 때까지 최대 90초 기다린다 */
    @Test fun b_askPermission() {
        val perms = arrayOf(Manifest.permission.READ_SMS, Manifest.permission.SEND_SMS, Manifest.permission.RECEIVE_SMS)
        if (!perms.all { granted(it) }) {
            val act = inst.startActivitySync(Intent(ctx, OnboardingActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            inst.runOnMainSync { act.requestPermissions(perms, 77) }
            val end = System.currentTimeMillis() + 90_000
            while (System.currentTimeMillis() < end && !perms.all { granted(it) }) Thread.sleep(1000)
        }
        Log.i("OneSms", "granted read=${granted(perms[0])} send=${granted(perms[1])} receive=${granted(perms[2])}")
        assertTrue("문자 읽기 권한이 허용되지 않음", granted(perms[0]))
    }

    @Test fun c_read() {
        assertTrue(Sms.canRead(ctx))
        val out = Sms.recent(ctx, 5, "")
        val lines = out.lines().count { it.contains("받음←") || it.contains("보냄→") }
        Log.i("OneSms", "recent lines=$lines")
        assertTrue("최근 문자를 한 건도 못 읽음", lines > 0)
    }

    /** 위치: 권한이 없을 때 날씨·근처 부탁이 쓰는 길(Device.locationOrAsk)이 허용 창을 띄우는지. 창은 사람이 누른다(40초 기다림) */
    @Test fun e_locationAsk() {
        val act = inst.startActivitySync(Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        Thread.sleep(3000)
        Log.i("OneSms", "loc before granted=${granted(Manifest.permission.ACCESS_COARSE_LOCATION)} asker=${Perms.asker != null}")
        var got: Pair<Double, Double>? = null
        val t = Thread { got = Device.locationOrAsk(act) }.apply { start() }
        t.join(40_000)
        Log.i("OneSms", "loc after granted=${granted(Manifest.permission.ACCESS_COARSE_LOCATION)} got=${got != null} waiting=${t.isAlive}")
    }

    /** 보내기: -e sms_to <번호> 를 줬을 때만 실제로 보낸다 */
    @Test fun d_send() {
        val to = InstrumentationRegistry.getArguments().getString("sms_to") ?: run { Log.i("OneSms", "send skipped"); return }
        assertTrue(Sms.canSend(ctx))
        val r = Sms.send(ctx, to, "김치닷 원스토어판 문자 시험")
        Log.i("OneSms", "send result=$r")
        Thread.sleep(8000)
    }
}
