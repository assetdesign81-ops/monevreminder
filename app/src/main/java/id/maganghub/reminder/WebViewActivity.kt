package id.maganghub.reminder

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Bundle
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import id.maganghub.reminder.data.MagangHubConstants
import id.maganghub.reminder.data.ReminderRepository
import id.maganghub.reminder.data.TrackingStatus
import id.maganghub.reminder.network.MagangHubApiClient
import id.maganghub.reminder.sync.MagangHubSyncManager
import id.maganghub.reminder.sync.SyncOutcome
import id.maganghub.reminder.ui.theme.MagangHubReminderTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.time.LocalDate

class WebViewActivity : ComponentActivity() {

    private var webViewRef: WebView? = null
    private var loadingProgress by mutableIntStateOf(0)
    private var statusSubtitle by mutableStateOf("Login akun SIAPkerja ID / isi absen")
    private var syncJob: Job? = null
    private var autoFillPending: Boolean = false
    private var hasSavedDraft by mutableStateOf(false)

    @Volatile
    private var lastProfileJson: String? = null
    @Volatile
    private var lastHomeJson: String? = null

    private var pendingGeoOrigin: String? = null
    private var pendingGeoCallback: GeolocationPermissions.Callback? = null

    private val locationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        val origin = pendingGeoOrigin
        val callback = pendingGeoCallback
        if (origin != null && callback != null) {
            callback.invoke(origin, granted, false)
        }
        pendingGeoOrigin = null
        pendingGeoCallback = null
    }

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val initialUrl = intent.getStringExtra(EXTRA_URL) ?: MagangHubConstants.DASHBOARD_URL
        autoFillPending = intent.getBooleanExtra(EXTRA_AUTO_FILL_DRAFT, false)
        hasSavedDraft = ReminderRepository(this).loadDailyDraft().hasAnyContent

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                val wv = webViewRef
                if (wv != null && wv.canGoBack()) {
                    wv.goBack()
                } else {
                    finishWithSync()
                }
            }
        })

        setContent {
            MagangHubReminderTheme {
                Scaffold(
                    topBar = {
                        TopAppBar(
                            navigationIcon = {
                                IconButton(onClick = { finishWithSync() }) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                        contentDescription = "Kembali"
                                    )
                                }
                            },
                            title = {
                                Column {
                                    Text(
                                        text = "MagangHub Monev",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = statusSubtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            },
                            actions = {
                                if (hasSavedDraft) {
                                    IconButton(onClick = { injectDraftAutoFill(webViewRef) }) {
                                        Icon(
                                            imageVector = Icons.Rounded.AutoFixHigh,
                                            contentDescription = "Tempel Draft Laporan"
                                        )
                                    }
                                }
                                IconButton(onClick = { webViewRef?.reload() }) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = "Muat ulang"
                                    )
                                }
                                TextButton(onClick = { finishWithSync() }) {
                                    Text("Selesai", fontWeight = FontWeight.Bold)
                                }
                            }
                        )
                    }
                ) { innerPadding ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        if (loadingProgress in 1..99) {
                            LinearProgressIndicator(
                                progress = { loadingProgress / 100f },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        AndroidView(
                            modifier = Modifier.fillMaxSize(),
                            factory = { ctx ->
                                createConfiguredWebView(ctx).also { wv ->
                                    webViewRef = wv
                                    wv.loadUrl(initialUrl)
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createConfiguredWebView(context: Context): WebView {
        val cookieManager = CookieManager.getInstance()
        cookieManager.setAcceptCookie(true)

        return WebView(context).apply {
            cookieManager.setAcceptThirdPartyCookies(this, true)
            addJavascriptInterface(MagangHubJsBridge(), "MagangHubBridge")

            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                databaseEnabled = true
                setGeolocationEnabled(true)
                loadWithOverviewMode = true
                useWideViewPort = true
            }

            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    loadingProgress = newProgress
                }

                override fun onGeolocationPermissionsShowPrompt(
                    origin: String?,
                    callback: GeolocationPermissions.Callback?
                ) {
                    if (origin == null || callback == null) return
                    val hasFine = ContextCompat.checkSelfPermission(
                        this@WebViewActivity,
                        Manifest.permission.ACCESS_FINE_LOCATION
                    ) == PackageManager.PERMISSION_GRANTED
                    val hasCoarse = ContextCompat.checkSelfPermission(
                        this@WebViewActivity,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                    ) == PackageManager.PERMISSION_GRANTED

                    if (hasFine || hasCoarse) {
                        callback.invoke(origin, true, false)
                    } else {
                        pendingGeoOrigin = origin
                        pendingGeoCallback = callback
                        locationPermissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION
                            )
                        )
                    }
                }
            }

            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: WebResourceRequest?
                ): Boolean {
                    val uri = request?.url ?: return false
                    if (uri.scheme.equals("http", ignoreCase = true) &&
                        uri.host?.endsWith("kemnaker.go.id", ignoreCase = true) == true
                    ) {
                        val upgraded = uri.buildUpon().scheme("https").build().toString()
                        view?.loadUrl(upgraded)
                        return true
                    }
                    return false
                }

                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                    super.onPageStarted(view, url, favicon)
                    if (url != null && url.startsWith(MagangHubConstants.ORIGIN_URL)) {
                        view?.evaluateJavascript(JS_NETWORK_HOOK, null)
                    }
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    CookieManager.getInstance().flush()
                    if (url != null && url.startsWith(MagangHubConstants.ORIGIN_URL)) {
                        view?.evaluateJavascript(JS_NETWORK_HOOK, null)
                        view?.evaluateJavascript(JS_ACTIVE_SYNC, null)
                        if (autoFillPending && url.contains("/dashboard/riwayat")) {
                            autoFillPending = false
                            injectDraftAutoFill(view)
                        }
                        triggerDebouncedNativeSync()
                    }
                }
            }
        }
    }

    private inner class MagangHubJsBridge {
        @JavascriptInterface
        fun onAuthToken(token: String) {
            val cleaned = token.trim()
            if (cleaned.isNotEmpty()) {
                ReminderRepository(applicationContext).saveAccessToken(cleaned)
            }
        }

        @JavascriptInterface
        fun onProfileJson(json: String) {
            if (json.isBlank()) return
            lastProfileJson = json
            applyWebPayloadsOnMain()
        }

        @JavascriptInterface
        fun onHomeJson(json: String) {
            if (json.isBlank()) return
            lastHomeJson = json
            applyWebPayloadsOnMain()
        }

        @JavascriptInterface
        fun onDraftAutoFilled(filledCount: Int) {
            runOnUiThread {
                statusSubtitle = if (filledCount > 0) {
                    "Draft ditempel ke $filledCount kolom · Cek lokasi & Kirim!"
                } else {
                    "Buka form 'Isi Laporan Hari Ini' lalu tap ikon tongkat untuk tempel draft"
                }
            }
        }
    }

    private fun injectDraftAutoFill(view: WebView?) {
        val targetView = view ?: return
        val draft = ReminderRepository(this).loadDailyDraft()
        if (!draft.hasAnyContent) {
            statusSubtitle = "Draft masih kosong"
            return
        }

        val activityLiteral = JSONObject.quote(draft.activity)
        val learningLiteral = JSONObject.quote(draft.learning)
        val obstaclesLiteral = JSONObject.quote(draft.obstacles)

        val js = """
            (function() {
              var values = {
                activity: $activityLiteral,
                learning: $learningLiteral,
                obstacles: $obstaclesLiteral
              };
              var setter = Object.getOwnPropertyDescriptor(window.HTMLTextAreaElement.prototype, 'value').set;
              function applyValue(el, val) {
                if (!el || !val) return false;
                setter.call(el, val);
                el.dispatchEvent(new Event('input', { bubbles: true }));
                el.dispatchEvent(new Event('change', { bubbles: true }));
                return true;
              }
              function tryFill() {
                var areas = Array.prototype.slice.call(document.querySelectorAll('textarea'));
                if (areas.length < 3) return false;
                var filled = 0;
                var matchedAct = null, matchedLearn = null, matchedObs = null;
                areas.forEach(function(el) {
                  var ph = String(el.getAttribute('placeholder') || '').toLowerCase();
                  if (ph.indexOf('aktivitas') !== -1) matchedAct = el;
                  else if (ph.indexOf('pembelajaran') !== -1 || ph.indexOf('ilmu') !== -1) matchedLearn = el;
                  else if (ph.indexOf('kendala') !== -1 || ph.indexOf('hambatan') !== -1) matchedObs = el;
                });
                if (!matchedAct) matchedAct = areas[0];
                if (!matchedLearn) matchedLearn = areas[1];
                if (!matchedObs) matchedObs = areas[2];
                if (applyValue(matchedAct, values.activity)) filled++;
                if (applyValue(matchedLearn, values.learning)) filled++;
                if (applyValue(matchedObs, values.obstacles)) filled++;
                if (window.MagangHubBridge) window.MagangHubBridge.onDraftAutoFilled(filled);
                return true;
              }
              if (tryFill()) return;
              var attempts = 0;
              var timer = setInterval(function() {
                attempts++;
                if (tryFill() || attempts >= 25) {
                  clearInterval(timer);
                  if (attempts >= 25 && window.MagangHubBridge) {
                    window.MagangHubBridge.onDraftAutoFilled(0);
                  }
                }
              }, 450);
            })();
        """.trimIndent()

        targetView.evaluateJavascript(js, null)
    }

    private fun applyWebPayloadsOnMain() {
        CookieManager.getInstance().flush()
        val outcome = MagangHubSyncManager.applyCapturedWebPayloads(
            context = applicationContext,
            profileJson = lastProfileJson,
            homeJson = lastHomeJson
        )
        if (outcome != null) {
            runOnUiThread {
                updateSubtitleFromOutcome(outcome)
            }
        }
    }

    private fun triggerDebouncedNativeSync() {
        syncJob?.cancel()
        syncJob = lifecycleScope.launch {
            delay(1500L)
            CookieManager.getInstance().flush()
            when (val outcome = MagangHubSyncManager.syncNow(this@WebViewActivity)) {
                is SyncOutcome.Synced -> updateSubtitleFromOutcome(outcome)
                is SyncOutcome.SessionExpired -> {
                    // Only show login prompt if WebView JS bridge hasn't already synced the profile
                    if (lastProfileJson == null) {
                        statusSubtitle = "Silakan login ke SIAPkerja ID"
                    }
                }
                else -> Unit
            }
        }
    }

    private fun updateSubtitleFromOutcome(outcome: SyncOutcome.Synced) {
        val badge = when (outcome.status) {
            TrackingStatus.ATTENDED -> "Sudah Absen ✓"
            TrackingStatus.HOLIDAY_OR_OFF -> "Hari Libur"
            else -> "Belum Absen"
        }
        statusSubtitle = "Terhubung: ${outcome.displayName} · $badge"
    }

    private fun finishWithSync() {
        CookieManager.getInstance().flush()
        if (lastProfileJson != null && lastHomeJson != null) {
            MagangHubSyncManager.applyCapturedWebPayloads(
                context = applicationContext,
                profileJson = lastProfileJson,
                homeJson = lastHomeJson
            )
        }
        if (MagangHubApiClient.hasSessionData(this)) {
            MagangHubSyncManager.enqueueImmediateSync(this)
        }
        finish()
    }

    override fun onDestroy() {
        webViewRef?.destroy()
        webViewRef = null
        super.onDestroy()
    }

    companion object {
        private const val EXTRA_URL = "extra_url"
        private const val EXTRA_AUTO_FILL_DRAFT = "extra_auto_fill_draft"

        fun createIntent(
            context: Context,
            url: String = MagangHubConstants.DASHBOARD_URL,
            autoFillDraft: Boolean = false
        ): Intent {
            return Intent(context, WebViewActivity::class.java).apply {
                putExtra(EXTRA_URL, url)
                putExtra(EXTRA_AUTO_FILL_DRAFT, autoFillDraft)
            }
        }

        fun createTodayReportUrl(date: LocalDate = LocalDate.now()): String {
            return "${MagangHubConstants.ORIGIN_URL}/dashboard/riwayat?date=$date&view=edit"
        }

        // Captures Authorization headers + JSON responses from MagangHub's own fetch/XHR calls
        private val JS_NETWORK_HOOK = """
            (function() {
              if (window.__mhBridgeHooked) return;
              window.__mhBridgeHooked = true;
              var bridge = window.MagangHubBridge;
              if (!bridge) return;

              function reportToken(val) {
                if (typeof val === 'string' && val.length > 20) {
                  window.__mhCapturedAuth = val;
                  try { bridge.onAuthToken(val); } catch (e) {}
                }
              }

              function inspectHeaders(headers) {
                if (!headers) return;
                try {
                  if (typeof headers.forEach === 'function') {
                    headers.forEach(function(v, k) {
                      if (String(k).toLowerCase() === 'authorization') reportToken(v);
                    });
                  } else if (Array.isArray(headers)) {
                    headers.forEach(function(pair) {
                      if (pair && String(pair[0]).toLowerCase() === 'authorization') reportToken(pair[1]);
                    });
                  } else if (typeof headers === 'object') {
                    Object.keys(headers).forEach(function(k) {
                      if (String(k).toLowerCase() === 'authorization') reportToken(headers[k]);
                    });
                  }
                } catch (e) {}
              }

              function handleApiBody(url, text) {
                if (!url || !text) return;
                try {
                  if (url.indexOf('/api/v1/users/me/home') !== -1) {
                    bridge.onHomeJson(text);
                  } else if (url.indexOf('/api/v1/users/me') !== -1 && url.indexOf('/announcements') === -1) {
                    bridge.onProfileJson(text);
                  } else if (url.indexOf('/api/v1/auth/refresh') !== -1) {
                    var parsed = JSON.parse(text);
                    var tok = (parsed && parsed.data && (parsed.data.access_token || parsed.data.token))
                      || (parsed && (parsed.access_token || parsed.token));
                    if (tok) reportToken(tok);
                  }
                } catch (e) {}
              }

              var origFetch = window.fetch;
              if (typeof origFetch === 'function') {
                window.fetch = function(input, init) {
                  var reqUrl = typeof input === 'string' ? input : (input && input.url ? input.url : '');
                  if (init && init.headers) inspectHeaders(init.headers);
                  if (input && input.headers) inspectHeaders(input.headers);
                  return origFetch.apply(this, arguments).then(function(res) {
                    try {
                      if (res && res.ok && reqUrl.indexOf('monev-api.maganghub.kemnaker.go.id') !== -1) {
                        res.clone().text().then(function(t) { handleApiBody(reqUrl, t); }).catch(function(){});
                      }
                    } catch (e) {}
                    return res;
                  });
                };
              }

              var origOpen = XMLHttpRequest.prototype.open;
              var origSetHeader = XMLHttpRequest.prototype.setRequestHeader;
              var origSend = XMLHttpRequest.prototype.send;
              XMLHttpRequest.prototype.open = function(method, url) {
                this.__mhUrl = url;
                return origOpen.apply(this, arguments);
              };
              XMLHttpRequest.prototype.setRequestHeader = function(name, value) {
                if (String(name).toLowerCase() === 'authorization') reportToken(value);
                return origSetHeader.apply(this, arguments);
              };
              XMLHttpRequest.prototype.send = function() {
                this.addEventListener('load', function() {
                  if (this.status >= 200 && this.status < 300 && this.__mhUrl &&
                      String(this.__mhUrl).indexOf('monev-api.maganghub.kemnaker.go.id') !== -1) {
                    handleApiBody(String(this.__mhUrl), this.responseText);
                  }
                });
                return origSend.apply(this, arguments);
              };
            })();
        """.trimIndent()

        // Actively scans storage for any JWT token and calls /users/me & /users/me/home from WebView
        private val JS_ACTIVE_SYNC = """
            (function() {
              var bridge = window.MagangHubBridge;
              if (!bridge) return;

              var jwtRegex = /eyJ[A-Za-z0-9_-]{10,}\.[A-Za-z0-9_-]{10,}\.[A-Za-z0-9_-]{10,}/;
              function scanStorage(storage) {
                if (!storage) return null;
                try {
                  for (var i = 0; i < storage.length; i++) {
                    var key = storage.key(i);
                    var val = storage.getItem(key);
                    if (!val) continue;
                    var match = String(val).match(jwtRegex);
                    if (match && match[0]) return match[0];
                  }
                } catch (e) {}
                return null;
              }

              var foundToken = window.__mhCapturedAuth || scanStorage(window.localStorage) || scanStorage(window.sessionStorage);
              if (foundToken) {
                try { bridge.onAuthToken(foundToken); } catch (e) {}
              }

              function buildHeaders(tok) {
                var h = { 'Accept': 'application/json' };
                if (tok) {
                  h['Authorization'] = tok.indexOf('Bearer ') === 0 ? tok : ('Bearer ' + tok);
                }
                return h;
              }

              function fetchBoth(tok) {
                var opts = { method: 'GET', credentials: 'include', headers: buildHeaders(tok) };
                fetch('https://monev-api.maganghub.kemnaker.go.id/api/v1/users/me', opts)
                  .then(function(r) { return r.ok ? r.text() : null; })
                  .then(function(t) { if (t) bridge.onProfileJson(t); })
                  .catch(function(){});
                fetch('https://monev-api.maganghub.kemnaker.go.id/api/v1/users/me/home', opts)
                  .then(function(r) { return r.ok ? r.text() : null; })
                  .then(function(t) { if (t) bridge.onHomeJson(t); })
                  .catch(function(){});
              }

              fetchBoth(foundToken);
            })();
        """.trimIndent()
    }
}
