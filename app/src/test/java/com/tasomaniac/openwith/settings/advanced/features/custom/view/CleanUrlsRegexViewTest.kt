package com.tasomaniac.openwith.settings.advanced.features.custom.view

import android.app.Application
import android.content.Context
import android.widget.EditText
import android.widget.FrameLayout
import androidx.appcompat.view.ContextThemeWrapper
import com.google.android.material.textfield.TextInputLayout
import com.tasomaniac.openwith.R
import com.tasomaniac.openwith.redirect.CleanUrlsPreferences
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class CleanUrlsRegexViewTest {

    @Test
    fun invalidRegexSetsInlineErrorAndKeepsPreviousSavedRegex() {
        val app = RuntimeEnvironment.getApplication()
        val prefs = CleanUrlsPreferences(app.getSharedPreferences("clean_urls_test", Context.MODE_PRIVATE))
        prefs.cleanUpRegex = "utm_.*".toRegex()
        val view = CleanUrlsRegexView(prefs)

        val themedContext = ContextThemeWrapper(app, com.google.android.material.R.style.Theme_MaterialComponents_Light)
        val container = FrameLayout(themedContext)
        view.bindCustomContent(container)

        val inputLayout = container.findViewById<TextInputLayout>(R.id.cleanUrlRegexInputLayout)
        val editText = container.findViewById<EditText>(R.id.cleanUrlRegexEditText)

        editText.setText("utm_[^=&]+|(^|[?&])source=[^&")
        assertThat(inputLayout.error).isNotNull()
        assertThat(inputLayout.error.toString()).doesNotContain("utm_[^=&]+")
        assertThat(prefs.cleanUpRegex.pattern).isEqualTo("utm_.*")

        editText.setText("ref|utm")
        assertThat(inputLayout.error).isNull()
        assertThat(prefs.cleanUpRegex.pattern).isEqualTo("ref|utm")

        editText.setText("utm_[unclosed")
        assertThat(inputLayout.error).isNotNull()

        editText.setText("")
        assertThat(inputLayout.error).isNull()
        assertThat(prefs.cleanUpRegex.pattern).isEqualTo("ref|utm")
    }
}
