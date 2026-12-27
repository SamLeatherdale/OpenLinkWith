package com.tasomaniac.openwith.settings

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.net.Uri
import com.nhaarman.mockitokotlin2.any
import com.nhaarman.mockitokotlin2.doReturn
import com.nhaarman.mockitokotlin2.mock
import com.nhaarman.mockitokotlin2.never
import com.nhaarman.mockitokotlin2.verify
import com.nhaarman.mockitokotlin2.whenever
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class ClipboardSettingsTest {

    private val clipboardManager = mock<ClipboardManager>()
    private val settings = ClipboardSettings(mock(), clipboardManager, mock())

    @Test
    fun clipUrl_extractsUrlFromPlainText() {
        whenever(clipboardManager.primaryClip)
            .doReturn(ClipData.newPlainText("link", "Check https://example.com/path out"))

        assertThat(settings.clipUrl()).isEqualTo("https://example.com/path")
    }

    @Test
    fun clipUrl_extractsUrlFromHtmlTextWhenPlainTextIsNull() {
        val item = mock<ClipData.Item> {
            on { text } doReturn null
            on { htmlText } doReturn "<a href=\"https://example.com/html\">link</a>"
        }
        val clip = mock<ClipData> {
            on { itemCount } doReturn 1
            on { getItemAt(0) } doReturn item
        }
        whenever(clipboardManager.primaryClip).doReturn(clip)

        assertThat(settings.clipUrl()).isEqualTo("https://example.com/html")
    }

    @Test
    fun clipUrl_extractsHttpAndHttpsUris() {
        val httpClip = ClipData.newRawUri("http", Uri.parse("http://example.com/a"))
        whenever(clipboardManager.primaryClip).doReturn(httpClip)
        assertThat(settings.clipUrl()).isEqualTo("http://example.com/a")

        val httpsClip = ClipData.newRawUri("https", Uri.parse("https://example.com/b"))
        whenever(clipboardManager.primaryClip).doReturn(httpsClip)
        assertThat(settings.clipUrl()).isEqualTo("https://example.com/b")
    }

    @Test
    fun clipUrl_ignoresContentAndFileUrisWithoutCallingCoerceToText() {
        val contentItem = mock<ClipData.Item> {
            on { text } doReturn null
            on { htmlText } doReturn null
            on { uri } doReturn Uri.parse("content://com.example.provider/huge.bin")
        }
        val contentClip = mock<ClipData> {
            on { itemCount } doReturn 1
            on { getItemAt(0) } doReturn contentItem
        }
        whenever(clipboardManager.primaryClip).doReturn(contentClip)

        assertThat(settings.clipUrl()).isNull()
        verify(contentItem, never()).coerceToText(any())

        val fileClip = ClipData.newRawUri("file", Uri.parse("file:///sdcard/huge.bin"))
        whenever(clipboardManager.primaryClip).doReturn(fileClip)
        assertThat(settings.clipUrl()).isNull()
    }

    @Test
    fun clipUrl_returnsNullForEmptyOrNullClip() {
        whenever(clipboardManager.primaryClip).doReturn(null)
        assertThat(settings.clipUrl()).isNull()

        val emptyClip = mock<ClipData> {
            on { itemCount } doReturn 0
        }
        whenever(clipboardManager.primaryClip).doReturn(emptyClip)
        assertThat(settings.clipUrl()).isNull()
    }
}
