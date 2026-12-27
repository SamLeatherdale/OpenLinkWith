package com.tasomaniac.openwith.extensions

import android.annotation.SuppressLint
import android.content.Intent
import androidx.core.app.ShareCompat
import java.util.regex.Pattern

@Suppress("MaxLineLength")
private val URL_PATTERN = Pattern.compile(
    "\\b((?:[a-z][\\w-]+:(?:/{1,3}|[a-z0-9%])|www\\d{0,3}[.]|[a-z0-9.\\-]+[.][a-z]{2,4}/)(?:[^\\s()<>]+|\\(([^\\s()<>]+|(\\([^\\s()<>]+\\)))*\\))+(?:\\(([^\\s()<>]+|(\\([^\\s()<>]+\\)))*\\)|[^\\s`!()\\[\\]{};:'\".,<>?«»“”‘’]))",
    Pattern.CASE_INSENSITIVE
)

private val SCHEME_WITH_AUTHORITY_PATTERN = Pattern.compile("^[a-zA-Z][a-zA-Z0-9+.-]*://")
private val NON_AUTHORITY_SCHEME_PATTERN = Pattern.compile("^(mailto|magnet|tel|sms|geo|data):", Pattern.CASE_INSENSITIVE)
private val REDACT_URL_PATTERN = Regex(
    "([a-zA-Z][a-zA-Z0-9+.-]*://)[^\\s,;}\\]\\)\"']+|\\b(mailto|magnet|tel|sms|geo|data):[^\\s,;}\\]\\)\"']+",
    RegexOption.IGNORE_CASE
)

fun String?.urlScheme(): String {
    if (this == null) return "unknown"
    val colon = indexOf(':')
    if (colon <= 0) return "unknown"
    val candidate = substring(0, colon)
    return if (candidate.matches(Regex("^[a-zA-Z][a-zA-Z0-9+.-]*$"))) {
        candidate.lowercase()
    } else {
        "unknown"
    }
}

fun redactUrls(message: String): String =
    REDACT_URL_PATTERN.replace(message) { match ->
        val authorityPrefix = match.groupValues[1]
        if (authorityPrefix.isNotEmpty()) {
            "$authorityPrefix[redacted]"
        } else {
            "${match.groupValues[2].lowercase()}:[redacted]"
        }
    }

fun Intent.extractUrlFrom(reader: ShareCompat.IntentReader): String? {
    val data = dataString
    if (data != null && hasUriScheme(data)) {
        // file:// URIs fail with FileUriExposedException across apps on Android 7+.
        return if (data.startsWith("file://", ignoreCase = true)) null else data
    }
    val text: CharSequence? = data ?: reader.text ?: getExtraSelectedText(this)
    val firstUrl = text?.findFirstUrl()
    return fixHttpPrefix(firstUrl)
}

fun CharSequence.findFirstUrl(): String? {
    val matcher = URL_PATTERN.matcher(this)
    if (!matcher.find()) {
        return null
    }
    val url = matcher.group()
    return if (url.startsWith("file://", ignoreCase = true)) {
        null
    } else {
        url
    }
}

internal fun hasUriScheme(url: String): Boolean {
    return SCHEME_WITH_AUTHORITY_PATTERN.matcher(url).find() ||
        NON_AUTHORITY_SCHEME_PATTERN.matcher(url).find()
}

internal fun fixHttpPrefix(url: String?): String? {
    if (url == null) {
        return null
    }
    return if (hasUriScheme(url)) {
        url
    } else {
        "https://$url"
    }
}

@SuppressLint("InlinedApi")
private fun getExtraSelectedText(intent: Intent): CharSequence? {
    return intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)
}
