package com.pocketcode.app

import android.os.Bundle
import android.webkit.WebView

class MainActivity : TauriActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        NodeBridge.boot(applicationContext) // start Pocket Code (8080) and FreeLLMAPI (3001) inside this app
        super.onCreate(savedInstanceState)
    }

    // lets the app talk to the splash page directly and open the server once it is up
    override fun onWebViewCreate(webView: WebView) {
        super.onWebViewCreate(webView)
        NodeBridge.attach(webView)
    }
}
