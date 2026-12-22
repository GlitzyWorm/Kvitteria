/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package dev.jelshoj.kvitteria.feature.notifications.presentation

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import dev.jelshoj.kvitteria.feature.notifications.domain.NotificationTarget

/** Android's side of notifying, behind an interface so the check and the controller run on the JVM. */
interface NotificationPoster {
    /** Whether Android lets the app post: the runtime permission from API 33, and the app's own switch in settings. */
    fun canPost(): Boolean

    /** [authUserId] travels in each tap, so a tap after someone else signed in opens nothing. */
    fun post(plan: List<PlannedNotification>, authUserId: String)

    fun cancelAll()
}

/** The extras a tap carries to `MainActivity`. */
object NotificationIntents {
    const val EXTRA_KIND = "dev.jelshoj.kvitteria.notification.kind"
    const val EXTRA_ID = "dev.jelshoj.kvitteria.notification.id"
    const val EXTRA_AUTH_USER = "dev.jelshoj.kvitteria.notification.authUser"

    /** The target and the account it was posted for, or null for an intent that isn't a notification tap. */
    fun read(intent: Intent?): Pair<NotificationTarget, String>? {
        val target = NotificationTarget.decode(intent?.getStringExtra(EXTRA_KIND), intent?.getStringExtra(EXTRA_ID)) ?: return null
        val authUserId = intent?.getStringExtra(EXTRA_AUTH_USER) ?: return null
        return target to authUserId
    }
}

object NotificationChannels {
    /**
     * Called on every start. Creating a channel that exists only updates its name and description, which is
     * how a language change reaches the system settings.
     */
    fun create(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannels(
            listOf(
                NotificationChannel(NotifyChannel.Receipts.id, context.getString(R.string.channel_receipts), NotificationManager.IMPORTANCE_DEFAULT)
                    .apply { description = context.getString(R.string.channel_receipts_description) },
                NotificationChannel(NotifyChannel.Problems.id, context.getString(R.string.channel_problems), NotificationManager.IMPORTANCE_DEFAULT)
                    .apply { description = context.getString(R.string.channel_problems_description) },
            ),
        )
    }
}

class AndroidNotificationPoster(private val context: Context) : NotificationPoster {
    private val manager = NotificationManagerCompat.from(context)

    override fun canPost(): Boolean = manager.areNotificationsEnabled()

    // canPost() is the permission check: it is false on API 33+ until the permission is granted.
    @SuppressLint("MissingPermission")
    override fun post(plan: List<PlannedNotification>, authUserId: String) {
        if (!canPost()) return
        plan.forEach { planned ->
            val notification = NotificationCompat.Builder(context, planned.channel.id)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(planned.title.resolve())
                .setContentText(planned.body?.resolve())
                .setAutoCancel(true)
                .setContentIntent(tap(planned, authUserId))
                .apply {
                    if (planned.grouped) setGroup(planned.channel.groupKey)
                    if (planned.summary && planned.grouped) setGroupSummary(true)
                }
                .build()
            try {
                manager.notify(planned.tag, planned.id, notification)
            } catch (_: SecurityException) {
                // Revoked between the check and the post. Konto shows it as blocked.
                return
            }
        }
    }

    override fun cancelAll() = manager.cancelAll()

    private fun NotifyText.resolve(): String = when (this) {
        is NotifyText.Raw -> value
        is NotifyText.Res -> context.getString(id, *args.toTypedArray())
        is NotifyText.Plural -> context.resources.getQuantityString(id, count, *args.toTypedArray())
    }

    /**
     * Opens the launcher activity, which is `MainActivity`, without this module knowing it. Single top and
     * clear top deliver to a running instance through `onNewIntent`. Immutable, with a request code per
     * notification so one tap's extras never overwrite another's.
     */
    private fun tap(planned: PlannedNotification, authUserId: String): PendingIntent? {
        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return null
        val (kind, id) = planned.target.encode()
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        intent.putExtra(NotificationIntents.EXTRA_KIND, kind)
        intent.putExtra(NotificationIntents.EXTRA_ID, id)
        intent.putExtra(NotificationIntents.EXTRA_AUTH_USER, authUserId)
        val requestCode = "${planned.tag}:${planned.id}".hashCode()
        return PendingIntent.getActivity(context, requestCode, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }
}
