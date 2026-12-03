package com.pocketcode.app

import android.content.Intent
import android.graphics.Rect
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.webkit.JavascriptInterface
import android.webkit.WebView

class MainActivity : TauriActivity() {
    private var wv: WebView? = null
    private var lastOverlap = -1

    override fun onCreate(savedInstanceState: Bundle?) {
        NodeBridge.boot(applicationContext) // start the app server (8080) and FreeLLMAPI (3001) inside this app
        super.onCreate(savedInstanceState)
        val decor = window.decorView
        decor.viewTreeObserver.addOnGlobalLayoutListener { pushKeyboard(decor) }
    }

    // tells the page how much of its bottom edge the keyboard covers, so the input can sit right on top of it
    private fun pushKeyboard(decor: View) {
        val w = wv ?: return
        val r = Rect()
        decor.getWindowVisibleDisplayFrame(r)
        val screenH = decor.rootView.height
        val open = screenH - r.bottom > screenH * 0.15
        var overlap = 0
        if (open) {
            val loc = IntArray(2)
            w.getLocationOnScreen(loc)
            overlap = maxOf(0, loc[1] + w.height - r.bottom)
        }
        if (overlap == lastOverlap) return
        lastOverlap = overlap
        val css = (overlap / resources.displayMetrics.density).toInt()
        w.post { w.evaluateJavascript("window.__nxKb&&window.__nxKb($css)", null) }
    }

    private inner class NexaBridge {
        // sign-in pages (connectors, GitHub) open in the phone's browser
        @JavascriptInterface
        fun open(url: String) {
            if (!url.startsWith("https://") && !url.startsWith("http://")) return
            runOnUiThread {
                try {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch (e: Exception) { /* no browser installed */ }
            }
        }
    }

    // lets the app talk to the splash page directly and open the server once it is up
    override fun onWebViewCreate(webView: WebView) {
        super.onWebViewCreate(webView)
        wv = webView
        NodeBridge.attach(webView)
        webView.addJavascriptInterface(NexaBridge(), "NexaNative")
        webView.overScrollMode = View.OVER_SCROLL_NEVER
        webView.isVerticalScrollBarEnabled = false
        webView.isHorizontalScrollBarEnabled = false
        webView.settings.setSupportZoom(false)
        webView.settings.builtInZoomControls = false
        webView.settings.displayZoomControls = false
        webView.settings.textZoom = 100
    }
}
