package com.tasomaniac.openwith.redirect

import com.tasomaniac.openwith.rx.SchedulingStrategy
import io.reactivex.Single
import okhttp3.Call
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit.SECONDS
import javax.inject.Inject

class RedirectFixer(
    client: OkHttpClient,
    private val scheduling: SchedulingStrategy,
    private val timeoutInSec: Int,
    private val maxRedirects: Int = DEFAULT_MAX_REDIRECTS
) {

    @Inject
    constructor(client: OkHttpClient, scheduling: SchedulingStrategy) : this(
        client,
        scheduling,
        DEFAULT_TIMEOUT_IN_SEC,
        DEFAULT_MAX_REDIRECTS
    )

    private val client = client.newBuilder()
        .connectTimeout(2, SECONDS)
        .readTimeout(2, SECONDS)
        .writeTimeout(2, SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    @Volatile private var call: Call? = null
    @Volatile private var lastUrl: HttpUrl? = null
    @Volatile private var cancelled = false

    data class RedirectResult(
        val url: HttpUrl,
        val completed: Boolean
    )

    fun followRedirects(url: HttpUrl): Single<HttpUrl> =
        resolveRedirects(url).map(RedirectResult::url)

    fun resolveRedirects(url: HttpUrl): Single<RedirectResult> {
        this.lastUrl = url
        this.cancelled = false
        return Single
            .fromCallable { doFollowRedirects(url) }
            .timeout(timeoutInSec.toLong(), SECONDS)
            .doOnError { cancel() }
            .onErrorReturn { RedirectResult(lastUrl ?: url, completed = false) }
            .doOnDispose { cancel() }
            .compose(scheduling.forSingle())
    }

    private fun cancel() {
        cancelled = true
        call?.cancel()
    }

    private fun doFollowRedirects(startUrl: HttpUrl): RedirectResult {
        val visited = mutableSetOf<HttpUrl>()
        var currentUrl = startUrl
        var redirectsFollowed = 0

        while (!cancelled && redirectsFollowed < maxRedirects && visited.add(currentUrl)) {
            val unwrapped = unwrapKnownRedirect(currentUrl)
            if (unwrapped != null) {
                currentUrl = unwrapped
                lastUrl = currentUrl
                redirectsFollowed++
                continue
            }

            when (val step = fetchNextUrl(currentUrl)) {
                is RedirectStep.Next -> {
                    currentUrl = step.url
                    lastUrl = currentUrl
                    redirectsFollowed++
                }
                RedirectStep.Done -> return RedirectResult(currentUrl, completed = true)
                RedirectStep.Error -> return RedirectResult(currentUrl, completed = false)
            }
        }

        return RedirectResult(currentUrl, completed = false)
    }

    internal fun unwrapKnownRedirect(url: HttpUrl): HttpUrl? {
        if (url.encodedPath == "/url" && (url.host == "google.com" || url.host == "www.google.com")) {
            return url.queryParameter("q")?.toHttpUrlOrNull()
        }
        return null
    }

    private fun fetchNextUrl(url: HttpUrl): RedirectStep {
        val call = client.newCall(request(url))
        this.call = call
        if (cancelled) {
            call.cancel()
            return RedirectStep.Error
        }
        return try {
            call.execute().use { response ->
                when {
                    response.isRedirect -> {
                        val nextUrl = response.header("Location")?.let { url.resolve(it) }
                        if (nextUrl != null) RedirectStep.Next(nextUrl) else RedirectStep.Done
                    }
                    response.isSuccessful -> {
                        val nextUrl = extractMetaRefreshUrl(url, response)
                        if (nextUrl != null) RedirectStep.Next(nextUrl) else RedirectStep.Done
                    }
                    isTransientFailure(response.code) -> RedirectStep.Error
                    else -> RedirectStep.Done
                }
            }
        } catch (ignored: IOException) {
            RedirectStep.Error
        }
    }

    private fun isTransientFailure(code: Int): Boolean =
        code == 408 || code == 429 || code in 500..599

    private fun extractMetaRefreshUrl(baseUrl: HttpUrl, response: Response): HttpUrl? {
        val contentType = response.header("Content-Type") ?: return null
        if (!contentType.contains("text/html", ignoreCase = true)) {
            return null
        }
        val bodyPrefix = response.peekBody(MAX_META_REFRESH_BYTES).string()
        val activeHtml = INACTIVE_HTML_REGEX.replace(bodyPrefix, "")
        for (metaMatch in META_TAG_REGEX.findAll(activeHtml)) {
            val attrs = parseHtmlAttributes(metaMatch.value)
            if (!"refresh".equals(attrs["http-equiv"], ignoreCase = true)) continue
            val rawContent = attrs["content"] ?: continue
            val decodedContent = decodeHtmlEntities(rawContent)
            val target = META_REFRESH_URL_REGEX.firstNonEmptyGroup(decodedContent)?.trim() ?: continue
            return baseUrl.resolve(target)
        }
        return null
    }

    private fun parseHtmlAttributes(tag: String): Map<String, String> {
        val attrs = mutableMapOf<String, String>()
        var i = 0
        // Skip opening "<meta" tag name
        while (i < tag.length && !tag[i].isWhitespace() && tag[i] != '>' && tag[i] != '/') {
            i++
        }
        while (i < tag.length) {
            while (i < tag.length && (tag[i].isWhitespace() || tag[i] == '/')) i++
            if (i >= tag.length || tag[i] == '>') break

            val nameStart = i
            while (i < tag.length && !tag[i].isWhitespace() && tag[i] != '=' && tag[i] != '>' && tag[i] != '/') {
                i++
            }
            if (i == nameStart) {
                i++
                continue
            }
            val name = tag.substring(nameStart, i).lowercase()
            while (i < tag.length && tag[i].isWhitespace()) i++

            val value = if (i < tag.length && tag[i] == '=') {
                i++
                while (i < tag.length && tag[i].isWhitespace()) i++
                if (i < tag.length && (tag[i] == '"' || tag[i] == '\'')) {
                    val quote = tag[i++]
                    val valStart = i
                    while (i < tag.length && tag[i] != quote) i++
                    val quoted = tag.substring(valStart, i)
                    if (i < tag.length) i++
                    quoted
                } else {
                    val valStart = i
                    while (i < tag.length && !tag[i].isWhitespace() && tag[i] != '>') i++
                    tag.substring(valStart, i)
                }
            } else {
                ""
            }
            if (!attrs.containsKey(name)) {
                attrs[name] = value
            }
        }
        return attrs
    }

    internal fun decodeHtmlEntities(input: String): String =
        HTML_ENTITY_REGEX.replace(input) { match ->
            val entity = match.groupValues[1]
            when {
                entity.startsWith("#x", ignoreCase = true) ->
                    entity.substring(2).toIntOrNull(16)?.let(::codePointToString)
                entity.startsWith("#") ->
                    entity.substring(1).toIntOrNull(10)?.let(::codePointToString)
                else -> NAMED_HTML_ENTITIES[entity.lowercase()]
            } ?: match.value
        }

    private fun codePointToString(codePoint: Int): String? =
        if (Character.isValidCodePoint(codePoint)) String(Character.toChars(codePoint)) else null

    private fun Regex.firstNonEmptyGroup(input: CharSequence): String? =
        find(input)?.groupValues?.drop(1)?.firstOrNull { it.isNotEmpty() }

    private fun request(httpUrl: HttpUrl) = Request.Builder().url(httpUrl).build()

    private sealed class RedirectStep {
        data class Next(val url: HttpUrl) : RedirectStep()
        object Done : RedirectStep()
        object Error : RedirectStep()
    }

    companion object {
        private const val DEFAULT_TIMEOUT_IN_SEC = 5
        private const val DEFAULT_MAX_REDIRECTS = 10
        private const val MAX_META_REFRESH_BYTES = 8L * 1024L

        private val INACTIVE_HTML_REGEX = Regex(
            "<!--.*?(?:-->|$)|<(script|style)\\b[^>]*>.*?(?:</\\1\\s*>|$)",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        private val META_TAG_REGEX = Regex(
            "<meta\\b(?:[^\"'>]|\"[^\"]*\"|'[^']*')*>",
            RegexOption.IGNORE_CASE
        )
        private val META_REFRESH_URL_REGEX = Regex(
            "url\\s*=\\s*(?:\"([^\"]+)\"|'([^']+)'|(.+))",
            RegexOption.IGNORE_CASE
        )
        private val HTML_ENTITY_REGEX = Regex("&(#x[0-9a-fA-F]+|#[0-9]+|[a-zA-Z]+);")
        private val NAMED_HTML_ENTITIES = mapOf(
            "amp" to "&",
            "lt" to "<",
            "gt" to ">",
            "quot" to "\"",
            "apos" to "'",
            "equals" to "=",
            "sol" to "/",
            "colon" to ":",
            "semi" to ";",
            "num" to "#",
            "quest" to "?",
            "percnt" to "%"
        )
    }
}
