package com.reelix.app

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class LoginActivity : AppCompatActivity() {

    private lateinit var prefs: Prefs
    private lateinit var inputServer: EditText
    private lateinit var inputUser: EditText
    private lateinit var inputPwd: EditText
    private lateinit var btnLogin: Button
    private lateinit var errText: TextView
    private lateinit var loading: ProgressBar

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).isAppearanceLightStatusBars = false
        setContentView(R.layout.activity_login)

        prefs = Prefs(this)

        inputServer = findViewById(R.id.inputServer)
        inputUser = findViewById(R.id.inputUser)
        inputPwd = findViewById(R.id.inputPwd)
        btnLogin = findViewById(R.id.btnLogin)
        errText = findViewById(R.id.loginErr)
        loading = findViewById(R.id.loginLoading)

        inputServer.setText(prefs.server)
        inputUser.setText(prefs.username)

        btnLogin.setOnClickListener { doLogin() }

        if (prefs.logged && prefs.server.isNotBlank()) {
            autoEnter()
        }
    }

    private fun autoEnter() {
        val api = Api(prefs)
        loading.visibility = View.VISIBLE
        CoroutineScope(Dispatchers.IO).launch {
            val ok = try {
                val s = api.session()
                s.optBoolean("logged_in", false)
            } catch (_: Exception) {
                false
            }
            withContext(Dispatchers.Main) {
                loading.visibility = View.GONE
                if (ok) {
                    openMain()
                } else {
                    prefs.clearSession()
                }
            }
        }
    }

    private fun doLogin() {
        val server = Api.normalize(inputServer.text.toString())
        val user = inputUser.text.toString().trim()
        val pwd = inputPwd.text.toString()
        errText.text = ""
        if (server.isBlank()) {
            errText.text = "请填写服务器地址"
            return
        }
        if (user.isBlank() || pwd.isBlank()) {
            errText.text = "请填写账号和密码"
            return
        }
        prefs.server = server
        prefs.username = user
        val api = Api(prefs)
        loading.visibility = View.VISIBLE
        btnLogin.isEnabled = false
        CoroutineScope(Dispatchers.IO).launch {
            var msg: String? = null
            try {
                api.login(user, pwd)
                val s = api.session()
                if (!s.optBoolean("logged_in", false)) msg = "登录失败，请重试"
            } catch (e: Exception) {
                msg = e.message ?: "无法连接服务器"
            }
            withContext(Dispatchers.Main) {
                loading.visibility = View.GONE
                btnLogin.isEnabled = true
                if (msg == null) {
                    prefs.logged = true
                    openMain()
                } else {
                    errText.text = msg
                }
            }
        }
    }

    private fun openMain() {
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }
}
