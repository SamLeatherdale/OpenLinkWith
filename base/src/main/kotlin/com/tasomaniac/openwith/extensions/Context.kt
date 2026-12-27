@file:Suppress("NOTHING_TO_INLINE")

package com.tasomaniac.openwith.extensions

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.os.Build
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.core.net.toUri
import timber.log.Timber

fun Context.restart() {
    val intent = packageManager.getLaunchIntentForPackage(packageName)!!
        .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    startActivity(intent)
}

inline fun Context.toast(@StringRes res: Int, duration: Int = Toast.LENGTH_SHORT) =
    showSafeToast(this, res, duration)

fun showSafeToast(context: Context, @StringRes res: Int, duration: Int = Toast.LENGTH_SHORT) {
    Toast.makeText(context.safeToastContext(), res, duration).show()
}

fun showSafeToast(context: Context, text: CharSequence, duration: Int = Toast.LENGTH_SHORT) {
    Toast.makeText(context.safeToastContext(), text, duration).show()
}

fun Context.openUrlSafely(url: String) {
    val intent = Intent(Intent.ACTION_VIEW, url.toUri())
    if (intent.resolveActivity(packageManager) == null) {
        return
    }
    try {
        startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        Timber.w(e, "No activity found to open url with scheme: %s", url.urlScheme())
        toast(com.tasomaniac.openwith.translations.R.string.error_cannot_start_activity)
    } catch (e: SecurityException) {
        Timber.w(e, "Permission denied opening url with scheme: %s", url.urlScheme())
        toast(com.tasomaniac.openwith.translations.R.string.error_cannot_start_activity)
    }
}

internal fun Context.safeToastContext(): Context =
    if (Build.VERSION.SDK_INT == Build.VERSION_CODES.N_MR1) SafeToastContext(this) else this

/**
 * Android 7.1.x (API 25) has a race inside Toast$TN.handleShow where NotificationManagerService
 * invalidates the token before WindowManager.addView runs, throwing an uncatchable BadTokenException.
 * Fixed in API 26 by catching BadTokenException inside handleShow.
 */
internal class SafeToastContext(base: Context) : ContextWrapper(base) {

    override fun getApplicationContext(): Context = this

    override fun getSystemService(name: String): Any? {
        val service = super.getSystemService(name)
        return when {
            Context.WINDOW_SERVICE == name && service is WindowManager -> SafeWindowManager(service)
            Context.LAYOUT_INFLATER_SERVICE == name && service is LayoutInflater -> service.cloneInContext(this)
            else -> service
        }
    }

    private class SafeWindowManager(private val base: WindowManager) : WindowManager by base {
        override fun addView(view: View?, params: ViewGroup.LayoutParams?) {
            try {
                base.addView(view, params)
            } catch (e: WindowManager.BadTokenException) {
                Timber.w(e, "Ignoring BadTokenException when showing Toast on API 25")
            }
        }
    }
}
