package mx.edu.uaa.wellnet

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.webkit.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.browser.customtabs.CustomTabColorSchemeParams
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import mx.edu.uaa.wellnet.databinding.ActivityMainBinding
import androidx.browser.customtabs.CustomTabsIntent

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private var isWebViewReady = false

    companion object {
        private const val BASE_URL = "https://carlos-vm.tail15f0b5.ts.net/dashboard"
        private const val DOMAIN = "carlos-vm.tail15f0b5.ts.net"
        private const val DEBUG = true // Cambiar a false en producción
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()

        splashScreen.setKeepOnScreenCondition { !isWebViewReady }

        super.onCreate(savedInstanceState)

        // View Binding
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupWebView()
        setupSwipeRefresh()

        handleOAuthCallback(intent)

        // Cargar URL
        binding.webView.loadUrl(BASE_URL)
    }

    // ✅ Agregar esta función
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleOAuthCallback(intent)
    }

    private fun handleOAuthCallback(intent: Intent?) {
        intent?.data?.let { uri ->
            // Si viene de Google OAuth callback
            if (uri.path?.contains("/auth/google/callback") == true) {
                // Cargar la URL en el WebView
                binding.webView.loadUrl(uri.toString())
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun setupWebView() {
        binding.webView.apply {
            settings.apply {
                // JavaScript
                javaScriptEnabled = true
                javaScriptCanOpenWindowsAutomatically = true

                // Storage
                domStorageEnabled = true
                databaseEnabled = true

                // Cache
                cacheMode = WebSettings.LOAD_DEFAULT
                // setAppCacheEnabled fue removido en API 33+

                // Zoom
                setSupportZoom(true)
                builtInZoomControls = true
                displayZoomControls = false

                // Media
                mediaPlaybackRequiresUserGesture = false
                allowFileAccess = true
                allowContentAccess = true

                // Mixed content (HTTP + HTTPS)
                mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW

                // User Agent
                userAgentString = "$userAgentString WellNetApp/1.0"

                // Otros
                loadWithOverviewMode = true
                useWideViewPort = true
                setSupportMultipleWindows(false)
            }

            // WebViewClient
            webViewClient = object : WebViewClient() {
                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                    super.onPageStarted(view, url, favicon)
                    binding.progressBar.visibility = View.VISIBLE
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    binding.progressBar.visibility = View.GONE
                    binding.swipeRefresh.isRefreshing = false
                    isWebViewReady = true
                }

                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: WebResourceRequest?
                ): Boolean {
                    val url = request?.url.toString()

                    // ✅ Si es Google OAuth, abrir en Chrome Custom Tabs
                    if (url.contains("accounts.google.com") ||
                        url.contains("oauth2") ||
                        url.contains("auth/google")) {
                        openInCustomTab(url)
                        return true
                    }

                    // Permitir navegación dentro del dominio de WellNet
                    if (url.contains(DOMAIN)) {
                        return false
                    }

                    // URLs externas abrir en navegador
                    Intent(Intent.ACTION_VIEW, Uri.parse(url)).also {
                        startActivity(it)
                    }
                    return true
                }

                override fun onReceivedError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    error: WebResourceError?
                ) {
                    super.onReceivedError(view, request, error)

                    if (request?.isForMainFrame == true) {
                        showErrorDialog(
                            "Error de conexión",
                            "No se pudo cargar la página. Verifica tu conexión a internet."
                        )
                    }
                }

                @SuppressLint("WebViewClientOnReceivedSslError")
                override fun onReceivedSslError(
                    view: WebView,
                    handler: SslErrorHandler,
                    error: SslError
                ) {
                    // ⚠️ SOLO PARA DESARROLLO - En producción usar handler.cancel()
                    if (DEBUG) {
                        handler.proceed()
                    } else {
                        handler.cancel()
                    }
                }
            }

            // WebChromeClient
            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    super.onProgressChanged(view, newProgress)
                    binding.progressBar.progress = newProgress
                }

                override fun onPermissionRequest(request: PermissionRequest?) {
                    request?.grant(request.resources)
                }

                override fun onJsAlert(
                    view: WebView?,
                    url: String?,
                    message: String?,
                    result: JsResult?
                ): Boolean {
                    AlertDialog.Builder(this@MainActivity)
                        .setMessage(message)
                        .setPositiveButton("OK") { _, _ -> result?.confirm() }
                        .setCancelable(false)
                        .create()
                        .show()
                    return true
                }

                override fun onJsConfirm(
                    view: WebView?,
                    url: String?,
                    message: String?,
                    result: JsResult?
                ): Boolean {
                    AlertDialog.Builder(this@MainActivity)
                        .setMessage(message)
                        .setPositiveButton("OK") { _, _ -> result?.confirm() }
                        .setNegativeButton("Cancelar") { _, _ -> result?.cancel() }
                        .create()
                        .show()
                    return true
                }
            }

            // Debugging (solo en debug builds)
            if (DEBUG) {
                WebView.setWebContentsDebuggingEnabled(true)
            }
        }
    }

    private fun setupSwipeRefresh() {
        binding.swipeRefresh.apply {
            setColorSchemeResources(
                R.color.primary,
                R.color.secondary,
                R.color.accent
            )
            setOnRefreshListener {
                binding.webView.reload()
            }
        }
    }

    /**
     * Abre URL en Chrome Custom Tab (para OAuth y links externos)
     */
    private fun openInCustomTab(url: String) {
        try {
            // Configuración de colores
            val colorScheme = CustomTabColorSchemeParams.Builder()
                .setToolbarColor(getColor(R.color.primary))
                .setSecondaryToolbarColor(getColor(R.color.primary_dark))
                .build()

            // Builder del Custom Tab
            val customTabsIntent = CustomTabsIntent.Builder()
                .setDefaultColorSchemeParams(colorScheme)
                .setShowTitle(true)
                .setShareState(CustomTabsIntent.SHARE_STATE_ON)
                .setStartAnimations(this, android.R.anim.slide_in_left, android.R.anim.slide_out_right)
                .setExitAnimations(this, android.R.anim.slide_in_left, android.R.anim.slide_out_right)
                .build()

            // Abrir URL
            customTabsIntent.launchUrl(this, Uri.parse(url))

        } catch (e: Exception) {
            // Fallback: navegador del sistema
            try {
                Intent(Intent.ACTION_VIEW, Uri.parse(url)).also {
                    startActivity(it)
                }
            } catch (ex: Exception) {
                AlertDialog.Builder(this)
                    .setTitle("Error")
                    .setMessage("No se pudo abrir el enlace")
                    .setPositiveButton("OK", null)
                    .show()
            }
        }
    }

    private fun showErrorDialog(title: String, message: String) {
        AlertDialog.Builder(this)
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton("Reintentar") { _, _ ->
                binding.webView.reload()
            }
            .setNegativeButton("Salir") { _, _ ->
                finish()
            }
            .setCancelable(false)
            .create()
            .show()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BACK && binding.webView.canGoBack()) {
            binding.webView.goBack()
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        binding.webView.saveState(outState)
    }

    override fun onRestoreInstanceState(savedInstanceState: Bundle) {
        super.onRestoreInstanceState(savedInstanceState)
        binding.webView.restoreState(savedInstanceState)
    }

    override fun onResume() {
        super.onResume()
        binding.webView.onResume()
    }

    override fun onPause() {
        super.onPause()
        binding.webView.onPause()
    }

    override fun onDestroy() {
        binding.webView.destroy()
        super.onDestroy()
    }
}