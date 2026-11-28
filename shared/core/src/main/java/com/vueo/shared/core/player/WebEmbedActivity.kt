package com.vueo.shared.core.player

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.vueo.shared.core.media.StreamSource
import com.vueo.shared.core.stremio.StremioUrls

/** Displays a provider-declared web player without granting it access to native playback. */
class WebEmbedActivity : Activity() {
    private lateinit var root: FrameLayout
    private lateinit var content: LinearLayout
    private lateinit var webView: WebView
    private var fullScreenView: View? = null
    private var fullScreenCallback: WebChromeClient.CustomViewCallback? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val url = intent.getStringExtra(EXTRA_URL)
        if (url == null || !StremioUrls.isHttpUrl(url)) {
            finish()
            return
        }

        root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val toolbar = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        toolbar.addView(Button(this).apply {
            text = "Close"
            setOnClickListener { finish() }
        })
        toolbar.addView(TextView(this).apply {
            text = intent.getStringExtra(EXTRA_PROVIDER).orEmpty()
            setTextColor(Color.WHITE)
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        content.addView(toolbar)

        val playerFrame = FrameLayout(this)
        val error = TextView(this).apply {
            text = "Couldn't load this web player. Go back to choose another source."
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.BLACK)
            gravity = Gravity.CENTER
            visibility = View.GONE
        }
        webView = WebView(this).apply {
            setBackgroundColor(Color.BLACK)
            isFocusable = true
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                allowFileAccess = false
                allowContentAccess = false
                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            }
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                    !StremioUrls.isHttpUrl(request.url.toString())

                @Suppress("DEPRECATION")
                override fun shouldOverrideUrlLoading(view: WebView, url: String): Boolean =
                    !StremioUrls.isHttpUrl(url)

                override fun onReceivedError(view: WebView, request: WebResourceRequest, failure: WebResourceError) {
                    if (request.isForMainFrame) error.visibility = View.VISIBLE
                }

                override fun onReceivedHttpError(
                    view: WebView,
                    request: WebResourceRequest,
                    response: android.webkit.WebResourceResponse,
                ) {
                    if (request.isForMainFrame) error.visibility = View.VISIBLE
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                    if (fullScreenView != null) {
                        callback.onCustomViewHidden()
                        return
                    }
                    fullScreenView = view
                    fullScreenCallback = callback
                    content.visibility = View.GONE
                    root.addView(view, FrameLayout.LayoutParams(-1, -1))
                    view.requestFocus()
                }

                override fun onHideCustomView() = exitFullScreen()
            }
        }
        playerFrame.addView(webView, FrameLayout.LayoutParams(-1, -1))
        playerFrame.addView(error, FrameLayout.LayoutParams(-1, -1))
        content.addView(playerFrame, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(content, FrameLayout.LayoutParams(-1, -1))
        setContentView(root)
        webView.requestFocus()
        webView.loadUrl(url)
    }

    private fun exitFullScreen() {
        val view = fullScreenView ?: return
        fullScreenView = null
        root.removeView(view)
        content.visibility = View.VISIBLE
        val callback = fullScreenCallback
        fullScreenCallback = null
        callback?.onCustomViewHidden()
        webView.requestFocus()
    }

    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        if (fullScreenView != null) exitFullScreen() else finish()
    }

    override fun onResume() {
        super.onResume()
        if (::webView.isInitialized) webView.onResume()
    }

    override fun onPause() {
        if (::webView.isInitialized) webView.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        if (::webView.isInitialized) {
            exitFullScreen()
            webView.stopLoading()
            (webView.parent as? ViewGroup)?.removeView(webView)
            webView.destroy()
        }
        super.onDestroy()
    }

    companion object {
        private const val EXTRA_URL = "embed_url"
        private const val EXTRA_PROVIDER = "provider"

        fun open(context: Context, source: StreamSource): Boolean {
            if (!source.isWebPlayable) return false
            val intent = Intent(context, WebEmbedActivity::class.java)
                .putExtra(EXTRA_URL, source.url)
                .putExtra(EXTRA_PROVIDER, source.providerName)
            return runCatching { context.startActivity(intent) }.isSuccess
        }
    }
}
