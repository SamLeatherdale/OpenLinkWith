package com.tasomaniac.openwith.redirect

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.core.app.ShareCompat
import androidx.core.net.toUri
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import com.tasomaniac.android.widget.DelayedProgressBar
import com.tasomaniac.openwith.resolver.ResolverActivity
import com.tasomaniac.openwith.rx.SchedulingStrategy
import dagger.android.support.DaggerAppCompatActivity
import io.reactivex.Maybe
import io.reactivex.MaybeTransformer
import io.reactivex.Single
import io.reactivex.disposables.Disposable
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import timber.log.Timber
import javax.inject.Inject

class RedirectFixActivity : DaggerAppCompatActivity() {

    @Inject lateinit var browserIntentChecker: BrowserIntentChecker
    @Inject lateinit var redirectFixer: RedirectFixer
    @Inject lateinit var urlFix: UrlFix
    @Inject lateinit var schedulingStrategy: SchedulingStrategy

    private var disposable: Disposable? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.redirect_activity)

        val rootView = findViewById<View>(R.id.resolver_root)
        val insetMask = WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
        ViewCompat.setOnApplyWindowInsetsListener(rootView) { view, insets ->
            val bars = insets.getInsets(insetMask)
            view.updatePadding(left = bars.left, right = bars.right, bottom = bars.bottom)
            insets
        }

        // Check for intent extra
        val unshorten = intent.getBooleanExtra(EXTRA_UNSHORT, false)

        val progress = findViewById<DelayedProgressBar>(R.id.resolver_progress)
        progress.show(true)

        val source = Intent(intent).apply {
            component = null
        }
        val originalUrl = source.dataString ?: run {
            finish()
            return
        }
        disposable = Single.just(source)
            .filter { unshorten || browserIntentChecker.hasOnlyBrowsers(it) }
            .map { urlFix.fixUrls(it.dataString!!) }
            .flatMap {
                Maybe.fromCallable<HttpUrl> { it.toHttpUrlOrNull() }
            }
            .compose(if (unshorten) redirectTransformer
            else MaybeTransformer { it.map { url -> RedirectFixer.RedirectResult(url, completed = false) } })
            .map { RedirectOutcome(it.url.toString(), it.completed) }
            .toSingle(RedirectOutcome(originalUrl, completed = false)) // fall-back to original data if anything goes wrong
            .map { outcome -> outcome.copy(url = urlFix.fixUrls(outcome.url)) } // fix again after potential redirect
            .map { outcome -> source.withUrl(outcome.url) to outcome.completed }
            .compose(schedulingStrategy.forSingle())
            .subscribe { (intent, unshortened) ->
                if (isFinishing || isDestroyed) {
                    return@subscribe
                }
                intent.component = ComponentName(this, ResolverActivity::class.java)
                intent.addFlags(Intent.FLAG_ACTIVITY_FORWARD_RESULT)
                intent.putExtra(EXTRA_UNSHORT, unshortened)
                startResolver(intent)
                finish()
            }
    }

    private fun startResolver(intent: Intent) {
        try {
            startActivity(intent)
        } catch (e: RuntimeException) {
            if (isFileDescriptorParcelError(e)) {
                Timber.w(e, "Stripping foreign extras after file descriptor parcel error")
                startActivity(stripForeignExtras(intent))
            } else {
                throw e
            }
        }
    }

    private val redirectTransformer = MaybeTransformer<HttpUrl, RedirectFixer.RedirectResult> { source ->
        source.flatMap { httpUrl ->
            redirectFixer
                .resolveRedirects(httpUrl)
                .toMaybe()
        }
    }

    private data class RedirectOutcome(
        val url: String,
        val completed: Boolean
    )

    override fun onDestroy() {
        disposable?.dispose()
        super.onDestroy()
    }

    companion object {

        @JvmStatic
        fun createIntent(activity: Activity, foundUrl: String): Intent {
            val sourceIntent = activity.intent
            val uri = foundUrl.toUri()
            // Only preserve MIME type and extras for ACTION_VIEW intents; ACTION_SEND/PROCESS_TEXT/MAIN
            // carry unrelated extras that can include file-descriptor-backed LazyValues on Android 16+.
            val isViewIntent = Intent.ACTION_VIEW == sourceIntent.action
            val preservedType = if (isViewIntent) sourceIntent.type else null
            return Intent(activity, RedirectFixActivity::class.java)
                .putExtra(EXTRA_UNSHORT, false)
                .apply {
                    if (isViewIntent) {
                        putExtras(sourceIntent)
                    }
                }
                .setAction(Intent.ACTION_VIEW)
                .setDataAndType(uri, preservedType)
                .apply {
                    val uriFlags = sourceIntent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION
                    if (uriFlags != 0) {
                        addFlags(uriFlags)
                        if (isViewIntent) {
                            clipData = sourceIntent.clipData
                        }
                    }
                }
        }

        internal fun isFileDescriptorParcelError(throwable: Throwable): Boolean {
            var current: Throwable? = throwable
            while (current != null) {
                if (current.message?.contains("file descriptors", ignoreCase = true) == true) {
                    return true
                }
                current = current.cause
            }
            return false
        }

        internal fun stripForeignExtras(source: Intent): Intent {
            val clean = Intent(source.action, source.data).apply {
                if (source.type != null) {
                    setDataAndType(source.data, source.type)
                }
                component = source.component
                flags = source.flags
                clipData = source.clipData
            }
            for (key in PRESERVED_EXTRA_KEYS) {
                when (key) {
                    EXTRA_UNSHORT, ResolverActivity.EXTRA_ADD_TO_HOME_SCREEN -> {
                        if (source.hasExtra(key)) {
                            clean.putExtra(key, source.getBooleanExtra(key, false))
                        }
                    }
                    else -> {
                        val value = source.getStringExtra(key)
                        if (value != null) {
                            clean.putExtra(key, value)
                        }
                    }
                }
            }
            return clean
        }

        private val PRESERVED_EXTRA_KEYS = arrayOf(
            "com.tasomaniac.openwith.resolver.UNSHORT",
            ResolverActivity.EXTRA_ADD_TO_HOME_SCREEN,
            ShareCompat.EXTRA_CALLING_PACKAGE,
            "android.support.v4.app.EXTRA_CALLING_PACKAGE"
        )

        @JvmField
        val EXTRA_UNSHORT = "com.tasomaniac.openwith.resolver.UNSHORT"

        private fun Intent.withUrl(url: String): Intent {
            val currentType = type
            return setDataAndType(url.toUri(), currentType)
        }
    }
}
