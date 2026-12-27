package com.tasomaniac.openwith.intro.lib;

import static org.assertj.core.api.Assertions.assertThat;

import android.app.Application;
import android.os.Bundle;
import android.view.KeyEvent;

import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.viewpager2.widget.ViewPager2;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import dagger.android.AndroidInjector;
import dagger.android.HasAndroidInjector;

@RunWith(RobolectricTestRunner.class)
@Config(application = AppIntroTest.FakeInjectorApp.class, sdk = 34)
public class AppIntroTest {

    @Test
    public void onKeyDown_advancesViewPager2AndCallsDoneOnLastPageWithoutClassCastException() {
        TestAppIntro activity = Robolectric.buildActivity(TestAppIntro.class).create().get();
        ViewPager2 pager = activity.findViewById(R.id.view_pager);

        assertThat(pager.getCurrentItem()).isEqualTo(0);
        assertThat(activity.doneCount).isEqualTo(0);

        activity.onKeyDown(KeyEvent.KEYCODE_DPAD_CENTER, new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_CENTER));
        assertThat(pager.getCurrentItem()).isEqualTo(1);
        assertThat(activity.doneCount).isEqualTo(0);

        activity.onKeyDown(KeyEvent.KEYCODE_ENTER, new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER));
        assertThat(activity.doneCount).isEqualTo(1);
    }

    public static class TestAppIntro extends AppIntro {
        int doneCount = 0;

        @Override
        protected void onCreate(@Nullable Bundle savedInstanceState) {
            setTheme(androidx.appcompat.R.style.Theme_AppCompat_NoActionBar);
            super.onCreate(savedInstanceState);
        }

        @Override
        public void init(@Nullable Bundle savedInstanceState) {
            addPage(new Fragment());
            addPage(new Fragment());
        }

        @Override
        public void onSkipPressed() {
        }

        @Override
        public void onNextPressed() {
        }

        @Override
        public void onDonePressed() {
            doneCount++;
        }
    }

    public static class FakeInjectorApp extends Application implements HasAndroidInjector {
        @Override
        public AndroidInjector<Object> androidInjector() {
            return instance -> { };
        }
    }
}
