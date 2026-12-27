package com.tasomaniac.openwith.extensions

import android.content.Intent

fun Intent.isHttp() = "http".equals(scheme, ignoreCase = true) || "https".equals(scheme, ignoreCase = true)
