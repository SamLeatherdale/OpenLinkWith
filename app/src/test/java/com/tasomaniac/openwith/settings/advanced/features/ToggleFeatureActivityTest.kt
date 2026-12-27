package com.tasomaniac.openwith.settings.advanced.features

import android.app.Application
import android.content.Intent
import dagger.android.AndroidInjector
import dagger.android.HasAndroidInjector
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = ToggleFeatureActivityTest.FakeInjectorApp::class, sdk = [34])
class ToggleFeatureActivityTest {

    @Test
    fun missingFeatureExtra_finishesCleanlyWithoutCrashing() {
        val intent = Intent(RuntimeEnvironment.getApplication(), ToggleFeatureActivity::class.java)
        val controller = Robolectric.buildActivity(ToggleFeatureActivity::class.java, intent).create()

        assertThat(controller.get().isFinishing).isTrue()
    }

    @Test
    fun unknownFeatureExtra_finishesCleanlyWithoutCrashing() {
        val intent = Intent(RuntimeEnvironment.getApplication(), ToggleFeatureActivity::class.java)
            .putExtra("FEATURE", "pref_feature_does_not_exist")
        val controller = Robolectric.buildActivity(ToggleFeatureActivity::class.java, intent).create()

        assertThat(controller.get().isFinishing).isTrue()
    }

    class FakeInjectorApp : Application(), HasAndroidInjector {
        override fun androidInjector(): AndroidInjector<Any> = AndroidInjector { }
    }
}
