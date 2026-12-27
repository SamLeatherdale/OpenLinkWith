package com.tasomaniac.openwith.homescreen

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.ResponseBody.Companion.asResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import okio.Source
import okio.Timeout
import okio.buffer
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test

class TitleFetcherTest {

    private val fetcher = TitleFetcher(OkHttpClient())

    @Test
    fun extractTitle_doesNotLoopWhenLeadingLinesDoNotMatch() {
        val html = """
            <!DOCTYPE html>
            <html lang="en">
            <head>
              <meta charset="utf-8">
              <title>Example Page</title>
            </head>
            <body>Hello</body>
            </html>
        """.trimIndent()

        assertThat(extract(html)).isEqualTo("Example Page")
    }

    @Test
    fun extractTitle_preservesLiteralLessThanInTitle() {
        val html = "<title>1 < 2</title>"

        assertThat(extract(html)).isEqualTo("1 < 2")
    }

    @Test
    fun extractTitle_respectsQuotedGreaterThanInAttributes() {
        val html = """<title data-note="x > y">Example</title>"""

        assertThat(extract(html)).isEqualTo("Example")
    }

    @Test
    fun extractTitle_matchesOgTitleInEitherAttributeOrder() {
        val ogFirst = """
            <!DOCTYPE html>
            <html><head>
            <meta property="og:title" content="OG First Title">
            </head></html>
        """.trimIndent()
        val contentFirst = """
            <!DOCTYPE html>
            <html><head>
            <meta content="Content First Title" property="og:title">
            </head></html>
        """.trimIndent()

        assertThat(extract(ogFirst)).isEqualTo("OG First Title")
        assertThat(extract(contentFirst)).isEqualTo("Content First Title")
    }

    @Test
    fun extractTitle_stopsAtClosingHeadWithoutTitle() {
        val html = """
            <!DOCTYPE html>
            <html><head><meta charset="utf-8"></head>
            <body><title>Should Not Match Body</title></body>
            </html>
        """.trimIndent()

        assertThat(extract(html)).isNull()
    }

    @Test
    fun extractTitle_stopsAtRawByteCapOnNewlineFreeInput() {
        val totalSize = 1024 * 1024L
        var totalBytesRead = 0L
        val countingSource = object : Source {
            private var remaining = totalSize

            override fun read(sink: Buffer, byteCount: Long): Long {
                if (remaining <= 0L) return -1L
                val toWrite = minOf(byteCount, remaining)
                repeat(toWrite.toInt()) { sink.writeByte('x'.code) }
                remaining -= toWrite
                totalBytesRead += toWrite
                return toWrite
            }

            override fun timeout(): Timeout = Timeout.NONE
            override fun close() = Unit
        }

        val body = countingSource.buffer().asResponseBody("text/html".toMediaType(), totalSize)
        val result = body.use {
            with(fetcher) { it.extractTitle() }
        }

        assertThat(result).isNull()
        assertThat(totalBytesRead).isLessThanOrEqualTo(TitleFetcher.MAX_BYTES)
    }

    private fun extract(html: String): String? {
        val body = html.toResponseBody("text/html".toMediaType())
        return body.use {
            with(fetcher) { it.extractTitle() }
        }
    }
}
