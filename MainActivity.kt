package com.auraos.dex

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.UiModeManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import android.os.Message
import android.view.View
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    companion object {
        private const val AURA_URL = "https://dsgillboy200.github.io/index.html"
        private const val PREFS_NAME = "auraos_dex_prefs"
        private const val KEY_DESKTOP_UA = "desktop_ua_enabled"
        private const val DESKTOP_USER_AGENT =
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    }

    private lateinit var mainWebView: WebView
    private lateinit var overlayContainer: LinearLayout
    private lateinit var overlayWebView: WebView
    private lateinit var tvOverlayTitle: TextView
    private lateinit var overlayProgress: ProgressBar
    private lateinit var btnOverlayBack: ImageButton
    private lateinit var btnOverlayForward: ImageButton
    private lateinit var btnOverlayReload: ImageButton
    private lateinit var btnOverlayToggleUA: ImageButton
    private lateinit var btnOverlayExternal: ImageButton
    private lateinit var btnOverlayClose: ImageButton

    private var defaultMobileUA: String = ""
    private var isDesktopUA: Boolean = false
    private var currentOverlayUrl: String = ""

    private var filePathCallback: ValueCallback<Array<Uri>>? = null
    private var pendingPermissionRequest: PermissionRequest? = null
    private var pendingGeoOrigin: String? = null
    private var pendingGeoCallback: GeolocationPermissions.Callback? = null

    private val fileChooserLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val callback = filePathCallback ?: return@registerForActivityResult
        filePathCallback = null
        if (result.resultCode == Activity.RESULT_OK) {
            val data = result.data
            val clipData = data?.clipData
            val results: Array<Uri>? = when {
                clipData != null && clipData.itemCount > 0 ->
                    Array(clipData.itemCount) { idx -> clipData.getItemAt(idx).uri }
                data?.data != null -> arrayOf(data.data!!)
                else -> WebChromeClient.FileChooserParams.parseResult(result.resultCode, data)
            }
            callback.onReceiveValue(results)
        } else {
            callback.onReceiveValue(null)
        }
    }

    private val runtimePermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val webReq = pendingPermissionRequest
        if (webReq != null) {
            pendingPermissionRequest = null
            val grantedResources = webReq.resources.filter { res ->
                when (res) {
                    PermissionRequest.RESOURCE_VIDEO_CAPTURE ->
                        grants[Manifest.permission.CAMERA] == true
                    PermissionRequest.RESOURCE_AUDIO_CAPTURE ->
                        grants[Manifest.permission.RECORD_AUDIO] == true
                    else -> true
                }
            }.toTypedArray()

            if (grantedResources.isNotEmpty()) {
                webReq.grant(grantedResources)
            } else {
                webReq.deny()
            }
        }

        val geoCb = pendingGeoCallback
        val geoOrigin = pendingGeoOrigin
        if (geoCb != null && geoOrigin != null) {
            pendingGeoCallback = null
            pendingGeoOrigin = null
            val locationGranted =
                grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                    grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
            geoCb.invoke(geoOrigin, locationGranted, false)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        mainWebView = findViewById(R.id.mainWebView)
        overlayContainer = findViewById(R.id.overlayContainer)
        overlayWebView = findViewById(R.id.overlayWebView)
        tvOverlayTitle = findViewById(R.id.tvOverlayTitle)
        overlayProgress = findViewById(R.id.overlayProgress)
        btnOverlayBack = findViewById(R.id.btnOverlayBack)
        btnOverlayForward = findViewById(R.id.btnOverlayForward)
        btnOverlayReload = findViewById(R.id.btnOverlayReload)
        btnOverlayToggleUA = findViewById(R.id.btnOverlayToggleUA)
        btnOverlayExternal = findViewById(R.id.btnOverlayExternal)
        btnOverlayClose = findViewById(R.id.btnOverlayClose)

        defaultMobileUA = WebSettings.getDefaultUserAgent(this)
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        isDesktopUA = prefs.getBoolean(KEY_DESKTOP_UA, isDexModeInternal())

        setupCookies()
        setupMainWebView()
        setupOverlayWebView()
        setupOverlayControls()
        setupBackHandler()
        updateUAButtonTint()

        if (savedInstanceState == null) {
            mainWebView.loadUrl(AURA_URL)
        } else {
            mainWebView.restoreState(savedInstanceState)
        }
    }

    private fun setupCookies() {
        val cookieManager = CookieManager.getInstance()
        cookieManager.setAcceptCookie(true)
        cookieManager.setAcceptThirdPartyCookies(mainWebView, true)
        cookieManager.setAcceptThirdPartyCookies(overlayWebView, true)
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun applyCommonWebSettings(webView: WebView, desktopMode: Boolean) {
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            @Suppress("DEPRECATION")
            databaseEnabled = true
            javaScriptCanOpenWindowsAutomatically = true
            setSupportMultipleWindows(true)
            loadsImagesAutomatically = true
            mediaPlaybackRequiresUserGesture = false
            allowFileAccess = false
            allowContentAccess = true
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            useWideViewPort = true
            loadWithOverviewMode = true
            builtInZoomControls = true
            displayZoomControls = false
            setSupportZoom(true)
            setGeolocationEnabled(true)
            cacheMode = WebSettings.LOAD_DEFAULT
            userAgentString = if (desktopMode) DESKTOP_USER_AGENT else defaultMobileUA
        }
    }

    private fun setupMainWebView() {
        applyCommonWebSettings(mainWebView, isDesktopUA)
        mainWebView.addJavascriptInterface(AuraNativeBridge(), "AuraNative")

        mainWebView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?
            ): Boolean {
                val uri = request?.url ?: return false
                val scheme = uri.scheme?.lowercase() ?: return false

                if (scheme == "https" || scheme == "http") {
                    val host = uri.host?.lowercase() ?: ""
                    val isAuraHost = host == "dsgillboy200.github.io"
                    // Keep AuraOS inside main WebView; route other HTTPS URLs to overlay
                    return if (!isAuraHost && request.isForMainFrame) {
                        if (scheme == "https") {
                            openInAppOverlay(uri.toString(), host.ifEmpty { "In-App Browser" })
                            true
                        } else {
                            handleExternalIntent(uri)
                            true
                        }
                    } else {
                        false
                    }
                }

                handleExternalIntent(uri)
                return true
            }
        }

        mainWebView.webChromeClient = createSharedChromeClient(isOverlay = false)
    }

    private fun setupOverlayWebView() {
        applyCommonWebSettings(overlayWebView, isDesktopUA)

        overlayWebView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?
            ): Boolean {
                val uri = request?.url ?: return false
                val scheme = uri.scheme?.lowercase() ?: return false

                if (scheme == "https") {
                    currentOverlayUrl = uri.toString()
                    updateNavButtonStates()
                    return false
                }

                if (scheme == "http") {
                    // Enforce HTTPS-only inside WebView; hand off plain HTTP to external browser if needed
                    handleExternalIntent(uri)
                    return true
                }

                handleExternalIntent(uri)
                return true
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                if (!url.isNullOrBlank()) {
                    currentOverlayUrl = url
                }
                val pageTitle = view?.title
                if (!pageTitle.isNullOrBlank() && pageTitle != "about:blank") {
                    tvOverlayTitle.text = pageTitle
                }
                updateNavButtonStates()
            }
        }

        overlayWebView.webChromeClient = createSharedChromeClient(isOverlay = true)
    }

    private fun createSharedChromeClient(isOverlay: Boolean): WebChromeClient {
        return object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                if (isOverlay) {
                    if (newProgress in 1..99) {
                        overlayProgress.visibility = View.VISIBLE
                        overlayProgress.progress = newProgress
                    } else {
                        overlayProgress.visibility = View.GONE
                    }
                }
            }

            override fun onReceivedTitle(view: WebView?, title: String?) {
                if (isOverlay && !title.isNullOrBlank() && title != "about:blank") {
                    tvOverlayTitle.text = title
                }
            }

            override fun onShowFileChooser(
                webView: WebView?,
                filePathCallback: ValueCallback<Array<Uri>>?,
                fileChooserParams: FileChooserParams?
            ): Boolean {
                this@MainActivity.filePathCallback?.onReceiveValue(null)
                this@MainActivity.filePathCallback = filePathCallback
                return try {
                    val intent = fileChooserParams?.createIntent()
                        ?: Intent(Intent.ACTION_GET_CONTENT).apply {
                            addCategory(Intent.CATEGORY_OPENABLE)
                            type = "*/*"
                        }
                    fileChooserLauncher.launch(intent)
                    true
                } catch (e: Exception) {
                    this@MainActivity.filePathCallback?.onReceiveValue(null)
                    this@MainActivity.filePathCallback = null
                    Toast.makeText(
                        this@MainActivity,
                        "Could not open file picker",
                        Toast.LENGTH_SHORT
                    ).show()
                    false
                }
            }

            override fun onPermissionRequest(request: PermissionRequest?) {
                val req = request ?: return
                runOnUiThread {
                    val neededAndroidPerms = mutableListOf<String>()
                    for (res in req.resources) {
                        when (res) {
                            PermissionRequest.RESOURCE_VIDEO_CAPTURE -> {
                                if (ContextCompat.checkSelfPermission(
                                        this@MainActivity,
                                        Manifest.permission.CAMERA
                                    ) != PackageManager.PERMISSION_GRANTED
                                ) {
                                    neededAndroidPerms.add(Manifest.permission.CAMERA)
                                }
                            }
                            PermissionRequest.RESOURCE_AUDIO_CAPTURE -> {
                                if (ContextCompat.checkSelfPermission(
                                        this@MainActivity,
                                        Manifest.permission.RECORD_AUDIO
                                    ) != PackageManager.PERMISSION_GRANTED
                                ) {
                                    neededAndroidPerms.add(Manifest.permission.RECORD_AUDIO)
                                }
                            }
                        }
                    }

                    if (neededAndroidPerms.isEmpty()) {
                        req.grant(req.resources)
                    } else {
                        pendingPermissionRequest?.deny()
                        pendingPermissionRequest = req
                        runtimePermissionLauncher.launch(neededAndroidPerms.toTypedArray())
                    }
                }
            }

            override fun onGeolocationPermissionsShowPrompt(
                origin: String?,
                callback: GeolocationPermissions.Callback?
            ) {
                val safeOrigin = origin ?: return
                val cb = callback ?: return
                // Location permission is intentionally not requested by default to keep APK minimal;
                // deny gracefully if not declared/granted.
                cb.invoke(safeOrigin, false, false)
            }

            override fun onCreateWindow(
                view: WebView?,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: Message?
            ): Boolean {
                val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                val tempWebView = WebView(this@MainActivity).apply {
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(
                            v: WebView?,
                            req: WebResourceRequest?
                        ): Boolean {
                            val targetUri = req?.url ?: return false
                            val scheme = targetUri.scheme?.lowercase() ?: return false
                            if (scheme == "https") {
                                openInAppOverlay(
                                    targetUri.toString(),
                                    targetUri.host ?: getString(R.string.overlay_default_title)
                                )
                            } else {
                                handleExternalIntent(targetUri)
                            }
                            v?.destroy()
                            return true
                        }
                    }
                }
                transport.webView = tempWebView
                resultMsg.sendToTarget()
                return true
            }
        }
    }

    private fun setupOverlayControls() {
        btnOverlayBack.setOnClickListener {
            if (overlayWebView.canGoBack()) {
                overlayWebView.goBack()
            }
        }
        btnOverlayForward.setOnClickListener {
            if (overlayWebView.canGoForward()) {
                overlayWebView.goForward()
            }
        }
        btnOverlayReload.setOnClickListener {
            overlayWebView.reload()
        }
        btnOverlayToggleUA.setOnClickListener {
            val enabled = toggleDesktopUAInternal()
            val label = if (enabled) "Desktop UA ON" else "Mobile UA ON"
            Toast.makeText(this, label, Toast.LENGTH_SHORT).show()
        }
        btnOverlayExternal.setOnClickListener {
            val urlToOpen = overlayWebView.url ?: currentOverlayUrl
            if (urlToOpen.isNotBlank()) {
                handleExternalIntent(Uri.parse(urlToOpen))
            }
        }
        btnOverlayClose.setOnClickListener {
            closeOverlayInternal()
        }
    }

    private fun setupBackHandler() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    overlayContainer.visibility == View.VISIBLE && overlayWebView.canGoBack() ->
                        overlayWebView.goBack()
                    overlayContainer.visibility == View.VISIBLE ->
                        closeOverlayInternal()
                    mainWebView.canGoBack() ->
                        mainWebView.goBack()
                    else -> {
                        isEnabled = false
                        onBackPressedDispatcher.onBackPressed()
                    }
                }
            }
        })
    }

    private fun isValidHttpsUrl(rawUrl: String?): Boolean {
        if (rawUrl.isNullOrBlank()) return false
        val trimmed = rawUrl.trim()
        val uri = try {
            Uri.parse(trimmed)
        } catch (_: Exception) {
            return false
        }
        val scheme = uri.scheme?.lowercase() ?: return false
        val host = uri.host ?: return false
        return scheme == "https" && host.isNotBlank()
    }

    private fun openInAppOverlay(url: String, title: String) {
        if (!isValidHttpsUrl(url)) {
            Toast.makeText(
                this,
                "Blocked unsafe URL (HTTPS only)",
                Toast.LENGTH_SHORT
            ).show()
            return
        }
        runOnUiThread {
            currentOverlayUrl = url.trim()
            tvOverlayTitle.text = title.ifBlank { getString(R.string.overlay_default_title) }
            overlayContainer.visibility = View.VISIBLE
            overlayWebView.loadUrl(currentOverlayUrl)
            updateNavButtonStates()
        }
    }

    private fun closeOverlayInternal() {
        runOnUiThread {
            overlayProgress.visibility = View.GONE
            overlayContainer.visibility = View.GONE
            overlayWebView.stopLoading()
            overlayWebView.loadUrl("about:blank")
            overlayWebView.clearHistory()
            currentOverlayUrl = ""
            CookieManager.getInstance().flush()
        }
    }

    private fun toggleDesktopUAInternal(): Boolean {
        isDesktopUA = !isDesktopUA
        getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_DESKTOP_UA, isDesktopUA)
            .apply()

        val ua = if (isDesktopUA) DESKTOP_USER_AGENT else defaultMobileUA
        mainWebView.settings.userAgentString = ua
        overlayWebView.settings.userAgentString = ua
        updateUAButtonTint()

        if (overlayContainer.visibility == View.VISIBLE) {
            overlayWebView.reload()
        } else {
            mainWebView.reload()
        }
        return isDesktopUA
    }

    private fun updateUAButtonTint() {
        val colorRes = if (isDesktopUA) R.color.aura_accent_active else R.color.aura_text_secondary
        btnOverlayToggleUA.setColorFilter(ContextCompat.getColor(this, colorRes))
    }

    private fun updateNavButtonStates() {
        val canBack = overlayWebView.canGoBack()
        val canFwd = overlayWebView.canGoForward()
        btnOverlayBack.alpha = if (canBack) 1.0f else 0.35f
        btnOverlayForward.alpha = if (canFwd) 1.0f else 0.35f
        btnOverlayBack.isEnabled = canBack
        btnOverlayForward.isEnabled = canFwd
    }

    private fun isDexModeInternal(): Boolean {
        val config: Configuration = resources.configuration
        // Check Samsung DeX mode flag safely via reflection (works across Samsung & non-Samsung devices)
        try {
            val enabledField = config.javaClass.getField("SEM_DESKTOP_MODE_ENABLED")
            val enabledValue = enabledField.getInt(config)
            val modeField = config.javaClass.getField("semDesktopModeEnabled")
            if (modeField.getInt(config) == enabledValue) {
                return true
            }
        } catch (_: Exception) {
            // Non-Samsung device or older SDK
        }
        val uiModeManager = getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
        return uiModeManager?.currentModeType == Configuration.UI_MODE_TYPE_DESK
    }

    private fun handleExternalIntent(uri: Uri) {
        val scheme = uri.scheme?.lowercase() ?: return
        if (scheme == "javascript" || scheme == "file" || scheme == "data" || scheme == "content") {
            return
        }
        try {
            val intent = if (scheme == "intent") {
                Intent.parseUri(uri.toString(), Intent.URI_INTENT_SCHEME)
            } else {
                Intent(Intent.ACTION_VIEW, uri)
            }
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(this, "No app found to open link", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        mainWebView.saveState(outState)
    }

    override fun onPause() {
        super.onPause()
        CookieManager.getInstance().flush()
    }

    override fun onDestroy() {
        CookieManager.getInstance().flush()
        overlayWebView.destroy()
        mainWebView.destroy()
        super.onDestroy()
    }

    /**
     * Exposed to AuraOS JavaScript as `window.AuraNative`.
     */
    inner class AuraNativeBridge {
        @JavascriptInterface
        fun openInApp(url: String, title: String) {
            openInAppOverlay(url, title)
        }

        @JavascriptInterface
        fun closeOverlay() {
            closeOverlayInternal()
        }

        @JavascriptInterface
        fun isDexMode(): Boolean {
            return isDexModeInternal()
        }

        @JavascriptInterface
        fun toggleDesktopUA(): Boolean {
            val targetState = !isDesktopUA
            runOnUiThread {
                if (isDesktopUA != targetState) {
                    toggleDesktopUAInternal()
                }
            }
            return targetState
        }

        @JavascriptInterface
        fun isDesktopUA(): Boolean {
            return isDesktopUA
        }
    }
}
