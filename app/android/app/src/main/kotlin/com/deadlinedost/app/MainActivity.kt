package com.deadlinedost.app

import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import com.deadlinedost.app.bridge.Channels
import com.deadlinedost.app.work.InboxWorker

class MainActivity : FlutterActivity() {
    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)
        Channels.configure(this, flutterEngine.dartExecutor.binaryMessenger)
        
        // Start the worker on app launch to process any pending messages
        InboxWorker.enqueue(applicationContext)
    }
}
