package com.zemachat

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.ViewGroup
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import java.io.File
import java.io.FileOutputStream

class WaasEscrowActivity : Activity() {
    companion object {
        private const val BASE_URL = "https://waas-server.onrender.com"
        private const val REQ_FILE = 9101
        private const val REQ_CAM_PERM = 9102
    }

    private lateinit var webView: WebView
    private var fileCallback: ValueCallback<Array<Uri>>? = null
    private var pendingCaptureMode = false

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.BLACK
        window.navigationBarColor = Color.BLACK

        val root = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        webView = WebView(this).apply {
            setBackgroundColor(Color.BLACK)
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.databaseEnabled = true
            settings.allowFileAccess = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            settings.userAgentString = settings.userAgentString + " ZemaChatWaas/2.0"

            webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                view?.evaluateJavascript("""
                    (function(){
                      if (!navigator.share && window.AndroidShare) {
                        navigator.share = function(d) {
                          var t = (d && d.text) ? String(d.text) : '';
                          var u = (d && d.url) ? String(d.url) : '';
                          var msg = (t && u && t.indexOf(u) === -1) ? (t + ' ' + u) : (t || u || (d && d.title) || '');
                          window.AndroidShare.share(msg);
                          return Promise.resolve();
                        };
                      }
                    })();
                """.trimIndent(), null)
            }
                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                    val url = request?.url ?: return false
                    val scheme = url.scheme?.lowercase() ?: ""
                    val host = url.host?.lowercase() ?: ""
                    if ((scheme == "https" || scheme == "http") &&
                        (host == "waas-server.onrender.com" || host.endsWith(".chapa.co"))
                    ) {
                        return false
                    }
                    // Open Telegram (t.me), WhatsApp, tel:, or external links in their native apps
                    return try {
                        startActivity(Intent(Intent.ACTION_VIEW, url))
                        true
                    } catch (_: Exception) {
                        false
                    }
                }
            }

            webChromeClient = object : WebChromeClient() {
                override fun onShowFileChooser(
                    view: WebView?,
                    callback: ValueCallback<Array<Uri>>?,
                    params: FileChooserParams?
                ): Boolean {
                    fileCallback?.onReceiveValue(null)
                    fileCallback = callback
                    pendingCaptureMode = params?.isCaptureEnabled == true
                    if (pendingCaptureMode && !hasCameraPerm()) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                            requestPermissions(arrayOf(Manifest.permission.CAMERA), REQ_CAM_PERM)
                            return true
                        }
                    }
                    launchChooser(params)
                    return true
                }
            }
        }

        root.addView(webView)
        setContentView(root)
        ZemaInsetsHelper.applySystemBarPadding(this)

        val startUrl = intent?.getStringExtra("waas_url")?.takeIf { it.startsWith("https://") } ?: BASE_URL
        
        webView.addJavascriptInterface(object {
            @JavascriptInterface
            fun share(text: String) {
                runOnUiThread {
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, text)
                    }
                    startActivity(Intent.createChooser(intent, "Share Buyer Link / ለገዢ ላክ"))
                }
            }
        }, "AndroidShare")

        webView.loadUrl(startUrl)
    }

    private fun hasCameraPerm(): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.M ||
            checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    }

    private fun launchChooser(params: WebChromeClient.FileChooserParams?) {
        try {
            val gallery = params?.createIntent() ?: Intent(Intent.ACTION_GET_CONTENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "image/*"
            }
            val cam = Intent(MediaStore.ACTION_IMAGE_CAPTURE)
            if (pendingCaptureMode) {
                cam.putExtra("android.intent.extras.CAMERA_FACING", 1)
                startActivityForResult(cam, REQ_FILE)
                return
            }
            val chooser = Intent.createChooser(gallery, "Select Photo / ፎቶ ምረጥ").apply {
                putExtra(Intent.EXTRA_INITIAL_INTENTS, arrayOf(cam))
            }
            startActivityForResult(chooser, REQ_FILE)
        } catch (_: Exception) {
            fileCallback?.onReceiveValue(null)
            fileCallback = null
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_CAM_PERM) {
            launchChooser(null)
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQ_FILE) return
        val cb = fileCallback
        fileCallback = null
        if (cb == null) return

        if (resultCode != RESULT_OK) {
            cb.onReceiveValue(null)
            return
        }
        val uri = data?.data
        if (uri != null) {
            cb.onReceiveValue(arrayOf(uri))
            return
        }
        @Suppress("DEPRECATION")
        val bmp = data?.extras?.get("data") as? Bitmap
        if (bmp != null) {
            try {
                val f = File(cacheDir, "waas_cam_${System.currentTimeMillis()}.jpg")
                FileOutputStream(f).use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
                cb.onReceiveValue(arrayOf(Uri.fromFile(f)))
                return
            } catch (_: Exception) {}
        }
        cb.onReceiveValue(null)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (::webView.isInitialized && webView.canGoBack()) {
            webView.goBack()
        } else {
            super.onBackPressed()
        }
    }

    override fun onDestroy() {
        fileCallback?.onReceiveValue(null)
        fileCallback = null
        if (::webView.isInitialized) webView.destroy()
        super.onDestroy()
    }
}
