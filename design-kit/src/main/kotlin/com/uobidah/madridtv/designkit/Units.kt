package com.uobidah.madridtv.designkit

import android.content.Context
import android.view.View

fun Context.dp(v: Float): Int = (v * resources.displayMetrics.density + 0.5f).toInt()
fun View.dp(v: Float): Int = context.dp(v)
