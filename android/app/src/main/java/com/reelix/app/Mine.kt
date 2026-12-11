package com.reelix.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.widget.SwitchCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val ACCENT = "#FFFF2D55"

fun MainActivity.speedKey(): String =
    if (speed == speed.toInt().toFloat()) speed.toInt().toString() else speed.toString()

fun MainActivity.buildMine() {
    val ctx = this
    val light = theme == "light"
    val text = if (light) Color.parseColor("#FF141518") else Color.WHITE
    val dim = if (light) Color.parseColor("#FF7A8089") else Color.parseColor("#FF989EA6")
    val hint = if (light) Color.parseColor("#FF9AA0A8") else Color.parseColor("#FF6E747C")
    val line = if (light) Color.parseColor("#FFE5E8EC") else Color.parseColor("#FF23262B")
    val cardBg = if (light) R.drawable.bg_card_light else R.drawable.bg_card
    val accent = Color.parseColor(ACCENT)

    mineInner.removeAllViews()
    mineInner.setPadding(ctx.dp(18), ctx.dp(28), ctx.dp(18), ctx.dp(88))

    fun card(block: (LinearLayout) -> Unit): LinearLayout {
        val c = LinearLayout(ctx)
        c.orientation = LinearLayout.VERTICAL
        c.setBackgroundResource(cardBg)
        c.setPadding(ctx.dp(14), ctx.dp(6), ctx.dp(14), ctx.dp(6))
        block(c)
        val lp = LinearLayout.LayoutParams(-1, -2)
        c.layoutParams = lp
        return c
    }

    fun section(title: String) {
        mineInner.addView(uiSection(ctx, title, hint))
    }

    fun rule(): View {
        val v = View(ctx)
        v.setBackgroundColor(line)
        v.layoutParams = LinearLayout.LayoutParams(-1, 1)
        return v
    }

    fun segRow(title: String, options: List<Pair<String, String>>, current: String, onChange: (String) -> Unit): View {
        val row = LinearLayout(ctx)
        row.orientation = LinearLayout.VERTICAL
        row.setPadding(0, ctx.dp(11), 0, ctx.dp(11))
        row.addView(uiText(ctx, title, 13f, text))
        val seg = LinearLayout(ctx)
        seg.orientation = LinearLayout.HORIZONTAL
        seg.setBackgroundResource(R.drawable.bg_seg)
        seg.setPadding(ctx.dp(3), ctx.dp(3), ctx.dp(3), ctx.dp(3))
        val slp = LinearLayout.LayoutParams(-1, ctx.dp(34))
        slp.topMargin = ctx.dp(9)
        seg.layoutParams = slp
        options.forEach { (value, label) ->
            val on = value == current || label == current || label.removeSuffix("x") == current.removeSuffix("x")
            val tv = uiText(ctx, label, 12.5f, if (on) Color.WHITE else if (light) Color.parseColor("#FF5B626B") else Color.parseColor("#FFA8AEB6"), on)
            tv.gravity = Gravity.CENTER
            tv.setBackgroundResource(if (on) R.drawable.bg_seg_on else R.drawable.bg_seg_off)
            tv.layoutParams = LinearLayout.LayoutParams(0, -1, 1f)
            tv.isClickable = true
            tv.setOnClickListener { onChange(value) }
            seg.addView(tv)
        }
        row.addView(seg)
        return row
    }

    fun switchRow(title: String, sub: String, value: Boolean, onChange: (Boolean) -> Unit): View {
        val row = LinearLayout(ctx)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(0, ctx.dp(13), 0, ctx.dp(13))
        val left = LinearLayout(ctx)
        left.orientation = LinearLayout.VERTICAL
        left.layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        left.addView(uiText(ctx, title, 13.5f, text))
        if (sub.isNotEmpty()) {
            val s = uiText(ctx, sub, 11f, dim)
            s.layoutParams = LinearLayout.LayoutParams(-1, -2).also { it.topMargin = ctx.dp(3) }
            left.addView(s)
        }
        row.addView(left)
        val sw = SwitchCompat(ctx)
        sw.isChecked = value
        sw.thumbTintList = ColorStateList(arrayOf(intArrayOf(-android.R.attr.state_checked), intArrayOf(android.R.attr.state_checked)), intArrayOf(Color.parseColor("#FFF2F3F5"), Color.WHITE))
        sw.trackTintList = ColorStateList(arrayOf(intArrayOf(-android.R.attr.state_checked), intArrayOf(android.R.attr.state_checked)), intArrayOf(if (light) Color.parseColor("#FFD3D7DC") else Color.parseColor("#FF3A3E45"), accent))
        sw.setOnCheckedChangeListener { _, checked -> onChange(checked) }
        row.addView(sw)
        return row
    }

    fun valueRow(title: String, value: String, sub: String, onClick: () -> Unit): View {
        val row = LinearLayout(ctx)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(0, ctx.dp(14), 0, ctx.dp(14))
        val left = LinearLayout(ctx)
        left.orientation = LinearLayout.VERTICAL
        left.layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        left.addView(uiText(ctx, title, 13.5f, text))
        if (sub.isNotEmpty()) {
            val s = uiText(ctx, sub, 11f, dim)
            s.layoutParams = LinearLayout.LayoutParams(-1, -2).also { it.topMargin = ctx.dp(3) }
            left.addView(s)
        }
        row.addView(left)
        row.addView(uiText(ctx, value, 12.5f, dim))
        val arrow = ImageView(ctx)
        arrow.setImageResource(R.drawable.ic_arrow)
        arrow.setColorFilter(dim)
        val alp = LinearLayout.LayoutParams(ctx.dp(15), ctx.dp(15))
        alp.leftMargin = ctx.dp(6)
        arrow.layoutParams = alp
        row.addView(arrow)
        row.isClickable = true
        row.setOnClickListener { onClick() }
        return row
    }

    fun buttonRow(label: String, danger: Boolean, onClick: () -> Unit): View {
        val b = uiText(ctx, label, 13.5f, if (danger) Color.parseColor("#FFFF5A6E") else text)
        b.gravity = Gravity.CENTER
        b.setPadding(0, ctx.dp(15), 0, ctx.dp(15))
        b.isClickable = true
        b.setOnClickListener { onClick() }
        return b
    }

    val brand = LinearLayout(ctx)
    brand.orientation = LinearLayout.VERTICAL
    brand.gravity = Gravity.CENTER_HORIZONTAL
    brand.setBackgroundResource(cardBg)
    brand.setPadding(ctx.dp(16), ctx.dp(22), ctx.dp(16), ctx.dp(22))
    mineInner.addView(brand, LinearLayout.LayoutParams(-1, -2))

    val titleRow = LinearLayout(ctx)
    titleRow.orientation = LinearLayout.HORIZONTAL
    titleRow.gravity = Gravity.CENTER_VERTICAL
    val logoWrap = LinearLayout(ctx)
    logoWrap.setBackgroundResource(R.drawable.bg_logo)
    logoWrap.gravity = Gravity.CENTER
    val logo = ImageView(ctx)
    logo.setImageResource(R.drawable.ic_logo)
    logoWrap.addView(logo, LinearLayout.LayoutParams(ctx.dp(22), ctx.dp(22)))
    val llp = LinearLayout.LayoutParams(ctx.dp(50), ctx.dp(50))
    llp.rightMargin = ctx.dp(12)
    titleRow.addView(logoWrap, llp)
    val txtCol = LinearLayout(ctx)
    txtCol.orientation = LinearLayout.VERTICAL
    txtCol.gravity = Gravity.CENTER_VERTICAL
    txtCol.addView(uiText(ctx, "Reelix", 21f, text, true), LinearLayout.LayoutParams(-2, -2))
    val tag = uiText(ctx, "NAS短视频播放器", 11f, dim)
    txtCol.addView(tag, LinearLayout.LayoutParams(-2, -2).also { it.topMargin = ctx.dp(3) })
    titleRow.addView(txtCol, LinearLayout.LayoutParams(-2, -2))
    titleRow.gravity = Gravity.CENTER_VERTICAL
    brand.addView(titleRow, LinearLayout.LayoutParams(-2, -2))

    val subRow = uiText(ctx, "v" + BuildConfig.VERSION_NAME + "   ·   作者：lhncwjbb", 11.5f, dim)
    subRow.gravity = Gravity.CENTER
    brand.addView(subRow, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = ctx.dp(8) })

    section("外观")
    mineInner.addView(card {
        it.addView(segRow("主题", listOf("dark" to "深色", "light" to "浅色"), theme) { v ->
            theme = v
            prefs.theme = v
            applyThemeChrome()
            syncSetting("theme", v)
            buildMine()
        })
    })

    section("播放")
    mineInner.addView(card {
        it.addView(segRow("画面填充", listOf("contain" to "适应全片", "cover" to "铺满画面"), fit) { v ->
            fit = v
            prefs.fit = v
            applyFitToViews()
            updateRailState()
            syncSetting("fit", v)
            buildMine()
        })
        it.addView(rule())
        it.addView(segRow("默认倍速", listOf("0.5" to "0.5x", "1" to "1x", "1.25" to "1.25x", "1.5" to "1.5x", "2" to "2x"), speedKey()) { v ->
            speed = v.toFloat()
            prefs.speed = speed
            player.setPlaybackSpeed(speed)
            updateRailState()
            syncSetting("speed", v)
            buildMine()
        })
        it.addView(rule())
        it.addView(switchRow("启动静音", "每次打开 APP 都默认静音", startMute) { v ->
            startMute = v
            prefs.startMute = v
            muted = v
            player.volume = if (v) 0f else volumeValue
            updateRailState()
            syncSetting("start_mute", if (v) "1" else "0")
        })
        it.addView(rule())
        it.addView(switchRow("单条循环", "一条视频播完自动重播", singleLoop) { v ->
            singleLoop = v
            prefs.loopSingle = v
            syncSetting("loop_single", if (v) "1" else "0")
        })
        it.addView(rule())
        it.addView(switchRow("自动转码", "播放失败时自动转码兜底", autoTranscode) { v ->
            autoTranscode = v
            prefs.autoTranscode = v
            syncSetting("transcode_auto", if (v) "1" else "0")
        })
    })

    section("内容")
    mineInner.addView(card {
        it.addView(valueRow("视频目录", if (prefs.folder.isEmpty()) "全部目录" else prefs.folder, "只播放该目录下的视频") {
            pickFolder()
        })
        it.addView(rule())
        it.addView(valueRow("重新扫描媒体库", "检测新增或删除的视频", "") {
            toast("正在扫描…")
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    api.rescan()
                    withContext(Dispatchers.Main) {
                        toast("扫描完成")
                        gridTab = ""
                        reloadDeck()
                    }
                } catch (e: Exception) {
                    withContext(Dispatchers.Main) { toast("扫描失败：${e.message}") }
                }
            }
        })
        it.addView(rule())
        it.addView(valueRow("重建缩略图", "封面异常时重新生成", "") {
            toast("已提交重建任务")
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    api.rebuildThumbs()
                    withContext(Dispatchers.Main) { toast("缩略图重建中") }
                } catch (e: Exception) {
                    withContext(Dispatchers.Main) { toast("提交失败：${e.message}") }
                }
            }
        })
    })

    section("账号")
    mineInner.addView(card {
        it.addView(valueRow("当前账号", prefs.username, "登录 NAS 的管理员账号") { editAccount() })
        it.addView(rule())
        it.addView(buttonRow("修改账号或密码", false) { editAccount() })
    })

    section("数据")
    mineInner.addView(card {
        it.addView(buttonRow("导出收藏清单", false) { exportFav() })
    })

    section("登录")
    mineInner.addView(card {
        it.addView(buttonRow("退出登录", true) { confirmLogout() })
    })

    val about = uiText(ctx, "Reelix for Android · " + BuildConfig.VERSION_NAME + "\nNAS短视频播放·直连NAS后端", 11f, hint)
    about.gravity = Gravity.CENTER
    about.setLineSpacing(ctx.dp(3).toFloat(), 1f)
    about.layoutParams = LinearLayout.LayoutParams(-1, -2).also { it.topMargin = ctx.dp(22) }
    mineInner.addView(about)
}

fun MainActivity.pickFolder() {
    val names = ArrayList<String>()
    names.add("全部目录")
    folderNames.forEach { names.add("${it.first}  (${it.second})") }
    AlertDialog.Builder(this)
        .setTitle("选择视频目录")
        .setItems(names.toTypedArray()) { _, which ->
            val v = if (which == 0) "" else folderNames[which - 1].first
            prefs.folder = v
            toast("目录已切换")
            buildMine()
            reloadDeck()
        }
        .setNegativeButton("取消", null)
        .show()
}

fun MainActivity.editAccount() {
    val ctx = this
    val box = LinearLayout(ctx)
    box.orientation = LinearLayout.VERTICAL
    box.setPadding(ctx.dp(18), ctx.dp(8), ctx.dp(18), ctx.dp(4))

    fun field(label: String, value: String, pwd: Boolean): EditText {
        val t = uiText(ctx, label, 11.5f, Color.parseColor("#FF989EA6"))
        t.layoutParams = LinearLayout.LayoutParams(-1, -2).also { it.topMargin = ctx.dp(12) }
        box.addView(t)
        val e = EditText(ctx)
        e.setText(value)
        e.textSize = 14f
        e.setTextColor(Color.WHITE)
        e.setBackgroundResource(R.drawable.bg_input)
        e.setPadding(ctx.dp(13), ctx.dp(11), ctx.dp(13), ctx.dp(11))
        e.isSingleLine = true
        if (pwd) e.inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
        e.layoutParams = LinearLayout.LayoutParams(-1, -2).also { it.topMargin = ctx.dp(6) }
        box.addView(e)
        return e
    }

    val old = field("当前密码", "", true)
    val user = field("新账号", prefs.username, false)
    val pwd = field("新密码（留空不改）", "", true)

    AlertDialog.Builder(ctx)
        .setTitle("修改账号 / 密码")
        .setView(box)
        .setPositiveButton("保存") { _, _ ->
            val o = old.text.toString()
            val u = user.text.toString().trim()
            val p = pwd.text.toString()
            if (o.isEmpty() || u.isEmpty()) {
                toast("请填写当前密码和新账号")
                return@setPositiveButton
            }
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    api.account(o, u, p)
                    prefs.username = u
                    prefs.cookie = ""
                    withContext(Dispatchers.Main) {
                        toast("已保存，请用新账号密码重新登录")
                        android.os.Handler(mainLooper).postDelayed({ logout() }, 700)
                    }
                } catch (e: Exception) {
                    withContext(Dispatchers.Main) { toast("保存失败：${e.message}") }
                }
            }
        }
        .setNegativeButton("取消", null)
        .show()
}

fun MainActivity.exportFav() {
    CoroutineScope(Dispatchers.IO).launch {
        try {
            val text = api.exportFavorites()
            withContext(Dispatchers.Main) {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("Reelix 收藏", text))
                val lines = text.lines().count { it.isNotBlank() }
                toast("收藏清单已复制（$lines 行）")
            }
        } catch (e: Exception) {
            withContext(Dispatchers.Main) { toast("导出失败：${e.message}") }
        }
    }
}

fun MainActivity.confirmLogout() {
    AlertDialog.Builder(this)
        .setTitle("退出登录")
        .setMessage("退出后需要重新输入账号密码。")
        .setPositiveButton("退出") { _, _ -> logout() }
        .setNegativeButton("取消", null)
        .show()
}
