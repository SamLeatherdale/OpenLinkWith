package com.tasomaniac.openwith.redirect

import android.app.Activity
import android.app.Application
import android.content.ClipData
import android.content.ComponentName
import android.content.Intent
import androidx.core.app.ShareCompat
import androidx.core.net.toUri
import com.nhaarman.mockitokotlin2.doReturn
import com.nhaarman.mockitokotlin2.mock
import com.tasomaniac.openwith.resolver.ResolverActivity
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class RedirectFixActivityTest {

    private fun activityWith(intent: Intent): Activity = mock {
        on { getIntent() } doReturn intent
        on { packageName } doReturn RuntimeEnvironment.getApplication().packageName
    }

    @Test
    fun createIntent_preservesExtrasMimeTypeAndClipDataForActionView() {
        val clip = ClipData.newPlainText("label", "value")
        val source = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType("https://example.com/video.mp4".toUri(), "video/mp4")
            putExtra("custom_header", "keep-me")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            clipData = clip
        }

        val result = RedirectFixActivity.createIntent(activityWith(source), "https://example.com/video.mp4")

        assertThat(result.action).isEqualTo(Intent.ACTION_VIEW)
        assertThat(result.type).isEqualTo("video/mp4")
        assertThat(result.getStringExtra("custom_header")).isEqualTo("keep-me")
        assertThat(result.getBooleanExtra(RedirectFixActivity.EXTRA_UNSHORT, true)).isFalse()
        assertThat(result.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION).isNotZero()
        assertThat(result.clipData).isSameAs(clip)
    }

    @Test
    fun createIntent_dropsForeignExtrasMimeTypeAndClipDataForNonViewActions() {
        val clip = ClipData.newPlainText("label", "value")
        val actions = listOf(Intent.ACTION_SEND, Intent.ACTION_PROCESS_TEXT, Intent.ACTION_MAIN)

        for (action in actions) {
            val source = Intent(action).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, "https://example.com")
                putExtra("foreign_fd_wrapper", "drop-me")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                clipData = clip
            }

            val result = RedirectFixActivity.createIntent(activityWith(source), "https://example.com")

            assertThat(result.action).isEqualTo(Intent.ACTION_VIEW)
            assertThat(result.type).isNull()
            assertThat(result.hasExtra(Intent.EXTRA_TEXT)).isFalse()
            assertThat(result.hasExtra("foreign_fd_wrapper")).isFalse()
            assertThat(result.getBooleanExtra(RedirectFixActivity.EXTRA_UNSHORT, true)).isFalse()
            assertThat(result.clipData).isNull()
        }
    }

    @Test
    fun stripForeignExtras_keepsOnlyAppOwnedExtrasAndMetadata() {
        val clip = ClipData.newPlainText("label", "value")
        val component = ComponentName("com.samleatherdale.openwith", ResolverActivity::class.java.name)
        val source = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType("https://example.com/a".toUri(), "video/mp4")
            this.component = component
            flags = Intent.FLAG_ACTIVITY_FORWARD_RESULT or Intent.FLAG_GRANT_READ_URI_PERMISSION
            clipData = clip
            putExtra(RedirectFixActivity.EXTRA_UNSHORT, true)
            putExtra(ResolverActivity.EXTRA_ADD_TO_HOME_SCREEN, true)
            putExtra(ShareCompat.EXTRA_CALLING_PACKAGE, "com.caller.app")
            putExtra("android.support.v4.app.EXTRA_CALLING_PACKAGE", "com.caller.legacy")
            putExtra("foreign_extra", "must-be-removed")
        }

        val clean = RedirectFixActivity.stripForeignExtras(source)

        assertThat(clean.action).isEqualTo(Intent.ACTION_VIEW)
        assertThat(clean.data).isEqualTo("https://example.com/a".toUri())
        assertThat(clean.type).isEqualTo("video/mp4")
        assertThat(clean.component).isEqualTo(component)
        assertThat(clean.flags).isEqualTo(source.flags)
        assertThat(clean.clipData).isSameAs(clip)
        assertThat(clean.getBooleanExtra(RedirectFixActivity.EXTRA_UNSHORT, false)).isTrue()
        assertThat(clean.getBooleanExtra(ResolverActivity.EXTRA_ADD_TO_HOME_SCREEN, false)).isTrue()
        assertThat(clean.getStringExtra(ShareCompat.EXTRA_CALLING_PACKAGE)).isEqualTo("com.caller.app")
        assertThat(clean.getStringExtra("android.support.v4.app.EXTRA_CALLING_PACKAGE")).isEqualTo("com.caller.legacy")
        assertThat(clean.hasExtra("foreign_extra")).isFalse()
    }

    @Test
    fun isFileDescriptorParcelError_detectsDirectAndNestedCauses() {
        val direct = RuntimeException("Not allowed to write file descriptors here")
        val nested = IllegalStateException("wrapper", RuntimeException("not allowed to write FILE DESCRIPTORS here"))
        val unrelated = RuntimeException("Some other parcel error")

        assertThat(RedirectFixActivity.isFileDescriptorParcelError(direct)).isTrue()
        assertThat(RedirectFixActivity.isFileDescriptorParcelError(nested)).isTrue()
        assertThat(RedirectFixActivity.isFileDescriptorParcelError(unrelated)).isFalse()
    }
}
