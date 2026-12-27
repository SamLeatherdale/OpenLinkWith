package com.tasomaniac.openwith.extensions

import android.app.Application
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.view.LayoutInflater
import android.view.View
import android.view.WindowManager
import com.nhaarman.mockitokotlin2.any
import com.nhaarman.mockitokotlin2.doReturn
import com.nhaarman.mockitokotlin2.doThrow
import com.nhaarman.mockitokotlin2.mock
import com.nhaarman.mockitokotlin2.verify
import com.tasomaniac.openwith.translations.R
import org.assertj.core.api.Assertions.assertThat
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToast

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class ContextExtensionsTest {

    @Test
    @Config(sdk = [25])
    fun safeToastContext_wrapsOnlyOnApi25() {
        val app = RuntimeEnvironment.getApplication()
        assertThat(app.safeToastContext()).isInstanceOf(SafeToastContext::class.java)
    }

    @Test
    @Config(sdk = [24, 26, 34])
    fun safeToastContext_returnsOriginalContextOnOtherSdks() {
        val app = RuntimeEnvironment.getApplication()
        assertThat(app.safeToastContext()).isSameAs(app)
    }

    @Test
    @Config(sdk = [25])
    fun safeToastContext_swallowsBadTokenExceptionOnAddView() {
        val wm = mock<WindowManager> {
            on { addView(any(), any()) } doThrow WindowManager.BadTokenException("token invalid")
        }
        val base = object : ContextWrapper(RuntimeEnvironment.getApplication()) {
            override fun getSystemService(name: String): Any? =
                if (name == Context.WINDOW_SERVICE) wm else super.getSystemService(name)
        }
        val wrapped = SafeToastContext(base)
        val wrappedWm = wrapped.getSystemService(Context.WINDOW_SERVICE) as WindowManager

        wrappedWm.addView(View(RuntimeEnvironment.getApplication()), WindowManager.LayoutParams())

        verify(wm).addView(any(), any())
    }

    @Test
    @Config(sdk = [25])
    fun safeToastContext_rethrowsOtherWindowManagerExceptions() {
        val wm = mock<WindowManager> {
            on { addView(any(), any()) } doThrow IllegalStateException("boom")
        }
        val base = object : ContextWrapper(RuntimeEnvironment.getApplication()) {
            override fun getSystemService(name: String): Any? =
                if (name == Context.WINDOW_SERVICE) wm else super.getSystemService(name)
        }
        val wrapped = SafeToastContext(base)
        val wrappedWm = wrapped.getSystemService(Context.WINDOW_SERVICE) as WindowManager

        assertThrows(IllegalStateException::class.java) {
            wrappedWm.addView(View(RuntimeEnvironment.getApplication()), WindowManager.LayoutParams())
        }
    }

    @Test
    @Config(sdk = [25])
    fun safeToastContext_clonesLayoutInflaterIntoWrapperAndReturnsSelfAsAppContext() {
        val wrapped = SafeToastContext(RuntimeEnvironment.getApplication())
        val inflater = wrapped.getSystemService(Context.LAYOUT_INFLATER_SERVICE) as LayoutInflater

        assertThat(wrapped.applicationContext).isSameAs(wrapped)
        assertThat(inflater.context).isSameAs(wrapped)
    }

    @Test
    fun openUrlSafely_toastsOnSecurityException() {
        val context = contextThatThrowsOnStart(SecurityException("not exported"))

        context.openUrlSafely("https://github.com/SamLeatherdale/openlinkwith")

        assertThat(ShadowToast.getTextOfLatestToast())
            .isEqualTo(context.getString(R.string.error_cannot_start_activity))
    }

    @Test
    fun openUrlSafely_toastsOnActivityNotFoundException() {
        val context = contextThatThrowsOnStart(ActivityNotFoundException("no handler"))

        context.openUrlSafely("https://github.com/SamLeatherdale/openlinkwith")

        assertThat(ShadowToast.getTextOfLatestToast())
            .isEqualTo(context.getString(R.string.error_cannot_start_activity))
    }

    @Test
    fun openUrlSafely_doesNothingWhenNoActivityResolves() {
        ShadowToast.reset()
        val pm = mock<PackageManager> {
            on { resolveActivity(any<Intent>(), any<Int>()) } doReturn null
        }
        val context = object : ContextWrapper(RuntimeEnvironment.getApplication()) {
            override fun getPackageManager(): PackageManager = pm
            override fun startActivity(intent: Intent?) {
                throw AssertionError("startActivity should not be called")
            }
        }

        context.openUrlSafely("https://example.com")

        assertThat(ShadowToast.getLatestToast()).isNull()
    }

    private fun contextThatThrowsOnStart(error: RuntimeException): Context {
        ShadowToast.reset()
        val resolveInfo = ResolveInfo().apply {
            activityInfo = ActivityInfo().apply {
                packageName = "com.example.broken"
                name = "com.example.broken.HiddenActivity"
                applicationInfo = ApplicationInfo().apply {
                    packageName = "com.example.broken"
                }
            }
        }
        val pm = mock<PackageManager> {
            on { resolveActivity(any<Intent>(), any<Int>()) } doReturn resolveInfo
        }
        return object : ContextWrapper(RuntimeEnvironment.getApplication()) {
            override fun getPackageManager(): PackageManager = pm
            override fun startActivity(intent: Intent?) {
                throw error
            }
        }
    }
}
