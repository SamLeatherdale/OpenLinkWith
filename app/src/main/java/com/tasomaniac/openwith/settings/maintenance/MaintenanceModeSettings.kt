package com.tasomaniac.openwith.settings.maintenance

import com.tasomaniac.openwith.R
import com.tasomaniac.openwith.data.Analytics
import com.tasomaniac.openwith.settings.Settings
import com.tasomaniac.openwith.settings.SettingsFragment
import javax.inject.Inject

class MaintenanceModeSettings @Inject constructor(
    fragment: SettingsFragment,
    private val analytics: Analytics
) : Settings(fragment) {

    override fun setup() {
        addPreferencesFromResource(R.xml.pref_maintenance)

        findPreference(R.string.pref_key_maintenance).setOnPreferenceClickListener {
            MaintenanceModeDialogFragment.newInstance()
                .show(activity.supportFragmentManager, "MaintenanceModeDialog")
            analytics.sendEvent("MaintenanceMode", "Open", "Banner")
            true
        }
    }
}
