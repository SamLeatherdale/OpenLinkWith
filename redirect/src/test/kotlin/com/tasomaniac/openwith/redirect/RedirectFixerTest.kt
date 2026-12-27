package com.tasomaniac.openwith.redirect

import com.tasomaniac.openwith.test.testScheduling
import io.reactivex.observers.TestObserver
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.mockwebserver.SocketPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.mockito.junit.MockitoJUnit
import org.mockito.junit.MockitoRule
import java.util.concurrent.TimeUnit

class RedirectFixerTest {

    @Rule @JvmField val server = MockWebServer()
    @Rule @JvmField val mockito: MockitoRule = MockitoJUnit.rule()

    private val redirectFixer: RedirectFixer =
        RedirectFixer(OkHttpClient(), testScheduling(), 1)

    @Test
    fun givenNoRedirectShouldReturnOriginalUrl() {
        given {
            enqueue(noRedirect())
        }.then {
            assertUrlWithPath("original")
        }
    }

    @Test
    fun givenRedirectShouldFollowRedirect() {
        given {
            enqueue(redirectTo("redirect"))
            enqueue(noRedirect())
        }.then {
            assertUrlWithPath("redirect")
        }
    }

    @Test
    fun givenRelativeRedirectShouldResolveAgainstBaseUrl() {
        given {
            enqueue(MockResponse().setResponseCode(302).addHeader("Location", "/relative/target"))
            enqueue(noRedirect())
        }.then {
            assertUrlWithPath("relative/target")
        }
    }

    @Test
    fun givenOkResponseWithLocationHeaderShouldNotFollow() {
        given {
            enqueue(MockResponse().setResponseCode(200).addHeader("Location", server.url("redirect")))
        }.then {
            assertUrlWithPath("original")
        }
    }

    @Test
    fun givenTwoRedirectsShouldReturnTheLastRedirect() {
        given {
            enqueue(redirectTo("redirect"))
            enqueue(redirectTo("redirect/2"))
            enqueue(noRedirect())
        }.then {
            assertUrlWithPath("redirect/2")
        }
    }

    @Test
    fun givenRedirectLoopShouldStopWithoutError() {
        given {
            enqueue(redirectTo("redirect"))
            enqueue(redirectTo("original"))
        }.thenResolve {
            assertNoErrors()
            val result = values().single()
            assertEquals(server.url("original"), result.url)
            assertFalse(result.completed)
            assertEquals(2, server.requestCount)
        }
    }

    @Test
    fun givenMoreThanMaxRedirectsShouldStopAtLimit() {
        val limitedFixer = RedirectFixer(OkHttpClient(), testScheduling(), 2, maxRedirects = 2)
        server.enqueue(redirectTo("step/1"))
        server.enqueue(redirectTo("step/2"))
        server.enqueue(redirectTo("step/3"))

        val observer = limitedFixer.resolveRedirects(server.url("original")).test()
        observer.assertNoErrors()
        val result = observer.values().single()
        assertEquals(server.url("step/2"), result.url)
        assertFalse(result.completed)
        assertEquals(2, server.requestCount)
    }

    @Test
    fun givenMetaRefreshHtmlShouldFollowTarget() {
        given {
            enqueue(
                MockResponse()
                    .setResponseCode(200)
                    .addHeader("Content-Type", "text/html; charset=utf-8")
                    .setBody("<html><head><meta content='0; url=/meta/dest?a=1&amp;b=2' http-equiv='refresh'></head></html>")
            )
            enqueue(noRedirect())
        }.then {
            assertValue(server.url("meta/dest?a=1&b=2"))
        }
    }

    @Test
    fun givenMetaRefreshInDoubleQuotesShouldFollowTarget() {
        given {
            enqueue(
                MockResponse()
                    .setResponseCode(200)
                    .addHeader("Content-Type", "text/html")
                    .setBody("<html><head><meta http-equiv=\"refresh\" content=\"0;URL=/double\"></head></html>")
            )
            enqueue(noRedirect())
        }.then {
            assertUrlWithPath("double")
        }
    }

    @Test
    fun givenMetaRefreshInCommentOrScriptShouldNotFollow() {
        given {
            enqueue(
                MockResponse()
                    .setResponseCode(200)
                    .addHeader("Content-Type", "text/html")
                    .setBody(
                        "<html><head>" +
                            "<!-- <meta http-equiv=\"refresh\" content=\"0;url=/commented\"> -->" +
                            "<script>var s = '<meta http-equiv=\"refresh\" content=\"0;url=/scripted\">';</script>" +
                            "</head></html>"
                    )
            )
        }.thenResolve {
            assertNoErrors()
            val result = values().single()
            assertEquals(server.url("original"), result.url)
            assertTrue(result.completed)
        }
    }

    @Test
    fun givenUnclosedCommentBeforeMetaRefreshShouldNotFollow() {
        given {
            enqueue(
                MockResponse()
                    .setResponseCode(200)
                    .addHeader("Content-Type", "text/html")
                    .setBody("<html><head><!-- <meta http-equiv=\"refresh\" content=\"0;url=/truncated\">")
            )
        }.thenResolve {
            assertNoErrors()
            val result = values().single()
            assertEquals(server.url("original"), result.url)
            assertTrue(result.completed)
        }
    }

    @Test
    fun givenMetaRefreshInNoscriptShouldStillFollow() {
        given {
            enqueue(
                MockResponse()
                    .setResponseCode(200)
                    .addHeader("Content-Type", "text/html")
                    .setBody(
                        "<html><head>" +
                            "<!-- ignored --><noscript><meta http-equiv=\"refresh\" content=\"0;url=/noscript\"></noscript>" +
                            "</head></html>"
                    )
            )
            enqueue(noRedirect())
        }.then {
            assertUrlWithPath("noscript")
        }
    }

    @Test
    fun givenMetaRefreshWithNumericAndQuotEntitiesShouldDecodeOnce() {
        given {
            enqueue(
                MockResponse()
                    .setResponseCode(200)
                    .addHeader("Content-Type", "text/html")
                    .setBody(
                        "<html><head>" +
                            "<meta http-equiv=\"refresh\" content=\"0;url=&quot;/target?a=1&#38;b=2&#x26;c=3&quot;\">" +
                            "</head></html>"
                    )
            )
            enqueue(noRedirect())
        }.then {
            assertValue(server.url("target?a=1&b=2&c=3"))
        }
    }

    @Test
    fun givenDoubleEncodedHtmlEntityShouldDecodeOnlyOnce() {
        assertEquals(
            "0;url=/target?a=1&#38;b=2",
            redirectFixer.decodeHtmlEntities("0;url=/target?a=1&amp;#38;b=2")
        )
    }

    @Test
    fun givenPrefixedOrQuotedMetaAttributesShouldNotFollow() {
        given {
            enqueue(
                MockResponse()
                    .setResponseCode(200)
                    .addHeader("Content-Type", "text/html")
                    .setBody(
                        "<html><head>" +
                            "<meta data-http-equiv=\"refresh\" content=\"0;url=/wrong1\">" +
                            "<meta http-equiv=\"refresh\" data-content=\"0;url=/wrong2\">" +
                            "<meta title='http-equiv=\"refresh\" content=\"0;url=/wrong3\"'>" +
                            "</head></html>"
                    )
            )
        }.thenResolve {
            assertNoErrors()
            val result = values().single()
            assertEquals(server.url("original"), result.url)
            assertTrue(result.completed)
        }
    }

    @Test
    fun givenTransientHttpErrorShouldKeepRetryable() {
        given {
            enqueue(MockResponse().setResponseCode(503))
        }.thenResolve {
            assertNoErrors()
            val result = values().single()
            assertEquals(server.url("original"), result.url)
            assertFalse(result.completed)
        }
    }

    @Test
    fun givenTruncatedHtmlBodyFailureShouldKeepRetryable() {
        given {
            enqueue(
                MockResponse()
                    .setResponseCode(200)
                    .addHeader("Content-Type", "text/html")
                    .setBody("<html><head>")
                    .setHeader("Content-Length", "1024")
                    .setSocketPolicy(SocketPolicy.DISCONNECT_AT_END)
            )
        }.thenResolve {
            assertNoErrors()
            val result = values().single()
            assertEquals(server.url("original"), result.url)
            assertFalse(result.completed)
        }
    }

    @Test
    fun givenGoogleUrlRedirectShouldUnwrapAndFollowTarget() {
        server.enqueue(redirectTo("final"))
        server.enqueue(noRedirect())
        val wrappedTarget = server.url("redirect")
        val googleUrl = "https://www.google.com/url?q=$wrappedTarget".toHttpUrl()

        val result = redirectFixer.resolveRedirects(googleUrl).test()
            .assertNoErrors()
            .values()
            .single()

        assertEquals(server.url("final"), result.url)
        assertTrue(result.completed)
    }

    @Test
    fun givenGoogleUrlWithUnsafeSchemeShouldNotUnwrap() {
        assertNull(redirectFixer.unwrapKnownRedirect("https://www.google.com/url?q=javascript:alert(1)".toHttpUrl()))
        assertNull(redirectFixer.unwrapKnownRedirect("https://www.google.com/url?q=intent://example".toHttpUrl()))
        assertNull(redirectFixer.unwrapKnownRedirect("https://www.google.com/url?q=not-a-url".toHttpUrl()))
    }

    @Test
    fun givenNonGoogleHostShouldNotUnwrapQueryParam() {
        assertNull(redirectFixer.unwrapKnownRedirect("https://example.com/url?q=https://other.example/".toHttpUrl()))
        assertNull(redirectFixer.unwrapKnownRedirect("https://www.google.com/search?q=https://other.example/".toHttpUrl()))
    }

    @Test
    fun givenNetworkErrorReturnOriginal() {
        given {
            enqueue(redirectTo("redirect"))
            shutdown()
            enqueue(noRedirect())
        }.thenResolve {
            assertNoErrors()
            val result = values().single()
            assertEquals(server.url("original"), result.url)
            assertFalse(result.completed)
        }
    }

    @Test
    fun givenNetworkTimeoutReturnOriginal() {
        given {
            dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    Thread.sleep(1500)
                    return redirectTo("redirect")
                }
            }
        }.thenResolve {
            assertNoErrors()
            val result = values().single()
            assertEquals(server.url("original"), result.url)
            assertFalse(result.completed)
        }
    }

    @Test
    fun givenWithinNetworkTimeoutLimitReturnRedirect() {
        given {
            dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    Thread.sleep(500)
                    return redirectTo("redirect")
                }
            }
        }.then {
            assertUrlWithPath("redirect")
                .assertNoErrors()
        }
    }

    @Test
    fun givenNetworkIsInterruptedReturnOriginal() {
        given {
            dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    throw InterruptedException()
                }
            }
        }.thenResolve {
            assertNoErrors()
            val result = values().single()
            assertEquals(server.url("original"), result.url)
            assertFalse(result.completed)
        }
    }

    private fun TestObserver<HttpUrl>.assertUrlWithPath(path: String) = apply { assertValue(server.url(path)) }

    private fun noRedirect() = MockResponse()

    private fun redirectTo(path: String) = MockResponse()
        .setResponseCode(302)
        .addHeader("Location", server.url(path))

    private infix fun given(given: MockWebServer.() -> Unit): Then {
        server.given()
        return Then()
    }

    inner class Then {

        @Suppress("MemberNameEqualsClassName")
        infix fun then(assert: TestObserver<HttpUrl>.() -> Unit) {
            test().assert()
        }

        infix fun thenResolve(assert: TestObserver<RedirectFixer.RedirectResult>.() -> Unit) {
            redirectFixer
                .resolveRedirects(server.url("original"))
                .test()
                .also { it.await(5, TimeUnit.SECONDS) }
                .assert()
        }

        private fun test(): TestObserver<HttpUrl> {
            return redirectFixer
                .followRedirects(server.url("original"))
                .test()
                .also { it.await(5, TimeUnit.SECONDS) }
        }
    }
}
