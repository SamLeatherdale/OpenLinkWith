package com.tasomaniac.openwith.settings

import android.content.Intent
import androidx.core.app.ShareCompat
import androidx.core.net.toUri
import androidx.preference.Preference
import androidx.preference.PreferenceCategory
import androidx.preference.forEach
import com.tasomaniac.openwith.R
import javax.inject.Inject

class DebugSettings @Inject constructor(
    fragment: SettingsFragment
) : Settings(fragment) {

    override fun setup() {
        addPreferencesFromResource(R.xml.pref_debug)
        val debugCategory = findPreference(R.string.pref_key_category_debug) as PreferenceCategory
        debugCategory.forEach {
            it.setupDebugPreference()
        }
    }

    private fun Preference.setupDebugPreference() {
        val url = summary?.toString() ?: return
        intent = when {
            key == KEY_VIEW_MEDIA_VIDEO_MIME -> {
                val viewIntent = Intent(Intent.ACTION_VIEW)
                    .setDataAndType(url.toUri(), "video/mp4")
                Intent.createChooser(viewIntent, title)
            }
            key?.startsWith(PREFIX_VIEW) == true -> {
                val viewIntent = Intent(Intent.ACTION_VIEW, url.toUri())
                Intent.createChooser(viewIntent, title)
            }
            else -> ShareCompat.IntentBuilder(activity)
                .setText(url)
                .setType("text/plain")
                .createChooserIntent()
        }
    }

    companion object {
        private const val PREFIX_VIEW = "debug_view_"
        private const val KEY_VIEW_MEDIA_VIDEO_MIME = "debug_view_media_video_mime"
    }
}
