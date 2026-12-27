package com.tasomaniac.openwith.redirect

import android.content.SharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`

class UrlFixTest {

    private val sharedPreferences: SharedPreferences = mock(SharedPreferences::class.java)
    private val urlFix = UrlFix(CleanUrlsPreferences(sharedPreferences))

    @Test
    fun givenCleanUrlsDisabledShouldNotRewriteLegacySiteUrls() {
        `when`(sharedPreferences.getBoolean("pref_feature_clean_urls", false)).thenReturn(false)

        val urls = listOf(
            "https://www.ebay.com/itm/123456789012",
            "https://www.ebay.de/itm/some-item/123456789012?hash=item123",
            "https://www.amazon.de/gp/product/B01LYYM9I3",
            "https://www.amazon.de/",
            "https://www.facebook.com/example?foo=bar",
            "https://mobile.twitter.com/tasomaniac",
            "https://www.dailymail.co.uk/news/article-1234567/example.html",
            "https://m.vk.com/example"
        )

        for (url in urls) {
            assertEquals(url, urlFix.fixUrls(url))
        }
    }

    @Test
    fun givenCleanUrlsEnabledShouldStripMatchingTrackingParams() {
        `when`(sharedPreferences.getBoolean("pref_feature_clean_urls", false)).thenReturn(true)
        `when`(
            sharedPreferences.getString("pref_feature_clean_urls_regex", "ref|utm|source|clickform")
        ).thenReturn("ref|utm|source|clickform")

        assertEquals(
            "https://www.amazon.de/dp/B01LYYM9I3?tag=keep",
            urlFix.fixUrls("https://www.amazon.de/dp/B01LYYM9I3?utm_source=test&ref=abc&tag=keep")
        )
    }

    @Test
    fun givenCleanUrlsEnabledWithInvalidUrlShouldReturnOriginal() {
        `when`(sharedPreferences.getBoolean("pref_feature_clean_urls", false)).thenReturn(true)

        assertEquals("not a url", urlFix.fixUrls("not a url"))
    }
}
