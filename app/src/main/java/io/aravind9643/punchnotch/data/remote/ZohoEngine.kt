package io.aravind9643.punchnotch.data.remote

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import io.aravind9643.punchnotch.data.prefs.Prefs
import kotlin.coroutines.resume
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

/** Where attendance is read from and punched to. */
interface AttendanceSource {
    suspend fun readStatus(url: String): ZohoEngine.Status
    suspend fun punch(action: String, url: String): ZohoEngine.PunchResult
}

/**
 * Drives the Zoho ESS page inside an off-screen WebView. No Zoho API is used.
 *
 * Selectors, verified against the live page:
 *
 *   #ZPAtt_check_in_out  punch button; its label names the NEXT action,
 *                        so "Check-out" means we are currently IN
 *   #att_status          our own status ("Office In" / "Out") — NOT
 *                        .zpl_msp-status, which also covers the manager
 *   #totalInTime         worked timer, three spans (h/m/s)
 *   #user_detailsBand    profile band (id / name / designation)
 */
class ZohoEngine(private val context: Context) : AttendanceSource {

    data class Status(
        val state: String,          // "in" | "out" | "unknown"
        val status: String,
        val worked: String,
        val employeeId: String,
        val name: String,
        val role: String,
    )

    class SessionExpired(message: String) : Exception(message)

    companion object {
        /**
         * No default: the URL is tenant-specific, so it is collected during
         * setup rather than shipped in the app.
         */
        const val DEFAULT_URL = ""

        /**
         * A single evaluateJavascript round trip. Generous, because it is a
         * safety net against a dropped callback, not a performance budget.
         */
        private const val EVAL_TIMEOUT_MS = 10_000L

        /** Whole settle loop, bounding 12 attempts of 500 ms plus overhead. */
        private const val SETTLE_TIMEOUT_MS = 20_000L

        private const val BTN = "#ZPAtt_check_in_out"
        private const val STATUS = "#att_status"
        private const val TIMER = "#totalInTime"
        private const val BAND = "#user_detailsBand"

        /**
         * Reads the whole widget in one call, so the label, status and timer
         * always come from the same moment.
         */
        private val READ_WIDGET = """
            (function () {
              var t = function (el) {
                return el ? (el.innerText || '').replace(/\s+/g, ' ').trim() : '';
              };
              var btn = document.querySelector('$BTN');
              var timer = document.querySelector('$TIMER');
              var band = document.querySelector('$BAND');

              var worked = '';
              if (timer) {
                var parts = [];
                var spans = timer.querySelectorAll('span');
                for (var i = 0; i < spans.length; i++) {
                  var v = spans[i].textContent.trim();
                  if (v) parts.push(v);
                }
                if (parts.length) worked = parts.join(':');
              }

              var name = '', role = '', id = '';
              if (band) {
                name = t(band.querySelector('.zpl_emdts .zpl_ellipsis'));
                role = t(band.querySelector('.zpl_emdts .zpl_ellipsis + div'));
                var m = t(band).match(/^(\d+)\s*-/);
                id = m ? m[1] : '';
                name = name.replace(/^\d+\s*-\s*/, '');
              }

              return JSON.stringify({
                present: !!btn,
                label: t(btn),
                status: t(document.querySelector('$STATUS')),
                worked: worked,
                id: id, name: name, role: role
              });
            })();
        """

        /**
         * The SPA inserts the button before filling its label, so waiting for
         * the element alone yields an empty label that reads as "unknown" and
         * renders as a bogus "Checked out / 00:00:00". Require real text.
         */
        private val READY = """
            (function () {
              var b = document.querySelector('$BTN');
              if (!b) return 'false';
              return /check-?(in|out)/i.test((b.innerText || '').trim()) ? 'true' : 'false';
            })();
        """

        // "Yet to check-in" contains "in", so match the specific phrasings.
        private val IS_IN = Regex("""\b(office|remote)\s+in\b""", RegexOption.IGNORE_CASE)
        private val IS_OUT = Regex("""(^|\b)(out|yet to check)""", RegexOption.IGNORE_CASE)

        fun stateFromLabel(label: String): String = when {
            Regex("check-?out", RegexOption.IGNORE_CASE).containsMatchIn(label) -> "in"
            Regex("check-?in", RegexOption.IGNORE_CASE).containsMatchIn(label) -> "out"
            else -> "unknown"
        }
    }

    private val main = Handler(Looper.getMainLooper())

    /**
     * Answers Zoho's geolocation request without a prompt.
     *
     * A hidden WebView cannot show a permission dialog, so an unanswered
     * request would hang the page. With a configured coordinate the position
     * is supplied; otherwise it is denied immediately so the page takes its
     * no-location path. Either way the device is never asked for a real fix,
     * and the app holds no location permission.
     *
     * [installGeo] wraps the replacement so a failure is contained and
     * visible rather than silently leaving the real API in place.
     */
    private fun geoScript(): String {
        val geo = Prefs(context).geolocation
        val p = geo.split(",").map { it.trim().toDoubleOrNull() }

        if (geo.isBlank() || p.size < 2 || p[0] == null || p[1] == null) {
            return installGeo(
                """
                {
                  getCurrentPosition: function (ok, err) {
                    if (err) err({ code: 1, message: 'User denied Geolocation',
                                   PERMISSION_DENIED: 1 });
                  },
                  watchPosition: function () { return 0; },
                  clearWatch: function () {}
                }
                """
            )
        }

        val acc = p.getOrNull(2) ?: 50.0
        return installGeo(
            """
            {
              getCurrentPosition: function (ok) {
                ok({ coords: { latitude: ${p[0]}, longitude: ${p[1]},
                     accuracy: $acc, altitude: null, altitudeAccuracy: null,
                     heading: null, speed: null }, timestamp: Date.now() });
              },
              watchPosition: function () { return 0; },
              clearWatch: function () {}
            }
            """
        )
    }

    /**
     * Installs [impl] as navigator.geolocation, with a prototype fallback.
     *
     * Defining an own property normally shadows the prototype accessor, but
     * on some WebView builds that throws. Falling back to redefining it on
     * Navigator.prototype covers those, and the try/catch means a failure
     * cannot take the page down with it.
     */
    private fun installGeo(impl: String): String = """
        (function () {
          var impl = $impl;
          try {
            Object.defineProperty(navigator, 'geolocation', {
              configurable: true, value: impl
            });
          } catch (e) {
            try {
              Object.defineProperty(
                Object.getPrototypeOf(navigator), 'geolocation', {
                  configurable: true, get: function () { return impl; }
                }
              );
            } catch (e2) { /* real API stays; the page still loads */ }
          }
        })();
    """

    /** Creates the off-screen WebView. Must run on the main thread. */
    private fun newWebView(url: String): WebView {
        val wv = WebView(context)
        wv.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            // Zoho serves a desktop layout at this URL; the selectors above
            // are for that layout, so request it explicitly.
            userAgentString = userAgentString.replace("Mobile", "").replace("Android", "")
            loadWithOverviewMode = true
            useWideViewPort = true
        }
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(wv, true)

        // Inject before the page's own scripts run on every navigation, so
        // Zoho never sees the real geolocation API.
        val geo = geoScript()
        wv.webViewClient = object : WebViewClient() {
            override fun onPageStarted(
                view: WebView?, u: String?, favicon: android.graphics.Bitmap?
            ) {
                view?.evaluateJavascript(geo, null)
            }
            override fun onPageFinished(view: WebView?, u: String?) {
                view?.evaluateJavascript(geo, null)
            }
        }

        // A hidden WebView cannot prompt, so answer the native request too.
        wv.webChromeClient = object : android.webkit.WebChromeClient() {
            override fun onGeolocationPermissionsShowPrompt(
                origin: String?,
                callback: android.webkit.GeolocationPermissions.Callback?,
            ) {
                val allow = Prefs(context).geolocation.isNotBlank()
                callback?.invoke(origin, allow, false)
            }
        }

        wv.loadUrl(url)
        return wv
    }

    /**
     * Evaluates [js] in the page, returning "" if the result never arrives.
     *
     * A WebView drops any pending evaluateJavascript callback when the page
     * navigates — which is exactly what happens when Zoho redirects an
     * unauthenticated load to its login page. Without a timeout that dropped
     * callback would suspend forever and the caller's spinner would never
     * stop, so treat silence as an empty result.
     */
    private suspend fun eval(wv: WebView, js: String): String =
        withTimeoutOrNull(EVAL_TIMEOUT_MS) {
            suspendCancellableCoroutine { cont ->
                main.post {
                    // Guard against the callback firing twice; resuming an
                    // already-resumed continuation throws.
                    var done = false
                    wv.evaluateJavascript(js) { raw ->
                        if (done) return@evaluateJavascript
                        done = true
                        // Results come back JSON-encoded; unwrap a quoted string.
                        val v = if (raw == null || raw == "null") "" else raw
                        cont.resume(
                            v.trim('"').replace("\\\"", "\"").replace("\\\\", "\\")
                        )
                    }
                }
            }
        } ?: ""

    /** Polls until the page reports ready, or times out. */
    private suspend fun awaitReady(wv: WebView, timeoutMs: Long): Boolean {
        val ok = withTimeoutOrNull(timeoutMs) {
            while (true) {
                if (eval(wv, READY) == "true") return@withTimeoutOrNull true
                delay(500)
            }
            @Suppress("UNREACHABLE_CODE") false
        }
        return ok == true
    }

    private suspend fun readWidget(wv: WebView): JSONObject {
        val raw = eval(wv, READ_WIDGET)
        return if (raw.isBlank()) JSONObject() else JSONObject(raw)
    }

    /**
     * Reads the widget, retrying while it still looks half-built.
     *
     * The SPA fills the button label, the status line and the timer at
     * slightly different moments, so a single read can return a usable label
     * with a blank status — enough to compute the wrong state.
     */
    private suspend fun readSettled(wv: WebView, attempts: Int = 12): JSONObject {
        // Bounded overall: each eval already times out, but a page that keeps
        // returning nothing must not hold the caller open indefinitely.
        return withTimeoutOrNull(SETTLE_TIMEOUT_MS) {
            var w = readWidget(wv)
            for (i in 0 until attempts) {
                val settled = w.optString("status").isNotBlank() &&
                    stateFromLabel(w.optString("label")) != "unknown"
                if (settled) return@withTimeoutOrNull w
                delay(500)
                w = readWidget(wv)
            }
            w
        } ?: JSONObject()
    }

    /**
     * Creates the WebView, runs [block] against it, and always destroys it.
     *
     * Keeping the lifecycle here means callers get a non-null WebView, rather
     * than a `var wv: WebView?` that every call site has to unwrap.
     */
    private suspend fun <T> withWebView(url: String, block: suspend (WebView) -> T): T {
        val wv: WebView = suspendCancellableCoroutine { c ->
            main.post { c.resume(newWebView(url)) }
        }
        try {
            return block(wv)
        } finally {
            main.post { wv.destroy() }
        }
    }

    /** Reads the current attendance state. Throws if not signed in. */
    override suspend fun readStatus(url: String): Status =
        withWebView(url) { wv ->
            if (!awaitReady(wv, 30_000)) {
                throw SessionExpired("Not signed in, or the page did not load.")
            }

            val w = readSettled(wv)
            val state = stateFromLabel(w.optString("label"))
            if (state == "unknown") {
                throw Exception(
                    "Could not determine state (label=\"${w.optString("label")}\", " +
                        "status=\"${w.optString("status")}\")."
                )
            }

            Status(
                state = state,
                status = w.optString("status"),
                worked = w.optString("worked"),
                employeeId = w.optString("id"),
                name = w.optString("name"),
                role = w.optString("role"),
            )
        }

    data class PunchResult(val changed: Boolean, val state: String, val status: String)

    /** Clicks the punch button and verifies the result actually flipped. */
    override suspend fun punch(action: String, url: String): PunchResult =
        withWebView(url) { wv ->
            if (!awaitReady(wv, 30_000)) {
                throw SessionExpired("Not signed in, or the page did not load.")
            }

            // Settle before deciding anything. awaitReady only guarantees the
            // button has *some* label; the status line and the final label may
            // still be filling in, and acting on a transitional read is how a
            // punch ends up wrongly reported as "already out".
            val before = readSettled(wv)
            val state = stateFromLabel(before.optString("label"))
            val statusBefore = before.optString("status")

            if (state == "unknown" || statusBefore.isBlank()) {
                throw Exception(
                    "Could not read the attendance widget (label=\"" +
                        before.optString("label") + "\", status=\"$statusBefore\")."
                )
            }
            if (state == action) {
                return@withWebView PunchResult(false, state, statusBefore)
            }

            eval(wv, "document.querySelector('$BTN').click(); 'ok';")

            // Confirmation dialog, if the tenant shows one. Scoped to a real
            // dialog: a page-wide search would find the punch button itself
            // (now showing the opposite label) and undo the punch.
            delay(1500)
            eval(
                wv,
                """
                (function () {
                  var dlg = document.querySelector('[role="dialog"], .zdialog, .zpl_popup');
                  if (!dlg || dlg.offsetParent === null) return 'none';
                  var els = dlg.querySelectorAll('button, .zbutton');
                  for (var i = 0; i < els.length; i++) {
                    var txt = (els[i].innerText || '').trim();
                    if (/^(yes|ok|confirm|proceed|submit)$/i.test(txt)) {
                      els[i].click(); return 'clicked';
                    }
                  }
                  return 'none';
                })();
                """
            )

            var after = state
            var status = ""
            for (attempt in 0 until 20) {
                delay(1000)
                val w = readWidget(wv)
                after = stateFromLabel(w.optString("label"))
                status = w.optString("status")
                val agrees = if (action == "in") IS_IN.containsMatchIn(status)
                             else IS_OUT.containsMatchIn(status)
                if (after == action && agrees) break
            }

            if (after != action) {
                throw Exception("Clicked check-$action but the widget reports \"$after\" (status: \"$status\").")
            }
            PunchResult(true, after, status)
        }
}
