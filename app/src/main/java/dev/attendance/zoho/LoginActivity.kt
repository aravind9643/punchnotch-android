package dev.attendance.zoho

import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast

/**
 * Visible WebView for signing in to Zoho.
 *
 * The session lives in Android's shared CookieManager, so once this finishes
 * the off-screen engine and the background worker both reuse it — the same
 * session, so the login is performed once and reused.
 */
class LoginActivity : Activity() {

    private lateinit var web: WebView
    private val handler = Handler(Looper.getMainLooper())
    private var poll: Runnable? = null

    /** Guards against the poll and its callbacks racing to finish twice. */
    private var done = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        web = WebView(this)
        setContentView(web)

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

        web.webViewClient = WebViewClient()

        web.loadUrl(Prefs(this).zohoUrl)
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
                        finishSignedIn()
                    }
                }
                handler.postDelayed(this, 700)
            }
        }
        handler.post(poll!!)
    }

    private fun finishSignedIn() {
        handler.removeCallbacksAndMessages(null)
        CookieManager.getInstance().flush()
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
         * True once the punch button carries a real label.
         *
         * The label names the NEXT action, so "Check-out" means signed in and
         * currently checked in — either wording proves the session works.
         */
        private const val WIDGET_PRESENT =
            "(function(){var b=document.querySelector('#ZPAtt_check_in_out');" +
                "return b && /check\\s*-?\\s*(in|out)/i" +
                ".test((b.innerText||b.textContent||'').trim()) ? 'y':'n';})();"
    }
}
