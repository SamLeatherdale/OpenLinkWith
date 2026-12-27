package com.tasomaniac.openwith.homescreen

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.ResponseBody.Companion.toResponseBody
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
    fun extractTitle_stopsAtByteCapWithoutHanging() {
        val hugeBody = "x".repeat(400 * 1024) + "\n<title>Too Late</title>"

        assertThat(extract(hugeBody)).isNull()
    }

    private fun extract(html: String): String? {
        val body = html.toResponseBody("text/html".toMediaType())
        return body.use {
            with(fetcher) { it.extractTitle() }
        }
    }
}
