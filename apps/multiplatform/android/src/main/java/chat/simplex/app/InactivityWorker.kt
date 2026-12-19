package chat.simplex.app

import android.content.Context
import androidx.work.*
import chat.simplex.common.Inactivity
import java.util.concurrent.TimeUnit

/** Cyber Noir: periodic check so a phone that sits unused still wipes after the inactivity window. */
object InactivityWorker {
  private const val NAME = BuildConfig.APPLICATION_ID + ".INACTIVITY_CHECK"

  fun schedule() {
    val req = PeriodicWorkRequestBuilder<InactivityWork>(6, TimeUnit.HOURS).build()
    WorkManager.getInstance(SimplexApp.context).enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, req)
  }
}

class InactivityWork(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
  override suspend fun doWork(): Result {
    try {
      Inactivity.wipeIfDue(inBackground = true)
    } catch (_: Exception) {
    }
    return Result.success()
  }
}
