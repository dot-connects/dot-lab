package kr.dot.tripbook

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodChannel
import java.io.File

class MainActivity : FlutterActivity() {
    companion object {
        const val MAX_GIFT_BYTES = 600L * 1024 * 1024 // the same ceiling as the Dart importer's
    }

    private var making: MethodChannel? = null
    private var gift: MethodChannel? = null
    private var giftUri: Uri? = null // a .tbook the person opened (책 선물하기): copied to the cache when Dart asks, off the UI thread

    override fun onCreate(savedInstanceState: Bundle?) {
        Making.launchBook = intent?.getStringExtra(Making.EXTRA_BOOK) // opened from "책이 다 됐어요"
        giftUri = giftOf(intent)
        // a copy an earlier run never handed over: gone (they can be hundreds of MB)
        Thread { cacheDir.listFiles { f -> f.name.startsWith("incoming-") }?.forEach { it.delete() } }.start()
        super.onCreate(savedInstanceState)
    }

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)
        MethodChannel(flutterEngine.dartExecutor.binaryMessenger, "kr.dot.tripbook/media").setMethodCallHandler(MediaChannel(this))
        // the phone's ANDROID_ID (same across reinstalls and cleared data; per app signing key): free books are counted by it
        MethodChannel(flutterEngine.dartExecutor.binaryMessenger, "kr.dot.tripbook/device").setMethodCallHandler { call, result ->
            if (call.method == "id") result.success(Settings.Secure.getString(contentResolver, Settings.Secure.ANDROID_ID)) else result.notImplemented()
        }
        gift = MethodChannel(flutterEngine.dartExecutor.binaryMessenger, "kr.dot.tripbook/gift").also {
            it.setMethodCallHandler { call, result ->
                if (call.method == "sendText") {
                    // the install link, straight to the app the file just went to (its share screen), else the share sheet
                    val text = call.argument<String>("text") ?: ""
                    val to = call.argument<String>("to")?.let { android.content.ComponentName.unflattenFromString(it) }
                    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
                    val ok = to != null && runCatching { startActivity(Intent(send).setComponent(to)) }.isSuccess
                    if (!ok) startActivity(Intent.createChooser(send, null))
                    return@setMethodCallHandler result.success(null)
                }
                if (call.method != "take") return@setMethodCallHandler result.notImplemented()
                val uri = giftUri
                giftUri = null
                if (uri == null) return@setMethodCallHandler result.success(null)
                Thread {
                    val path = runCatching {
                        val out = File(cacheDir, "incoming-${System.currentTimeMillis()}.tbook")
                        var total = 0L
                        contentResolver.openInputStream(uri)!!.use { ins ->
                            out.outputStream().use { os ->
                                val buf = ByteArray(1 shl 16)
                                while (true) {
                                    val n = ins.read(buf)
                                    if (n < 0) break
                                    total += n
                                    if (total > MAX_GIFT_BYTES) { out.delete(); return@runCatching "toobig" } // too big: Dart tells the person
                                    os.write(buf, 0, n)
                                }
                            }
                        }
                        out.path
                    }.getOrNull()
                    runOnUiThread { result.success(path) }
                }.start()
            }
        }
        making = MethodChannel(flutterEngine.dartExecutor.binaryMessenger, "kr.dot.tripbook/making").also {
            it.setMethodCallHandler(Making.handler(this))
        }
    }

    private fun giftOf(i: Intent?): Uri? = if (i?.action == Intent.ACTION_VIEW) i.data else null

    // a "책이 다 됐어요" tap while the app is still open: tell Dart which book to show
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        giftOf(intent)?.let {
            giftUri = it
            gift?.invokeMethod("incoming", null) // Dart then asks for it with "take"
            return
        }
        val book = intent.getStringExtra(Making.EXTRA_BOOK) ?: return
        making?.invokeMethod("open", book)
    }
}
