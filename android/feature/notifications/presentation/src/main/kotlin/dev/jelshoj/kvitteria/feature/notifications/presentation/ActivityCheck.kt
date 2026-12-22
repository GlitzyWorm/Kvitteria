/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package dev.jelshoj.kvitteria.feature.notifications.presentation

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ListenableWorker
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.jelshoj.kvitteria.core.domain.DataError
import dev.jelshoj.kvitteria.core.domain.Result
import dev.jelshoj.kvitteria.core.domain.session.ServerSettings
import dev.jelshoj.kvitteria.core.domain.session.SessionManager
import dev.jelshoj.kvitteria.feature.notifications.domain.ActivityFeed
import dev.jelshoj.kvitteria.feature.notifications.domain.NotificationPrefs
import dev.jelshoj.kvitteria.feature.notifications.domain.Notifications
import java.util.concurrent.TimeUnit

enum class CheckOutcome { Done, Retry }

/**
 * One background check: read since the stored cursor, post, and only then save the new cursor. A process
 * that dies between posting and saving reads the same activity again and posts the same tags and ids,
 * which replaces rather than duplicates, so at-least-once delivery shows as exactly once.
 */
class ActivityCheck(
    private val sessions: SessionManager,
    private val settings: ServerSettings,
    private val feed: ActivityFeed,
    private val prefs: NotificationPrefs,
    private val notifications: Notifications,
    private val poster: NotificationPoster,
) {
    suspend fun run(): CheckOutcome {
        val binding = prefs.load() ?: return CheckOutcome.Done

        // A process WorkManager started has loaded nothing yet.
        val session = sessions.session.value ?: sessions.load()
        val address = settings.address.value ?: settings.load()

        // The cursor belongs to another server or account. The lifecycle collector cleans that up.
        if (session == null || address != binding.address || session.authUserId != binding.authUserId) return CheckOutcome.Done

        val activity = when (val result = feed.read(binding.cursor)) {
            is Result.Success -> result.data
            is Result.Error -> return when (result.error.kind) {
                DataError.Network.NO_INTERNET,
                DataError.Network.REQUEST_TIMEOUT,
                DataError.Network.TOO_MANY_REQUESTS,
                DataError.Network.SERVER_ERROR,
                DataError.Network.BAD_GATEWAY,
                DataError.Network.SERVICE_UNAVAILABLE,
                -> CheckOutcome.Retry
                // No longer a member of this household.
                DataError.Network.FORBIDDEN -> {
                    notifications.disable(forget = true)
                    CheckOutcome.Done
                }
                // A 401 has already been through the session manager, which decided whether the session lives,
                // and a 404 is a server rolled back to before this endpoint. Neither is worth a retry.
                else -> CheckOutcome.Done
            }
        }

        // Switched off, or signed out, while the request was out: post nothing for a household that's gone.
        if (prefs.load() != binding) return CheckOutcome.Done

        poster.post(NotificationPlanner.plan(activity), binding.authUserId)
        prefs.saveCursor(activity.cursor)
        return CheckOutcome.Done
    }
}

/** Built by Koin's `WorkerFactory`, so the check comes in through the constructor. */
class ActivityCheckWorker(
    context: Context,
    params: WorkerParameters,
    private val check: ActivityCheck,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): ListenableWorker.Result = when (check.run()) {
        CheckOutcome.Done -> ListenableWorker.Result.success()
        CheckOutcome.Retry -> ListenableWorker.Result.retry()
    }
}

/** Starting and stopping the periodic check, behind an interface so the controller can be tested. */
interface CheckScheduler {
    fun schedule()

    fun cancel()
}

class WorkManagerCheckScheduler(private val context: Context) : CheckScheduler {
    /**
     * Unique and periodic at WorkManager's floor, only with a network. WorkManager keeps it across reboots,
     * so nothing has to listen for one. `UPDATE` keeps the schedule of work that already exists.
     */
    override fun schedule() {
        val request = PeriodicWorkRequestBuilder<ActivityCheckWorker>(15, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
    }

    override fun cancel() {
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
    }

    companion object {
        const val WORK_NAME = "activity-check"
    }
}
