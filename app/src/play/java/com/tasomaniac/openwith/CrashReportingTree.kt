package com.tasomaniac.openwith

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.crashlytics.crashlytics
import com.tasomaniac.openwith.extensions.redactUrls
import com.tasomaniac.openwith.extensions.sanitizeThrowable
import timber.log.Timber

internal class CrashReportingTree : Timber.Tree() {
    private val crashlytics = Firebase.crashlytics

    override fun log(priority: Int, tag: String?, message: String, t: Throwable?) {
        if (priority == Log.VERBOSE || priority == Log.DEBUG) {
            return
        }
        val safeMessage = try {
            redactUrls(message)
        } catch (_: Throwable) {
            "[log redaction failed]"
        }
        crashlytics.log("$tag: $safeMessage")
        if (t != null && priority >= Log.WARN) {
            crashlytics.recordException(sanitizeThrowable(t))
        }
    }
}
