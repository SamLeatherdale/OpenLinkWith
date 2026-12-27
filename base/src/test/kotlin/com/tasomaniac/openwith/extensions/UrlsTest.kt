package com.tasomaniac.openwith.extensions

import org.assertj.core.api.Assertions.assertThat
import org.junit.Test

class UrlsTest {

    @Test
    fun findFirstUrl_preservesNonHttpNetworkAndContentSchemes() {
        assertThat("sftp://user@nas.local/movies/clip.mkv".findFirstUrl())
            .isEqualTo("sftp://user@nas.local/movies/clip.mkv")
        assertThat("ftp://ftp.example.com/pub/file.mp4".findFirstUrl())
            .isEqualTo("ftp://ftp.example.com/pub/file.mp4")
        assertThat("rtsp://stream.example.com:554/live".findFirstUrl())
            .isEqualTo("rtsp://stream.example.com:554/live")
        assertThat("smb://server/share/video.mp4".findFirstUrl())
            .isEqualTo("smb://server/share/video.mp4")
        assertThat("content://com.android.providers.media.documents/document/video%3A123".findFirstUrl())
            .isEqualTo("content://com.android.providers.media.documents/document/video%3A123")
    }

    @Test
    fun findFirstUrl_rejectsFileUris() {
        assertThat("file:///storage/emulated/0/Download/video.mp4".findFirstUrl()).isNull()
        assertThat("Local file: FILE:///sdcard/movie.mp4".findFirstUrl()).isNull()
    }

    @Test
    fun findFirstUrl_extractsEmbeddedUrl() {
        assertThat("Play this sftp://nas.local/clip.mp4 in VLC".findFirstUrl())
            .isEqualTo("sftp://nas.local/clip.mp4")
        assertThat("no url here".findFirstUrl()).isNull()
    }

    @Test
    fun fixHttpPrefix_doesNotPrependHttpsToExistingSchemes() {
        assertThat(fixHttpPrefix("sftp://nas.local/clip.mkv"))
            .isEqualTo("sftp://nas.local/clip.mkv")
        assertThat(fixHttpPrefix("ftp://ftp.example.com/file.mp4"))
            .isEqualTo("ftp://ftp.example.com/file.mp4")
        assertThat(fixHttpPrefix("rtsp://stream.example.com:554/live"))
            .isEqualTo("rtsp://stream.example.com:554/live")
        assertThat(fixHttpPrefix("smb://server/share/video.mp4"))
            .isEqualTo("smb://server/share/video.mp4")
        assertThat(fixHttpPrefix("content://com.example.provider/item/1"))
            .isEqualTo("content://com.example.provider/item/1")
        assertThat(fixHttpPrefix("mailto:user@example.com"))
            .isEqualTo("mailto:user@example.com")
        assertThat(fixHttpPrefix("magnet:?xt=urn:btih:0123456789abcdef"))
            .isEqualTo("magnet:?xt=urn:btih:0123456789abcdef")
        assertThat(fixHttpPrefix("HTTP://example.com/page"))
            .isEqualTo("HTTP://example.com/page")
        assertThat(fixHttpPrefix("HTTPS://example.com/page"))
            .isEqualTo("HTTPS://example.com/page")
    }

    @Test
    fun fixHttpPrefix_prependsHttpsWhenSchemeMissing() {
        assertThat(fixHttpPrefix("example.com/page")).isEqualTo("https://example.com/page")
        assertThat(fixHttpPrefix("www.example.com")).isEqualTo("https://www.example.com")
        assertThat(fixHttpPrefix("example.com:8080/api")).isEqualTo("https://example.com:8080/api")
        assertThat(fixHttpPrefix("localhost:8080/api")).isEqualTo("https://localhost:8080/api")
        assertThat(fixHttpPrefix(null)).isNull()
    }

    @Test
    fun hasUriScheme_distinguishesSchemesFromHostPort() {
        assertThat(hasUriScheme("sftp://host/file")).isTrue()
        assertThat(hasUriScheme("content://media/1")).isTrue()
        assertThat(hasUriScheme("mailto:test@example.com")).isTrue()
        assertThat(hasUriScheme("example.com:8080/path")).isFalse()
        assertThat(hasUriScheme("localhost:8080/path")).isFalse()
        assertThat(hasUriScheme("www.example.com")).isFalse()
    }

    @Test
    fun urlScheme_returnsLowercaseSchemeOrUnknown() {
        assertThat("HTTPS://example.com/secret?token=123".urlScheme()).isEqualTo("https")
        assertThat("sftp://nas.local/movie.mkv".urlScheme()).isEqualTo("sftp")
        assertThat("mailto:user@example.com".urlScheme()).isEqualTo("mailto")
        assertThat("not a url".urlScheme()).isEqualTo("unknown")
        assertThat(null.urlScheme()).isEqualTo("unknown")
    }

    @Test
    fun redactUrls_stripsAuthorityPathAndQueryFromAuthorityAndNonAuthorityUrls() {
        val httpMsg = "Response{code=400, url=https://sparkdriver.page.link/?emailId=a@b.com&token=secret}"
        assertThat(redactUrls(httpMsg))
            .isEqualTo("Response{code=400, url=https://[redacted]}")

        val mixedMsg = "Failed mailto:user@example.com and tel:+15551234 and sftp://user:pass@nas.local/file"
        assertThat(redactUrls(mixedMsg))
            .isEqualTo("Failed mailto:[redacted] and tel:[redacted] and sftp://[redacted]")

        assertThat(redactUrls("Plain error without URLs"))
            .isEqualTo("Plain error without URLs")
    }
}
