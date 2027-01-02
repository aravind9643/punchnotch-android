package io.aravind9643.punchnotch.feature.login

import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.ProgressBar
import android.widget.Toast
import io.aravind9643.punchnotch.R
import io.aravind9643.punchnotch.data.prefs.Prefs

/**
 * Visible WebView for signing in to Zoho, and where the ESS URL comes from.
 *
 * Signing in is unavoidable, and Zoho redirects to the attendance overview
 * afterwards — so the address that used to be typed by hand is simply read
 * off the page once the punch widget appears.
 *
 * The session lives in Android's shared CookieManager, so the off-screen
 * engine and the background receiver both reuse it: one sign-in, not three.
 */
class LoginActivity : Activity() {

    private lateinit var web: WebView
    private lateinit var progress: ProgressBar
    private val handler = Handler(Looper.getMainLooper())
    private var poll: Runnable? = null

    /** Guards against the poll and its callbacks racing to finish twice. */
    private var done = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        web = WebView(this)

        // A determinate bar across the top: Zoho's sign-in takes a moment to
        // load, and a blank white screen with no sign of progress reads as a
        // hung app.
        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
            )
        }

        setContentView(
            FrameLayout(this).apply {
                fitsSystemWindows = true
                setBackgroundColor(getColor(R.color.window_background))
                addView(
                    web,
                    FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT,
                    )
                )
                addView(progress)
            }
        )

        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, true)

        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            // Match the engine's desktop layout, or the selectors will not
            // find the widget after login.
            userAgentString = userAgentString.replace("Mobile", "").replace("Android", "")
            useWideViewPort = true
            loadWithOverviewMode = true
            builtInZoomControls = true
            displayZoomControls = false
        }

        // onProgressChanged is finer-grained than page start/finish, which
        // matters on a single page app where most of the work happens after
        // the document has technically finished loading.
        web.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                progress.progress = newProgress
                progress.visibility = if (newProgress >= 100) View.GONE else View.VISIBLE
            }
        }
        web.webViewClient = WebViewClient()

        // A known URL goes straight to the overview — an existing session
        // lands there without a login prompt. Otherwise start at sign-in and
        // let the redirect reveal the address.
        val saved = Prefs(this).zohoUrl
        web.loadUrl(if (saved.isNotBlank()) saved else SIGN_IN_URL)
        startWatching()
    }

    /**
     * Polls for the punch widget until it appears.
     *
     * Checking once in onPageFinished was not enough: Zoho People is a single
     * page app, so the post-login navigation and the widget render both happen
     * after that callback has already run. The screen then stayed open on a
     * perfectly signed-in page because nothing was still looking.
     */
    private fun startWatching() {
        poll = object : Runnable {
            override fun run() {
                if (isFinishing || done) return
                web.evaluateJavascript(WIDGET_PRESENT) { result ->
                    if (!done && result.contains("y")) {
                        done = true
                        // Capture before finishing: the WebView is destroyed
                        // in onDestroy and its url goes with it.
                        finishSignedIn(web.url)
                    }
                }
                handler.postDelayed(this, 700)
            }
        }
        handler.post(poll!!)
    }

    private fun finishSignedIn(landedOn: String?) {
        handler.removeCallbacksAndMessages(null)
        CookieManager.getInstance().flush()

        val prefs = Prefs(this)
        // Record the address the widget was actually found on, so later reads
        // and scheduled punches load exactly this page. Only accept it if it
        // looks like the overview, since the poll could in principle fire on
        // some other page carrying the same element id.
        val discovered = landedOn?.takeIf { looksLikeOverview(it) }
        if (discovered != null && discovered != prefs.zohoUrl) {
            prefs.zohoUrl = discovered
            prefs.log("INFO", "attendance page detected")
        }

        Toast.makeText(this, "Signed in — session saved", Toast.LENGTH_SHORT).show()
        // RESULT_OK lets the setup flow know sign-in actually succeeded,
        // rather than the screen merely being closed.
        setResult(RESULT_OK)
        finish()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        CookieManager.getInstance().flush()
        web.destroy()
        super.onDestroy()
    }

    companion object {
        /**
         * Zoho's own sign-in page for People.
         *
         * Region-neutral: Zoho redirects to the right data centre (.in, .com,
         * .eu and so on) for the account, and the address we keep afterwards
         * is whatever it actually landed on.
         */
        const val SIGN_IN_URL =
            "https://accounts.zoho.com/signin?servicename=zohopeople"

        /**
         * True once the punch button carries a real label.
         *
         * The label names the NEXT action, so "Check-out" means signed in and
         * currently checked in — either wording proves the session works.
         */
        private const val WIDGET_PRESENT =
            "(function(){var b=document.querySelector('#ZPAtt_check_in_out');" +
                "return b && /check\\s*-?\\s*(in|out)/i" +
                ".test((b.innerText||b.textContent||'').trim()) ? 'y':'n';})();"

        /**
         * Sanity check on a discovered address.
         *
         * Guards against saving a sign-in or interstitial page as the
         * attendance URL, which would break every later read.
         */
        fun looksLikeOverview(url: String): Boolean =
            url.startsWith("http") &&
                !url.contains("accounts.zoho", ignoreCase = true) &&
                url.contains("#home/myspace", ignoreCase = true)
    }
}
