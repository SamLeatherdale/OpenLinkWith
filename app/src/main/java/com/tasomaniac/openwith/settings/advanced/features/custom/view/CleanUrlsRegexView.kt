package com.tasomaniac.openwith.settings.advanced.features.custom.view

import android.widget.EditText
import android.widget.FrameLayout
import androidx.core.widget.doAfterTextChanged
import com.google.android.material.textfield.TextInputLayout
import com.tasomaniac.openwith.R
import com.tasomaniac.openwith.extensions.inflater
import com.tasomaniac.openwith.redirect.CleanUrlsPreferences
import java.util.regex.PatternSyntaxException
import javax.inject.Inject

class CleanUrlsRegexView @Inject constructor(
    private val cleanUrlsPreferences: CleanUrlsPreferences
) : FeatureToggleCustomView {

    override fun bindCustomContent(customContent: FrameLayout) {
        customContent.inflater().inflate(R.layout.clean_up_regex, customContent)
        val inputLayout = customContent.findViewById<TextInputLayout>(R.id.cleanUrlRegexInputLayout)
        val regexEditText = customContent.findViewById<EditText>(R.id.cleanUrlRegexEditText)
        regexEditText.setText(cleanUrlsPreferences.cleanUpRegex.pattern)
        regexEditText.doAfterTextChanged { text ->
            val pattern = text?.toString()
            if (pattern.isNullOrBlank()) {
                inputLayout.error = null
                return@doAfterTextChanged
            }
            try {
                cleanUrlsPreferences.cleanUpRegex = pattern.toRegex()
                inputLayout.error = null
            } catch (e: PatternSyntaxException) {
                inputLayout.error = formatRegexError(e)
            }
        }
    }

    internal companion object {
        internal fun formatRegexError(e: PatternSyntaxException): String {
            val desc = e.description.orEmpty().ifBlank { "Invalid regex" }
            return if (e.index >= 0) "$desc (index ${e.index})" else desc
        }
    }
}
