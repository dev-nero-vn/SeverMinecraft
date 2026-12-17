package vn.langxeko.servermanager

import android.annotation.SuppressLint
import android.app.Activity
import android.os.Bundle
import android.view.inputmethod.EditorInfo
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.Toast

class MainActivity : Activity() {
    private lateinit var address: EditText
    private lateinit var dashboard: WebView

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        address = findViewById(R.id.serverUrl)
        dashboard = findViewById(R.id.dashboard)
        val connect = findViewById<Button>(R.id.connectButton)
        val prefs = getSharedPreferences("lang_xeko", MODE_PRIVATE)

        address.setText(prefs.getString("url", ""))
        dashboard.settings.javaScriptEnabled = true
        dashboard.settings.domStorageEnabled = true
        dashboard.settings.loadsImagesAutomatically = true
        dashboard.settings.allowFileAccess = false
        dashboard.settings.allowContentAccess = false
        dashboard.webChromeClient = WebChromeClient()
        dashboard.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val url = request?.url ?: return false
                return url.scheme != "http" && url.scheme != "https"
            }
        }

        connect.setOnClickListener { connectToHost(prefs) }
        address.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_GO || actionId == EditorInfo.IME_ACTION_DONE) {
                connectToHost(prefs)
                true
            } else false
        }

        val saved = address.text.toString().trim()
        if (saved.isNotEmpty()) dashboard.loadUrl(normalizeUrl(saved))
    }

    private fun connectToHost(prefs: android.content.SharedPreferences) {
        val raw = address.text.toString().trim()
        if (raw.isBlank()) {
            Toast.makeText(this, "Nhập IP và cổng trang quản trị.", Toast.LENGTH_SHORT).show()
            return
        }
        val url = normalizeUrl(raw)
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            Toast.makeText(this, "Địa chỉ không hợp lệ.", Toast.LENGTH_SHORT).show()
            return
        }
        prefs.edit().putString("url", url).apply()
        dashboard.loadUrl(url)
    }

    private fun normalizeUrl(raw: String): String {
        val base = if (raw.startsWith("http://") || raw.startsWith("https://")) raw else "http://$raw"
        return base.trimEnd('/')
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (::dashboard.isInitialized && dashboard.canGoBack()) dashboard.goBack()
        else super.onBackPressed()
    }
}
