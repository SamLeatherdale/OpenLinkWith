package com.tasomaniac.openwith.resolver;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.widget.Toast;

import com.tasomaniac.openwith.extensions.ContextKt;
import com.tasomaniac.openwith.translations.R;
import com.tasomaniac.openwith.util.Intents;

import javax.inject.Inject;

import timber.log.Timber;

class ResolverNavigation implements ResolverView.Navigation {

    private final Activity activity;

    @Inject ResolverNavigation(ResolverActivity activity) {
        this.activity = activity;
    }

    @Override
    public void startSelected(Intent intent) {
        if (activity.isFinishing()) {
            return;
        }
        try {
            Intents.startActivityFixingIntent(activity, intent);
            dismiss();
        } catch (Exception e) {
            Timber.e(e);
            ContextKt.showSafeToast(activity, R.string.error_cannot_start_activity, Toast.LENGTH_SHORT);
        }
    }

    @Override
    public void startPreferred(Intent intent, CharSequence appLabel) {
        displayWarning(intent, appLabel);
        Intents.startActivityFixingIntent(activity, intent);
    }

    @Override
    public void openSystemShareSheet(String url) {
        if (activity.isFinishing()) {
            return;
        }
        Intent sendIntent = new Intent(Intent.ACTION_SEND)
                .setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, url);
        Intent chooser = Intent.createChooser(sendIntent, null);
        ComponentName[] excluded = new ComponentName[]{
                new ComponentName(activity.getPackageName(), "com.tasomaniac.openwith.ShareToOpenWith"),
                new ComponentName(activity.getPackageName(), "com.tasomaniac.openwith.homescreen.AddToHomeScreen")
        };
        chooser.putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, excluded);
        try {
            activity.startActivity(chooser);
        } catch (Exception e) {
            Timber.e(e);
        }
        dismiss();
    }

    private void displayWarning(Intent intent, CharSequence appLabel) {
        String message = activity.getString(R.string.warning_open_link_with_name, appLabel);
        if (BuildConfig.DEBUG) {
            message += "\nURL: " + intent.getDataString();
        }
        int length = BuildConfig.DEBUG ? Toast.LENGTH_LONG : Toast.LENGTH_SHORT;
        ContextKt.showSafeToast(activity, message, length);
    }

    @Override
    public void dismiss() {
        if (!activity.isFinishing()) {
            activity.finish();
        }
    }
}
