package com.tasomaniac.openwith.homescreen

import com.tasomaniac.openwith.PerActivity
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody
import okio.Buffer
import timber.log.Timber
import java.io.IOException
import java.util.regex.Pattern
import javax.inject.Inject

@PerActivity
class TitleFetcher @Inject constructor(private val client: OkHttpClient) {

    private var call: Call? = null

    fun cancel() {
        call?.cancel()
    }

    fun fetch(url: String, onSuccess: (title: String?) -> Unit, onFailure: () -> Unit) {
        call?.cancel()
        val httpUrl = url.toHttpUrlOrNull() ?: return
        call = client.newCall(request(httpUrl)).apply {
            enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (!call.isCanceled()) onFailure()
                }

                override fun onResponse(call: Call, response: Response) {
                    if (call.isCanceled()) {
                        response.close()
                        return
                    }
                    if (!response.isSuccessful) {
                        response.close()
                        Timber.tag("Network").e("Fail with response code: %d", response.code)
                        onFailure()
                    } else {
                        val body = response.body
                        if (body == null) {
                            response.close()
                            onFailure()
                        } else {
                            body.use { onSuccess(it.extractTitle()) }
                        }
                    }
                }
            })
        }
    }

    private fun request(httpUrl: HttpUrl) =
        Request.Builder()
            .url(httpUrl)
            .header("User-Agent", "Mozilla/5.0 (Android; Mobile; rv:13.0) Gecko/13.0 Firefox/13.0")
            .build()

    internal fun ResponseBody.extractTitle(): String? {
        val source = source()
        val chunk = ByteArray(READ_CHUNK_BYTES)
        val accumulated = Buffer()
        val pattern = Pattern.compile(TITLE_PATTERN, Pattern.CASE_INSENSITIVE)
        var bytesRead = 0L

        while (bytesRead < MAX_BYTES) {
            val toRead = minOf(chunk.size.toLong(), MAX_BYTES - bytesRead).toInt()
            val read = source.read(chunk, 0, toRead)
            if (read == -1) break
            accumulated.write(chunk, 0, read)
            bytesRead += read

            while (!accumulated.exhausted()) {
                val newlineIndex = accumulated.indexOf('\n'.code.toByte())
                val line = when {
                    newlineIndex != -1L -> accumulated.readUtf8Line() ?: break
                    bytesRead >= MAX_BYTES -> accumulated.readUtf8()
                    else -> break
                }
                extractTitleFromLine(line, pattern)?.let { return it }
                if (line.contains("</head>", ignoreCase = true)) {
                    return null
                }
            }
        }

        if (!accumulated.exhausted()) {
            return extractTitleFromLine(accumulated.readUtf8(), pattern)
        }
        return null
    }

    private fun extractTitleFromLine(line: String, pattern: Pattern): String? {
        val matcher = pattern.matcher(line)
        if (!matcher.find()) return null
        for (i in 1..matcher.groupCount()) {
            val match = matcher.group(i)
            if (match != null) return match
        }
        return null
    }

    companion object {
        internal const val MAX_BYTES = 256L * 1024L
        private const val READ_CHUNK_BYTES = 8192

        @Suppress("MaxLineLength")
        private const val TITLE_PATTERN =
            "<title(?:\\s+(?:[^\"'>]|\"[^\"]*\"|'[^']*')*)?>(.*?)</title>|<meta\\s+property=\"og:title\"\\s+content=\"([^\"]*)\"[^>]*>|<meta\\s+content=\"([^\"]*)\"\\s+property=\"og:title\"[^>]*>"
    }
}
