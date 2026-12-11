package com.reelix.app

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView

fun Context.dp(v: Float): Int = (v * resources.displayMetrics.density + 0.5f).toInt()
fun Context.dp(v: Int): Int = dp(v.toFloat())

fun uiText(ctx: Context, s: String, size: Float, color: Int, bold: Boolean = false): TextView {
    val t = TextView(ctx)
    t.text = s
    t.textSize = size
    t.setTextColor(color)
    if (bold) t.typeface = Typeface.DEFAULT_BOLD
    return t
}

fun uiSection(ctx: Context, s: String, color: Int): TextView {
    val t = uiText(ctx, s, 11.5f, color)
    val lp = LinearLayout.LayoutParams(-1, -2)
    lp.topMargin = ctx.dp(18f)
    lp.bottomMargin = ctx.dp(7f)
    lp.leftMargin = ctx.dp(4f)
    t.layoutParams = lp
    return t
}

fun uiButton(ctx: Context, label: String, color: Int, onClick: () -> Unit): TextView {
    val b = uiText(ctx, label, 13f, color)
    b.gravity = Gravity.CENTER
    b.setBackgroundResource(R.drawable.bg_btn_ghost)
    val lp = LinearLayout.LayoutParams(0, ctx.dp(42f), 1f)
    b.layoutParams = lp
    b.isClickable = true
    b.setOnClickListener { onClick() }
    return b
}

fun uiDanger(ctx: Context, label: String, onClick: () -> Unit): TextView {
    return uiButton(ctx, label, Color.parseColor("#FFFF5A6E"), onClick)
}

fun uiDivider(ctx: Context, color: Int): View {
    val v = View(ctx)
    v.setBackgroundColor(color)
    val lp = LinearLayout.LayoutParams(-1, 1)
    lp.topMargin = ctx.dp(10f)
    lp.bottomMargin = ctx.dp(10f)
    v.layoutParams = lp
    return v
}
