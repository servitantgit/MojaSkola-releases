package pl.mojaszkola.app

import android.content.Context
import androidx.work.WorkManager

/**
 * Cancels legacy periodic Librus refresh jobs.
 *
 * Background synchronization is intentionally disabled until Librus sessions can
 * be maintained reliably for long-running background work.
 */
object LibrusAutoRefreshScheduler {
    private const val UNIQUE_WORK = "librus_periodic_refresh"

    fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_WORK)
    }
}
