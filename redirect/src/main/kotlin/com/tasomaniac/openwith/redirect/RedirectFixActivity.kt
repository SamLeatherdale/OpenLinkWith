package com.tasomaniac.openwith.redirect

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.view.View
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
                intent.component = ComponentName(this, ResolverActivity::class.java)
                intent.addFlags(Intent.FLAG_ACTIVITY_FORWARD_RESULT)
                intent.putExtra(EXTRA_UNSHORT, unshortened)
                startActivity(intent)
                finish()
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
            // Only preserve MIME type for ACTION_VIEW intents; ACTION_SEND uses text/plain for the shared message body.
            val preservedType = if (Intent.ACTION_VIEW == sourceIntent.action) sourceIntent.type else null
            return Intent(activity, RedirectFixActivity::class.java)
                .putExtra(EXTRA_UNSHORT, false)
                .putExtras(sourceIntent)
                .setAction(Intent.ACTION_VIEW)
                .setDataAndType(uri, preservedType)
                .apply {
                    val uriFlags = sourceIntent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION
                    if (uriFlags != 0) {
                        addFlags(uriFlags)
                        if (Intent.ACTION_VIEW == sourceIntent.action) {
                            clipData = sourceIntent.clipData
                        }
                    }
                }
        }

        @JvmField
        val EXTRA_UNSHORT = "com.tasomaniac.openwith.resolver.UNSHORT"

        private fun Intent.withUrl(url: String): Intent {
            val currentType = type
            return setDataAndType(url.toUri(), currentType)
        }
    }
}
