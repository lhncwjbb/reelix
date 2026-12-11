package com.reelix.app

import android.content.Context
import android.util.AttributeSet
import android.widget.FrameLayout

class AspectFrameLayout @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyle: Int = 0
) : FrameLayout(context, attrs, defStyle) {

    var ratio: Float = 3f / 4f

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        val width = measuredWidth
        if (width > 0) {
            val height = (width / ratio).toInt()
            setMeasuredDimension(width, height)
        }
    }
}
