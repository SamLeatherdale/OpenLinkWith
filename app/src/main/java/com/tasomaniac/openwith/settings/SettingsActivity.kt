package com.tasomaniac.openwith.settings

import android.app.backup.BackupManager
import android.content.SharedPreferences
import android.os.Bundle
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.fragment.app.commit
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import com.tasomaniac.openwith.R
import com.tasomaniac.openwith.data.Analytics
import com.tasomaniac.openwith.data.prefs.BooleanPreference
import com.tasomaniac.openwith.data.prefs.TutorialShown
import com.tasomaniac.openwith.databinding.ActivitySettingsBinding
import com.tasomaniac.openwith.intro.IntroActivity
import com.tasomaniac.openwith.settings.advanced.features.ToggleFeatureActivity
import dagger.android.support.DaggerAppCompatActivity
import javax.inject.Inject

class SettingsActivity :
    DaggerAppCompatActivity(),
    SharedPreferences.OnSharedPreferenceChangeListener,
    PreferenceFragmentCompat.OnPreferenceStartFragmentCallback {

    @Inject @TutorialShown lateinit var tutorialShown: BooleanPreference
    @Inject lateinit var analytics: Analytics
    @Inject lateinit var sharedPreferences: SharedPreferences
    private lateinit var binding: ActivitySettingsBinding

    public override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!tutorialShown.get()) {
            startActivity(IntroActivity.newIntent(this))
            tutorialShown.set(true)
        }

        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setSupportActionBar(binding.toolbar)

        val insetMask = WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, insets ->
            val bars = insets.getInsets(insetMask)
            binding.toolbar.updatePadding(left = bars.left, right = bars.right)
            binding.fragmentContainer.updatePadding(left = bars.left, right = bars.right, bottom = bars.bottom)
            insets
        }

        supportFragmentManager.addOnBackStackChangedListener { updateUpButton() }
        updateUpButton()

        if (savedInstanceState == null) {
            supportFragmentManager.commit {
                add(R.id.fragment_container, SettingsFragment())
            }

            analytics.sendScreenView("Settings")
        }
    }

    private fun updateUpButton() {
        supportActionBar?.setDisplayHomeAsUpEnabled(supportFragmentManager.backStackEntryCount > 0)
    }

    override fun onSupportNavigateUp(): Boolean {
        if (supportFragmentManager.backStackEntryCount > 0) {
            supportFragmentManager.popBackStack()
            return true
        }
        return super.onSupportNavigateUp()
    }

    override fun setTitle(titleId: Int) {
        super.setTitle(titleId)
        binding.collapsingToolbar.title = getString(titleId)
        updateUpButton()
    }

    override fun onResume() {
        super.onResume()
        updateUpButton()
        sharedPreferences.registerOnSharedPreferenceChangeListener(this)
    }

    override fun onPause() {
        sharedPreferences.unregisterOnSharedPreferenceChangeListener(this)
        super.onPause()
    }

    override fun onPreferenceStartFragment(caller: PreferenceFragmentCompat, pref: Preference): Boolean {
        val fragmentName = pref.fragment ?: return false
        if (fragmentName == ToggleFeatureActivity::class.java.name) {
            ToggleFeatureActivity.startWith(this, pref)
            return true
        }
        supportFragmentManager.commit {
            setReorderingAllowed(true)
            // Use Animator resources (not R.anim) so AndroidX Fragment supports predictive back seeking.
            setCustomAnimations(
                android.R.animator.fade_in,
                android.R.animator.fade_out,
                android.R.animator.fade_in,
                android.R.animator.fade_out
            )
            val fragment = supportFragmentManager.fragmentFactory.instantiate(classLoader, fragmentName)
            replace(R.id.fragment_container, fragment)
            addToBackStack(null)
        }
        return true
    }

    override fun onSharedPreferenceChanged(sharedPreferences: SharedPreferences?, key: String?) {
        BackupManager(this).dataChanged()
    }
}
