package kr.dot.wherepark.data

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequest
import androidx.work.WorkManager

/** The one place one-time work is queued; tests record the calls instead. */
internal object Works {
    @Volatile var enqueue: (Context, String, ExistingWorkPolicy, OneTimeWorkRequest) -> Unit = ::real

    fun real(ctx: Context, name: String, policy: ExistingWorkPolicy, request: OneTimeWorkRequest) {
        try { WorkManager.getInstance(ctx).enqueueUniqueWork(name, policy, request) } catch (_: IllegalStateException) {
            // WorkManager not initialised (plain unit tests)
        }
    }
}
