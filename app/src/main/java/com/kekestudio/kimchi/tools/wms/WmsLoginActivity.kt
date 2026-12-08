package com.kekestudio.kimchi.tools.wms

import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.WindowManager
import android.widget.EditText
import android.widget.ScrollView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.kekestudio.kimchi.BuildConfig
import com.kekestudio.kimchi.Prefs.wmsUrl
import com.kekestudio.kimchi.R
import com.kekestudio.kimchi.Ui
import com.kekestudio.kimchi.Ui.MATCH
import com.kekestudio.kimchi.Ui.WRAP
import com.kekestudio.kimchi.Ui.c
import com.kekestudio.kimchi.Ui.dp
import com.kekestudio.kimchi.Ui.iconBtn
import com.kekestudio.kimchi.Ui.lp
import com.kekestudio.kimchi.Ui.pill
import com.kekestudio.kimchi.Ui.regular
import com.kekestudio.kimchi.Ui.round
import com.kekestudio.kimchi.Ui.text

/**
 * [VVF 포크] 설정 > WMS 연결. 서버 주소와 내 계정(이메일·비밀번호)으로 `/api/agent/auth/login` 에 로그인해 토큰만 금고에 둔다.
 * 비밀번호는 저장하지 않고, 여기서 적은 서버에만 보낸다. AI 대화로는 비밀번호를 받지 않는다(이 화면만).
 */
class WmsLoginActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!BuildConfig.DEBUG) window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        draw()
    }

    private fun field(hint: String, value: String, secret: Boolean = false) = EditText(this).apply {
        this.hint = hint; setText(value); typeface = regular(); textSize = 16f
        setTextColor(c(R.color.ink)); setHintTextColor(c(R.color.sub))
        background = round(c(R.color.card), dp(14).toFloat()); setPadding(dp(14), dp(12), dp(14), dp(12))
        inputType = if (secret) InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD else InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
    }

    private fun draw() {
        val box = Ui.vbox(this).apply { setPadding(dp(20), dp(12), dp(20), dp(30)) }
        fun gap() = lp(MATCH, WRAP).apply { topMargin = dp(12) }
        val top = Ui.hbox(this).apply { gravity = Gravity.CENTER_VERTICAL }
        top.addView(iconBtn(R.drawable.ic5_arrow_left, "뒤로") { finish() }, lp(dp(44), dp(44)).apply { marginEnd = dp(10) })
        top.addView(text("WMS 연결", 22f, c(R.color.ink), true), lp(0, WRAP, 1f))
        box.addView(top)
        box.addView(text("창고 시스템 서버 주소와 내 계정으로 로그인해요. 비밀번호는 폰에 남지 않아요.", 14f, c(R.color.sub)), gap())
        val connected = WmsApi.connected(this)
        box.addView(text(if (connected) "연결됨 · " + WmsApi.userLine(this) else "연결 안 됨", 14f, c(R.color.ink), true), gap())

        val url = field("서버 주소 (예: wms.visionventory.com)", wmsUrl)
        val email = field("이메일", "")
        val pw = field("비밀번호", "", secret = true)
        box.addView(url, gap()); box.addView(email, gap()); box.addView(pw, gap())
        box.addView(pill("로그인", c(R.color.card), c(R.color.ink)) { v ->
            v.isEnabled = false
            val b = url.text.toString(); val e = email.text.toString(); val p = pw.text.toString()
            Thread {
                val r = WmsApi.login(this, b, e, p)
                runOnUiThread {
                    v.isEnabled = true
                    r.onSuccess { Toast.makeText(this, "연결됨 · $it", Toast.LENGTH_SHORT).show(); draw() }
                        .onFailure { Toast.makeText(this, it.message ?: "로그인 실패", Toast.LENGTH_LONG).show() }
                }
            }.start()
        }, gap())
        if (connected) box.addView(pill("연결 끊기", c(R.color.card), c(R.color.sub)) { WmsApi.logout(this); draw() }, gap())
        setContentView(ScrollView(this).apply { addView(box) })
    }
}
