package kr.dot.tripbook

import android.content.ClipboardManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodChannel

class MainActivity : FlutterActivity() {
    private var making: MethodChannel? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        Making.launchBook = intent?.getStringExtra(Making.EXTRA_BOOK) // opened from "책이 다 됐어요"
        // copies of opened .tbook files from builds before gift codes: gone (they can be hundreds of MB)
        Thread { cacheDir.listFiles { f -> f.name.startsWith("incoming-") }?.forEach { it.delete() } }.start()
        super.onCreate(savedInstanceState)
    }

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)
        MethodChannel(flutterEngine.dartExecutor.binaryMessenger, "kr.dot.tripbook/media").setMethodCallHandler(MediaChannel(this))
        // the phone's ANDROID_ID (same across reinstalls and cleared data; per app signing key): free books are counted by it.
        // clipStamp: when the clipboard changed, from its description only (reading the text shows "pasted" on Android 12+)
        MethodChannel(flutterEngine.dartExecutor.binaryMessenger, "kr.dot.tripbook/device").setMethodCallHandler { call, result ->
            when (call.method) {
                "id" -> result.success(Settings.Secure.getString(contentResolver, Settings.Secure.ANDROID_ID))
                "clipStamp" -> result.success(
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                        (getSystemService(CLIPBOARD_SERVICE) as? ClipboardManager)?.primaryClipDescription?.timestamp
                    else null
                )
                "open" -> result.success(runCatching {
                    startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(call.arguments as String)))
                }.isSuccess)
                else -> result.notImplemented()
            }
        }
        making = MethodChannel(flutterEngine.dartExecutor.binaryMessenger, "kr.dot.tripbook/making").also {
            it.setMethodCallHandler(Making.handler(this))
        }
    }

    // a "책이 다 됐어요" tap while the app is still open: tell Dart which book to show
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val book = intent.getStringExtra(Making.EXTRA_BOOK) ?: return
        making?.invokeMethod("open", book)
    }
}
