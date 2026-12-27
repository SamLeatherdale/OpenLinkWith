package com.tasomaniac.openwith.redirect

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import javax.inject.Inject

class UrlFix @Inject constructor(
    private val cleanUrlsPreferences: CleanUrlsPreferences
) {

    fun fixUrls(originalUrl: String): String {
        return if (cleanUrlsPreferences.isEnabled) originalUrl.cleanUpTrackingParams() else originalUrl
    }

    private fun String.cleanUpTrackingParams(): String {
        val httpUrl = toHttpUrlOrNull() ?: return this
        val urlBuilder = httpUrl.newBuilder()
        httpUrl.queryParameterNames
            .filter { cleanUrlsPreferences.cleanUpRegex.containsMatchIn(it) }
            .forEach { urlBuilder.removeAllQueryParameters(it) }
        return urlBuilder.build().toString()
    }
}
