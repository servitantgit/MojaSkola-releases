package pl.mojaszkola.app

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import java.time.DayOfWeek
import java.time.LocalDate
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Schedules a single periodic refresh for the currently selected account. */
object LibrusAutoRefreshScheduler {
    private const val PREFS = "librus_auto_refresh"
    private const val INTERVAL_HOURS = "interval_hours"
    private const val UNIQUE_WORK = "librus_periodic_refresh"
    internal const val INPUT_ACCOUNT_ID = "account_id"

    fun intervalHours(context: Context): Int =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(INTERVAL_HOURS, 0)

    fun setIntervalHours(context: Context, hours: Int, accountId: String?) {
        require(hours in setOf(0, 6, 12, 24))
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putInt(INTERVAL_HOURS, hours).apply()
        if (hours == 0 || accountId == null) cancel(context) else schedule(context, accountId)
    }

    fun schedule(context: Context, accountId: String?) {
        val hours = intervalHours(context)
        if (hours == 0 || accountId == null) {
            cancel(context)
            return
        }
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .setRequiresBatteryNotLow(true)
            .build()
        val request = PeriodicWorkRequestBuilder<LibrusAutoRefreshWorker>(hours.toLong(), TimeUnit.HOURS)
            .setConstraints(constraints)
            .setInputData(workDataOf(INPUT_ACCOUNT_ID to accountId))
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            UNIQUE_WORK, ExistingPeriodicWorkPolicy.REPLACE, request
        )
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_WORK)
    }
}

/** Background work restores only the saved encrypted session; it never performs a login. */
class LibrusAutoRefreshWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val accountId = inputData.getString(LibrusAutoRefreshScheduler.INPUT_ACCOUNT_ID)
            ?: return@withContext Result.success()
        val weekStart = LocalDate.now().with(DayOfWeek.MONDAY).toString()
        val container = (applicationContext as MojaSzkolaApplication).appContainer
        try {
            if (container.refreshAccountDataInBackground(accountId, weekStart)) Result.success()
            else Result.retry()
        } catch (_: Exception) {
            Result.retry()
        }
    }
}
