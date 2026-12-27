package com.tasomaniac.openwith.resolver

import android.app.Application
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import androidx.core.net.toUri
import com.nhaarman.mockitokotlin2.any
import com.nhaarman.mockitokotlin2.argumentCaptor
import com.nhaarman.mockitokotlin2.doReturn
import com.nhaarman.mockitokotlin2.isNull
import com.nhaarman.mockitokotlin2.mock
import com.nhaarman.mockitokotlin2.verify
import com.tasomaniac.openwith.BuildConfig
import com.tasomaniac.openwith.test.testScheduling
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class IntentResolverTest {

    @Test
    fun resolve_filtersOutUnexportedAndSelfActivities() {
        val exported = resolveInfo("com.example.browser", "BrowserActivity", exported = true)
        val unexported = resolveInfo("team.opay.pay.pakistan", "HiddenWebViewActivity", exported = false)
        val self = resolveInfo(BuildConfig.APPLICATION_ID, "ShareToOpenWith", exported = true)

        val pm = mock<PackageManager> {
            on { queryIntentActivities(any<Intent>(), any<Int>()) } doReturn listOf(exported, unexported, self)
        }
        val resolveListGrouper = mock<ResolveListGrouper> {
            on { groupResolveList(any(), any()) } doReturn emptyList()
        }
        val browserHandlerFactory = mock<BrowserHandler.Factory>()
        val callerPackage = CallerPackage.from(mock())
        val sourceIntent = Intent(Intent.ACTION_VIEW, "magnet:?xt=urn:btih:1234".toUri())

        val resolver = IntentResolver(
            packageManager = pm,
            schedulingStrategy = testScheduling(),
            callerPackage = callerPackage,
            resolveListGrouper = resolveListGrouper,
            browserHandlerFactory = browserHandlerFactory,
            sourceIntent = sourceIntent
        )
        resolver.bind(IntentResolver.Listener.NO_OP)

        val captor = argumentCaptor<List<ResolveInfo>>()
        verify(resolveListGrouper).groupResolveList(captor.capture(), isNull())
        assertThat(captor.firstValue).containsExactly(exported)
    }

    private fun resolveInfo(packageName: String, name: String, exported: Boolean): ResolveInfo =
        ResolveInfo().apply {
            activityInfo = ActivityInfo().apply {
                this.packageName = packageName
                this.name = name
                this.exported = exported
            }
        }
}
