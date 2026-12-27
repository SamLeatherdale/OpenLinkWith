package com.tasomaniac.openwith.settings

import android.content.ClipboardManager
import android.view.View
import android.view.ViewTreeObserver
import androidx.core.view.doOnLayout
import androidx.preference.PreferenceCategory
import com.tasomaniac.openwith.R
import com.tasomaniac.openwith.data.Analytics
import com.tasomaniac.openwith.extensions.findFirstUrl
import com.tasomaniac.openwith.redirect.RedirectFixActivity
import javax.inject.Inject

class ClipboardSettings @Inject constructor(
    fragment: SettingsFragment,
    private val clipboardManager: ClipboardManager,
    private val analytics: Analytics
) : Settings(fragment) {

    private var preferenceCategory: PreferenceCategory? = null
    private var observedView: View? = null

    private val windowFocusListener = ViewTreeObserver.OnWindowFocusChangeListener { hasFocus ->
        if (hasFocus) {
            updateClipboard()
        }
    }

    override fun resume() {
        val view = fragment.view ?: return
        removeWindowFocusListener()
        observedView = view
        view.viewTreeObserver.addOnWindowFocusChangeListener(windowFocusListener)
        // Android 10+ requires window focus to read clipboard; also retry on focus regain after returning from Recents.
        if (view.isLaidOut && view.hasWindowFocus()) {
            updateClipboard()
        } else {
            view.doOnLayout {
                if (it.hasWindowFocus()) {
                    updateClipboard()
                }
            }
        }
    }

    override fun pause() {
        removeWindowFocusListener()
    }

    private fun removeWindowFocusListener() {
        val view = observedView ?: return
        if (view.viewTreeObserver.isAlive) {
            view.viewTreeObserver.removeOnWindowFocusChangeListener(windowFocusListener)
        }
        observedView = null
    }

    private fun updateClipboard() {
        val clipUrl = clipUrl()

        if (clipUrl == null && isAdded()) {
            remove()
        }

        if (clipUrl != null) {
            if (!isAdded()) {
                addClipboardPreference()
                analytics.sendEvent("Clipboard", "Added", "New")
            }

            updateClipUrl(clipUrl)
        }
    }

    private fun updateClipUrl(clipUrl: String) {
        findPreference(R.string.pref_key_clipboard).apply {
            setOnPreferenceClickListener {
                context.startActivity(RedirectFixActivity.createIntent(activity, clipUrl))
                analytics.sendEvent("Clipboard", "Clicked", "Clicked")
                true
            }
            summary = clipUrl
        }
    }

    internal fun clipUrl(): String? {
        return try {
            val item = clipboardManager.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0) ?: return null
            // Avoid ClipData.Item.coerceToText(context), which streams arbitrary content:// URIs into memory and can OOM.
            val text = item.text
                ?: item.htmlText
                ?: item.uri?.takeIf {
                    it.scheme.equals("http", ignoreCase = true) || it.scheme.equals("https", ignoreCase = true)
                }?.toString()
                ?: return null
            text.findFirstUrl()
        } catch (ignored: Exception) {
            null
        } catch (ignored: OutOfMemoryError) {
            null
        }
    }

    private fun addClipboardPreference() {
        addPreferencesFromResource(R.xml.pref_clipboard)
        preferenceCategory = findPreference(R.string.pref_key_category_clipboard) as PreferenceCategory
    }

    private fun remove() {
        removePreference(preferenceCategory!!)
        preferenceCategory = null
    }

    private fun isAdded() = preferenceCategory != null
}
