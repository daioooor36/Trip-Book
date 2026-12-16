package io.github.daioooor36.tripbook

import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.ViewGroup
import android.widget.FrameLayout
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

class WebLedgerActivity : ComponentActivity() {
    private lateinit var ledger: WebView
    private var fileResult: ValueCallback<Array<Uri>>? = null
    private var csvBody: String? = null

    private val googleSignIn = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val token = runCatching {
            GoogleSignIn.getSignedInAccountFromIntent(result.data)
                .getResult(ApiException::class.java).idToken
                ?: error("Google 계정 토큰을 받지 못했어요.")
        }
        val payload = JSONObject().apply {
            token.onSuccess { put("token", it) }.onFailure { put("error", "Google 로그인을 완료하지 못했어요. 앱의 SHA 인증서 설정을 확인해 주세요.") }
        }
        if (::ledger.isInitialized) ledger.evaluateJavascript("window.TripBookGoogleSignInResult?.($payload)", null)
    }

    private val chooseFiles = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        fileResult?.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(result.resultCode, result.data))
        fileResult = null
    }

    private val saveCsv = registerForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        val body = csvBody
        csvBody = null
        if (uri == null || body == null) return@registerForActivityResult
        lifecycleScope.launch {
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    checkNotNull(contentResolver.openOutputStream(uri)).use { it.write(body.encodeToByteArray()) }
                }.isSuccess
            }
            Toast.makeText(this@WebLedgerActivity, if (saved) "CSV를 저장했어요." else "CSV를 저장하지 못했어요.", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val home = Uri.parse(BuildConfig.TRIPBOOK_WEB_URL)
        if (home.scheme != "https" || home.host.isNullOrEmpty()) {
            finish()
            return
        }

        ledger = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    val url = request.url
                    if (url.scheme == "https" && url.host == home.host &&
                        (url.port == -1 || url.port == 443) && url.userInfo == null) return false
                    if (request.isForMainFrame && request.hasGesture() && url.scheme == "https") {
                        runCatching { startActivity(Intent(Intent.ACTION_VIEW, url)) }
                    }
                    return true
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onShowFileChooser(
                    webView: WebView, callback: ValueCallback<Array<Uri>>, params: FileChooserParams,
                ): Boolean {
                    fileResult?.onReceiveValue(null)
                    fileResult = callback
                    val image = params.acceptTypes.any { it.startsWith("image/") }
                    val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                        .setType(if (image) "image/*" else "*/*")
                    if (!image) intent.putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("text/csv", "text/comma-separated-values", "application/vnd.ms-excel", "application/octet-stream", "text/plain"))
                        .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, params.mode == FileChooserParams.MODE_OPEN_MULTIPLE)
                    runCatching { chooseFiles.launch(intent) }.onFailure {
                        fileResult?.onReceiveValue(null)
                        fileResult = null
                    }
                    return true
                }
            }
        }
        if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
            WebViewCompat.addWebMessageListener(ledger, "TripBookExport", setOf("https://${home.host}")) {
                _, message, _, isMainFrame, _ ->
                if (!isMainFrame || csvBody != null) return@addWebMessageListener
                val text = message.data ?: return@addWebMessageListener
                if (text.length > 8 * 1024 * 1024) return@addWebMessageListener
                val export = runCatching { JSONObject(text) }.getOrNull() ?: return@addWebMessageListener
                val name = export.optString("name").replace(Regex("[/\\\\]"), "_").take(180)
                val content = export.optString("csv")
                if (!name.endsWith(".csv") || !content.startsWith("\uFEFF\"일차\",\"항목명\"")) return@addWebMessageListener
                csvBody = content
                saveCsv.launch(name)
            }
            WebViewCompat.addWebMessageListener(ledger, "TripBookOpenNative", setOf("https://${home.host}")) {
                _, message, _, isMainFrame, _ ->
                if (isMainFrame && message.data == "open") runOnUiThread { finish() }
            }
            WebViewCompat.addWebMessageListener(ledger, "TripBookGoogleSignIn", setOf("https://${home.host}")) {
                _, message, _, isMainFrame, _ ->
                if (!isMainFrame || message.data != "start") return@addWebMessageListener
                runOnUiThread {
                    val resource = resources.getIdentifier("default_web_client_id", "string", packageName)
                    val clientId = if (resource != 0) getString(resource) else ""
                    if (clientId.isEmpty()) {
                        ledger.evaluateJavascript(
                            "window.TripBookGoogleSignInResult?.({error:'APK에 Firebase Google 로그인 설정이 없어요.'})", null,
                        )
                    } else {
                        val options = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
                            .requestEmail().requestIdToken(clientId).build()
                        googleSignIn.launch(GoogleSignIn.getClient(this, options).signInIntent)
                    }
                }
            }
        }
        // WebView의 padding은 웹 콘텐츠가 상태바 뒤에 그려지는 것을 막지 못한다.
        // 루트의 실제 레이아웃 영역을 시스템 바와 컷아웃 안쪽으로 제한한다.
        val root = FrameLayout(this).apply {
            setBackgroundColor(Color.rgb(242, 244, 246))
            addView(ledger, FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            ))
        }
        setContentView(root)
        WindowCompat.getInsetsController(window, root).isAppearanceLightStatusBars = true
        WindowCompat.getInsetsController(window, root).isAppearanceLightNavigationBars = true
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val safe = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            val keyboard = insets.getInsets(WindowInsetsCompat.Type.ime())
            view.setPadding(safe.left, safe.top, safe.right, maxOf(safe.bottom, keyboard.bottom))
            insets
        }
        ViewCompat.requestApplyInsets(root)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                ledger.evaluateJavascript("window.TripBookHandleBack?.() === true") { handled ->
                    if (handled != "true") finishAffinity()
                }
            }
        })
        if (savedInstanceState == null || ledger.restoreState(savedInstanceState) == null) ledger.loadUrl(home.toString())
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        if (::ledger.isInitialized) ledger.saveState(outState)
    }

    override fun onDestroy() {
        fileResult?.onReceiveValue(null)
        if (::ledger.isInitialized) {
            (ledger.parent as? ViewGroup)?.removeView(ledger)
            ledger.destroy()
        }
        super.onDestroy()
    }
}
