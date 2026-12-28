package kr.dot.wherepark.ui

import android.app.Activity
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kr.dot.wherepark.data.Prefs
import kr.dot.wherepark.data.WidgetRefresh

/** The Korean on-device pack. LOADING = the system says it is on its way, or we asked for it a moment ago. */
enum class Pack { UNKNOWN, READY, LOADING, MISSING, NO_RECOGNIZER }

/** Looks at the pack and asks the system to fetch it, so speaking already works underground. */
class VoicePack(private val act: Activity, private val changed: (Pack) -> Unit) {
    var state = if (SpeechRecognizer.isOnDeviceRecognitionAvailable(act)) Pack.UNKNOWN else Pack.NO_RECOGNIZER
        private set
    private var rec: SpeechRecognizer? = null
    private var askedAt = 0L

    /** [download] = fetch when it is missing, on Wi-Fi only unless [anyNetwork]. */
    fun check(download: Boolean, anyNetwork: Boolean = false) {
        if (state == Pack.NO_RECOGNIZER) return
        val fetch = download && (anyNetwork || unmetered(act))
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ko-KR")
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        val r = rec ?: SpeechRecognizer.createOnDeviceSpeechRecognizer(act).also { rec = it }
        r.checkRecognitionSupport(i, act.mainExecutor, object : RecognitionSupportCallback {
            override fun onSupportResult(s: RecognitionSupport) {
                if (act.isFinishing || act.isDestroyed) return
                val installed = s.installedOnDeviceLanguages.any(::ko); val pending = s.pendingOnDeviceLanguages.any(::ko)
                if (!installed && !pending && fetch) { runCatching { r.triggerModelDownload(i) }; askedAt = System.currentTimeMillis() }
                // a pack that arrived clears the "no pack" mark a failed listen left (widget mic)
                if (installed && Prefs.sp(act).getString(NO_PACK, null) != null) { Prefs.put(act, NO_PACK, null); WidgetRefresh.request(act.applicationContext) }
                state = of(installed, pending, askedAt, System.currentTimeMillis())
                changed(state)
            }
            override fun onError(error: Int) {}
        })
    }

    fun close() { rec?.destroy(); rec = null }

    companion object {
        private const val NO_PACK = "wp_no_pack"   // ListenActivity.NO_PACK
        /** Asked for the pack but the system does not list it as pending: believe it for this long (the user may have said no). */
        const val BELIEVE_MS = 60_000L

        internal fun ko(tag: String) = tag.replace('_', '-').lowercase().startsWith("ko")
        internal fun of(installed: Boolean, pending: Boolean, askedAt: Long, now: Long) = when {
            installed -> Pack.READY
            pending || (askedAt > 0 && now - askedAt < BELIEVE_MS) -> Pack.LOADING
            else -> Pack.MISSING
        }
        fun unmetered(act: Activity): Boolean = act.getSystemService(ConnectivityManager::class.java)
            .let { cm -> cm.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) == true }
    }
}
