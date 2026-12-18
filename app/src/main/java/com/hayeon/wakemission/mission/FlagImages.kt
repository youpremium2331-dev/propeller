package com.hayeon.wakemission.mission

import android.content.Context
import android.widget.ImageView

/** 국기 PNG 리소스(`res/drawable-nodpi/flag_<code>.png`)를 화면에 쓰기 위한 도우미. */
object FlagImages {

    fun resId(context: Context, code: String): Int =
        context.resources.getIdentifier("flag_$code", "drawable", context.packageName)

    fun imageView(context: Context, code: String): ImageView = ImageView(context).apply {
        scaleType = ImageView.ScaleType.FIT_CENTER
        val id = resId(context, code)
        if (id != 0) setImageResource(id)
        contentDescription = "국기"
    }
}
