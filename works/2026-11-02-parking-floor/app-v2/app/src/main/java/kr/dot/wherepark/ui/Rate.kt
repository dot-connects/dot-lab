package kr.dot.wherepark.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.google.android.play.core.review.ReviewManagerFactory
import kr.dot.wherepark.data.GroupStore
import kr.dot.wherepark.data.ParkStore
import kr.dot.wherepark.data.Prefs

/** One rating card in this app's life (operator 12-30): after the fifth save, or once a family member's spot came in. */
object Rate {
    private const val KEY = "wp_rate"   // the epoch day it was earned, then "asked"
    private const val ASKED = "asked"
    private const val SAVES = 5

    /** Earning it only notes the day; the card waits for an opening on a later day, never right after joining or saving. */
    fun due(ctx: Context, today: Long): Boolean {
        val s = Prefs.sp(ctx).getString(KEY, null)
        if (s == null && earned(ctx)) Prefs.put(ctx, KEY, today)
        return s != null && s != ASKED && (s.toLongOrNull() ?: today) < today
    }

    private fun earned(ctx: Context): Boolean {
        val me = GroupStore.me(ctx)?.id
        val (mine, theirs) = ParkStore.carIds(ctx).flatMap { ParkStore.history(ctx, it) }.partition { !it.byOther && (me == null || it.byId.isEmpty() || it.byId == me) }
        return theirs.isNotEmpty() || mine.size >= SAVES
    }

    /** Google draws the card and may show nothing (its own quota) without saying so: launching it once counts as asked. */
    fun ask(a: Activity) {
        val m = ReviewManagerFactory.create(a)
        m.requestReviewFlow().addOnSuccessListener { info ->
            if (a.isFinishing || a.isDestroyed) return@addOnSuccessListener
            Prefs.put(a, KEY, ASKED)
            m.launchReviewFlow(a, info)
        }
    }

    fun openStore(a: Activity) {
        val id = "kr.dot.wherepark"
        runCatching { a.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$id")).setPackage("com.android.vending")) }
            .onFailure { runCatching { a.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$id"))) } }
    }
}
