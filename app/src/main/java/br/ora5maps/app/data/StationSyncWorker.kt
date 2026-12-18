package br.ora5maps.app.data

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import br.ora5maps.app.Ora5App
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

/** Atualiza a base de postos do Brasil uma vez por semana (só com rede). */
class StationSyncWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val c = (applicationContext as Ora5App).container
        return when (c.stations.refresh(c.settings.settings.first().ocmKey)) {
            is RefreshResult.Ok, RefreshResult.NoKey, RefreshResult.Unauthorized -> Result.success()
            RefreshResult.Offline -> Result.retry()
        }
    }

    companion object {
        private val network = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

        fun scheduleWeekly(context: Context) {
            val req = PeriodicWorkRequestBuilder<StationSyncWorker>(7, TimeUnit.DAYS).setConstraints(network).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork("stations-weekly", ExistingPeriodicWorkPolicy.KEEP, req)
        }

        fun runOnce(context: Context) {
            val req = OneTimeWorkRequestBuilder<StationSyncWorker>().setConstraints(network).build()
            WorkManager.getInstance(context).enqueueUniqueWork("stations-now", ExistingWorkPolicy.KEEP, req)
        }
    }
}
