package com.pocketcode.app

import android.os.Bundle

class MainActivity : TauriActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        NodeBridge.boot(applicationContext) // start Pocket Code (8080) and FreeLLMAPI (3001) inside this app
        super.onCreate(savedInstanceState)
    }
}
