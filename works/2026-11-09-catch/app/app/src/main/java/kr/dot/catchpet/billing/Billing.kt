package kr.dot.catchpet.billing

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClient.BillingResponseCode
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.ConsumeParams
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kr.dot.catchpet.ai.AiClient
import kr.dot.catchpet.ai.AiWork
import kotlin.coroutines.resume
import com.android.billingclient.api.Purchase as PlayPurchase

/** Play Billing for [PaidSheets.PRODUCT] (spec-release 2): the BillingClient behind [Store]. */
private class PlayStore(ctx: Context, onUpdate: (BillingResult, List<PlayPurchase>?) -> Unit, private val entryOf: (PlayPurchase) -> String?) : Store {
    val client: BillingClient = BillingClient.newBuilder(ctx).setListener(onUpdate)
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .enableAutoServiceReconnection().build()
    private val connecting = Mutex()

    suspend fun ready(): Boolean = connecting.withLock {
        client.isReady || suspendCancellableCoroutine { c ->
            client.startConnection(object : BillingClientStateListener {
                override fun onBillingSetupFinished(r: BillingResult) { if (c.isActive) c.resume(r.responseCode == BillingResponseCode.OK) }
                override fun onBillingServiceDisconnected() {}   // auto reconnection handles retries
            })
        }
    }

    /** null = not created in Play Console yet, or Play is unreachable. */
    suspend fun product(): ProductDetails? {
        if (!ready()) return null
        val q = QueryProductDetailsParams.newBuilder().setProductList(listOf(QueryProductDetailsParams.Product.newBuilder()
            .setProductId(PaidSheets.PRODUCT).setProductType(BillingClient.ProductType.INAPP).build())).build()
        return suspendCancellableCoroutine { c ->
            client.queryProductDetailsAsync(q) { r, res -> if (c.isActive) c.resume(if (r.responseCode == BillingResponseCode.OK) res.productDetailsList.firstOrNull() else null) }
        }
    }

    fun paid(p: PlayPurchase): Paid? = if (PaidSheets.PRODUCT !in p.products) null else when (p.purchaseState) {
        PlayPurchase.PurchaseState.PURCHASED -> Paid(p.purchaseToken, entryOf(p), pending = false, acked = p.isAcknowledged)
        PlayPurchase.PurchaseState.PENDING -> Paid(p.purchaseToken, entryOf(p), pending = true)
        else -> null
    }

    override suspend fun owned(): List<Paid>? {
        if (!ready()) return null
        val q = QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.INAPP).build()
        return suspendCancellableCoroutine { c ->
            client.queryPurchasesAsync(q) { r, list -> if (c.isActive) c.resume(if (r.responseCode == BillingResponseCode.OK) list.mapNotNull(::paid) else null) }
        }
    }

    override suspend fun consume(token: String): Boolean {
        if (!ready()) return false
        val code = suspendCancellableCoroutine { c ->
            client.consumeAsync(ConsumeParams.newBuilder().setPurchaseToken(token).build()) { r, _ -> if (c.isActive) c.resume(r.responseCode) }
        }
        return code == BillingResponseCode.OK || code == BillingResponseCode.ITEM_NOT_OWNED   // the Worker consumed it first
    }
}

/**
 * The 700-won button (operator 11-28): one purchase of sheet_both = both pets of one dex entry. App-wide like AiWork,
 * so a purchase that lands after the screen closed is still drawn. The dev app never uses it (its token draws free).
 */
object Billing {
    /** "700원" from Play, or null while the product is not found (shown as "준비 중"). */
    var price by mutableStateOf<String?>(null); internal set
    /** Entries with a purchase that is paid but not drawn yet: the button retries it instead of charging again. */
    val kept = mutableStateMapOf<String, String>()   // entry id -> token
    val waiting = mutableStateMapOf<String, Boolean>()   // entry id -> a pending payment

    internal const val NOT_YET = "아직 다 못 만들었어요. 결제는 그대로 있어요. 다시 누르면 새로 결제하지 않고 이어서 만들어요"

    /** Purchases cleared because their creature is not on this phone (a reinstall): the pet settings say whom to write to. */
    fun lost(ctx: Context): Int = prefs(ctx).getInt("bill_lost", 0)

    private val main = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var store: PlayStore? = null
    private lateinit var sheets: PaidSheets
    private lateinit var ledger: Ledger
    private var details: ProductDetails? = null
    private val refreshing = Mutex()

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("catchpet", Context.MODE_PRIVATE)

    /** SharedPreferences, every write a commit(): a crash right after a step still finds it (review C1). */
    private class PrefsLedger(private val p: android.content.SharedPreferences) : Ledger {
        private fun set(k: String) = p.getStringSet(k, emptySet())!!
        private fun put(k: String, v: Set<String>) { p.edit().putStringSet(k, v).commit() }
        // "token\tentry"; Play tokens have no tabs. ponytail: drawn/refused grow by one short line per purchase
        override fun open() = set("bill_open").associate { it.substringBefore('\t') to it.substringAfter('\t') }
        override fun remember(token: String, entry: String) = put("bill_open", set("bill_open").filterNot { it.startsWith("$token\t") }.toSet() + "$token\t$entry")
        override fun forget(token: String) = put("bill_open", set("bill_open").filterNot { it.startsWith("$token\t") }.toSet())
        override fun drawn(token: String) = token in set("bill_drawn")
        override fun markDrawn(token: String) = put("bill_drawn", set("bill_drawn") + token)
        override fun refused(token: String) = token in set("bill_refused")
        override fun markRefused(token: String) = put("bill_refused", set("bill_refused") + token)
    }

    /** On start and every resume (review M1): connect once, then [refresh]. */
    fun resume(ctx: Context) {
        if (AiWork.dev) return
        val app = ctx.applicationContext
        if (store == null) {
            val p = prefs(app)
            ledger = PrefsLedger(p)
            val s = PlayStore(app, { r, list -> main.launch { updated(app, r, list) } },
                // the entry rides on the purchase (obfuscated profile id); the saved one covers a purchase without it
                entryOf = { it.accountIdentifiers?.obfuscatedProfileId ?: p.getString("bill_entry", null) })
            store = s
            sheets = PaidSheets(s, ledger, ::refusedForGood) { entry, token -> AiWork.buyPaid(app, entry, token) }
        }
        main.launch { refresh(app) }
    }

    /** Asks Play for the price (until found) and finishes every purchase left over; drops stale kept / waiting marks. */
    private suspend fun refresh(app: Context): List<Pair<Paid, PaidSheets.Outcome>> {
        if (!refreshing.tryLock()) return emptyList()   // a resume while the last one still runs
        try {
            if (details == null) {
                details = store?.product()
                price = details?.oneTimePurchaseOfferDetails?.formattedPrice?.let { it.replace("₩", "") + if (it.startsWith("₩")) "원" else "" }
            }
            val res = sheets.restore()
            for ((paid, out) in res) after(app, paid, out)
            if (sheets.online) {   // Play's list is complete: a cancelled pending or a finished purchase leaves no mark behind
                val live = { outs: Set<PaidSheets.Outcome> -> res.filter { it.second in outs }.mapNotNull { it.first.entry }.toSet() }
                val k = live(setOf(PaidSheets.Outcome.FAILED, PaidSheets.Outcome.LATER, PaidSheets.Outcome.BUSY)); val w = live(setOf(PaidSheets.Outcome.PENDING, PaidSheets.Outcome.BUSY))
                kept.keys.filter { it !in k }.forEach { kept.remove(it) }
                waiting.keys.filter { it !in w }.forEach { waiting.remove(it) }
            }
            return res
        } finally { refreshing.unlock() }
    }

    private suspend fun updated(app: Context, r: BillingResult, list: List<PlayPurchase>?) {
        val entry = prefs(app).getString("bill_entry", null)
        when (r.responseCode) {
            BillingResponseCode.OK -> for (paid in list.orEmpty().mapNotNull { store?.paid(it) }) after(app, paid, sheets.handle(paid))
            BillingResponseCode.USER_CANCELED -> entry?.let { AiWork.message[it] = "결제가 취소됐어요" }
            BillingResponseCode.ITEM_ALREADY_OWNED -> {   // an earlier purchase was never finished: say so here, finish it (review H2)
                entry?.let { AiWork.message[it] = "이전 결제를 먼저 마무리하고 있어요. 잠시 뒤 다시 눌러 주세요" }
                val res = refresh(app)
                if (res.any { it.second in setOf(PaidSheets.Outcome.REFUSED, PaidSheets.Outcome.CANCELLED, PaidSheets.Outcome.NO_ENTRY) })
                    entry?.let { AiWork.message[it] = "이전 결제가 자동 환불될 때까지(최대 3일) 새로 살 수 없어요" }
                else if (res.any { it.second == PaidSheets.Outcome.LOST })
                    entry?.let { AiWork.message[it] = "이전 결제를 정리했어요. 다시 눌러 주세요" }
            }
            else -> entry?.let { AiWork.message[it] = "결제를 하지 못했어요. 잠시 뒤 다시 눌러 주세요" }
        }
    }

    private fun after(app: Context, paid: Paid, out: PaidSheets.Outcome) {
        if (out == PaidSheets.Outcome.LOST) {
            prefs(app).edit().putInt("bill_lost", lost(app) + 1).commit()
            android.widget.Toast.makeText(app, "예전에 산 펫을 이 폰에서 찾지 못했어요. 펫 설정 맨 아래를 봐 주세요", android.widget.Toast.LENGTH_LONG).show()
            return
        }
        val e = paid.entry ?: return
        when (out) {
            PaidSheets.Outcome.DONE -> { kept.remove(e); waiting.remove(e) }
            PaidSheets.Outcome.PENDING -> { waiting[e] = true; AiWork.message[e] = "결제를 확인하고 있어요. 끝나면 바로 만들어 줄게요" }
            PaidSheets.Outcome.FAILED -> { kept[e] = paid.token; waiting.remove(e); AiWork.message[e] = NOT_YET }
            PaidSheets.Outcome.LATER -> { kept[e] = paid.token; waiting.remove(e)
                AiWork.message[e] = "오늘은 여기까지예요. 결제는 그대로 있어요. 내일 이어서 만들어요" }
            PaidSheets.Outcome.REFUSED -> { kept.remove(e); waiting.remove(e)
                AiWork.message[e] = "이 사진은 그릴 수 없었어요. 결제는 3일 안에 자동으로 돌아와요. 그동안은 다른 펫도 살 수 없어요" }
            PaidSheets.Outcome.CANCELLED -> { kept.remove(e); waiting.remove(e); AiWork.message[e] = "결제가 취소됐어요" }
            PaidSheets.Outcome.BUSY, PaidSheets.Outcome.NO_ENTRY, PaidSheets.Outcome.LOST -> Log.w("Billing", "purchase $out")
        }
    }

    /** A payment for [entry] is open (pending, paid but not drawn, or sent and not saved): the entry must not be deleted (review M3). */
    fun holds(entry: String): Boolean = entry in kept || entry in waiting || (store != null && entry in ledger.open().values)

    /** The 700-won tap: retry a kept purchase, else open Play's payment sheet for [entry]. */
    fun buy(ctx: Context, entry: String) {
        val app = ctx.applicationContext
        kept[entry]?.let { token -> main.launch { after(app, Paid(token, entry, false), sheets.handle(Paid(token, entry, false))) }; return }
        val d = details ?: return
        val act = generateSequence(ctx) { (it as? ContextWrapper)?.baseContext }.filterIsInstance<Activity>().firstOrNull() ?: return
        prefs(app).edit().putString("bill_entry", entry).commit()
        val params = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(listOf(BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(d).build()))
            .setObfuscatedAccountId(AiClient.deviceId(app)).setObfuscatedProfileId(entry).build()
        val r = store?.client?.launchBillingFlow(act, params)
        if (r != null && r.responseCode != BillingResponseCode.OK) main.launch { updated(app, r, null) }
    }
}
