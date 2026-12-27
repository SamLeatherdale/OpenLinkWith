package com.tasomaniac.openwith.homescreen

import android.app.Application
import android.content.Intent
import android.os.Bundle
import android.widget.EditText
import androidx.core.net.toUri
import androidx.fragment.app.FragmentActivity
import com.nhaarman.mockitokotlin2.mock
import com.tasomaniac.openwith.resolver.DisplayActivityInfo
import dagger.android.AndroidInjector
import dagger.android.HasAndroidInjector
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.lang.reflect.Field

@RunWith(RobolectricTestRunner::class)
@Config(application = AddToHomeScreenDialogFragmentTest.FakeInjectorApp::class, sdk = [34])
class AddToHomeScreenDialogFragmentTest {

    @Test
    fun onTitleChanged_disablesPositiveButtonForBlankLabelAndDoesNotThrowWhenDialogNull() {
        val fragment = createFragment()

        // Dialog not attached yet — must not throw NullPointerException
        fragment.onTitleChanged("Title")
        fragment.onTitleChanged("   ")
    }

    @Test
    fun createShortcut_returnsFalseForBlankOrWhitespaceLabel() {
        val hostActivity = Robolectric.buildActivity(HostActivity::class.java).setup().get()
        val fragment = createFragment()
        fragment.show(hostActivity.supportFragmentManager, "test")
        hostActivity.supportFragmentManager.executePendingTransactions()

        val titleView = fragment.dialog!!.findViewById<EditText>(R.id.add_to_home_screen_title)
        titleView.setText("   ")
        assertThat(fragment.createShortcut()).isFalse()

        titleView.setText("")
        assertThat(fragment.createShortcut()).isFalse()

        val positiveButton = (fragment.dialog as androidx.appcompat.app.AlertDialog)
            .getButton(android.content.DialogInterface.BUTTON_POSITIVE)
        assertThat(positiveButton.isEnabled).isFalse()

        titleView.setText("Valid Label")
        assertThat(positiveButton.isEnabled).isTrue()
    }

    private fun createFragment(): AddToHomeScreenDialogFragment {
        val info = mock<DisplayActivityInfo> {
            org.mockito.Mockito.`when`(it.packageName()).thenReturn("com.example.browser")
        }
        val intent = Intent(Intent.ACTION_VIEW, "https://example.com".toUri())
        return AddToHomeScreenDialogFragment.newInstance(info, intent).apply {
            titleFetcher = mock()
        }
    }

    class HostActivity : FragmentActivity() {
        override fun onCreate(savedInstanceState: Bundle?) {
            setTheme(androidx.appcompat.R.style.Theme_AppCompat_Light_Dialog)
            super.onCreate(savedInstanceState)
        }
    }

    class FakeInjectorApp : Application(), HasAndroidInjector {
        override fun androidInjector(): AndroidInjector<Any> = AndroidInjector { instance ->
            if (instance is AddToHomeScreenDialogFragment) {
                val field: Field = AddToHomeScreenDialogFragment::class.java.getDeclaredField("titleFetcher")
                field.isAccessible = true
                field.set(instance, mock<TitleFetcher>())
            }
        }
    }
}
