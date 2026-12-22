/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package dev.jelshoj.kvitteria.feature.notifications.presentation

import dev.jelshoj.kvitteria.core.domain.DataError
import dev.jelshoj.kvitteria.core.domain.EmptyResult
import dev.jelshoj.kvitteria.core.domain.Result
import dev.jelshoj.kvitteria.core.domain.session.ServerSettings
import dev.jelshoj.kvitteria.core.domain.session.SessionManager
import dev.jelshoj.kvitteria.feature.notifications.domain.ActivityFeed
import dev.jelshoj.kvitteria.feature.notifications.domain.EnableError
import dev.jelshoj.kvitteria.feature.notifications.domain.NotificationBinding
import dev.jelshoj.kvitteria.feature.notifications.domain.NotificationPrefs
import dev.jelshoj.kvitteria.feature.notifications.domain.NotificationState
import dev.jelshoj.kvitteria.feature.notifications.domain.Notifications
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class NotificationController(
    private val feed: ActivityFeed,
    private val prefs: NotificationPrefs,
    private val sessions: SessionManager,
    private val settings: ServerSettings,
    private val scheduler: CheckScheduler,
    private val poster: NotificationPoster,
) : Notifications {
    private val _state = MutableStateFlow(NotificationState.Off)
    override val state: StateFlow<NotificationState> = _state.asStateFlow()

    /**
     * Set when a request for the permission was refused. Without it, a phone on API 33+ that was never asked
     * would read as blocked, when it is only waiting for the switch.
     */
    @Volatile private var denied = false

    override suspend fun refreshState() {
        val enabled = prefs.load() != null
        val canPost = poster.canPost()
        if (canPost) denied = false
        _state.value = when {
            !canPost && (enabled || denied) -> NotificationState.Blocked
            enabled -> NotificationState.On
            else -> NotificationState.Off
        }
    }

    override suspend fun enable(): EmptyResult<EnableError> {
        if (!poster.canPost()) {
            denied = true
            refreshState()
            return Result.Error(EnableError.Blocked)
        }

        val session = sessions.session.value ?: sessions.load()
        val address = settings.address.value ?: settings.load()
        val authUserId = session?.authUserId
        if (address == null || authUserId == null) return Result.Error(EnableError.NotSignedIn)

        // A cursor for the present, so turning on never announces the backlog.
        val cursor = when (val result = feed.read(null)) {
            is Result.Success -> result.data.cursor
            is Result.Error -> return Result.Error(
                if (result.error.kind == DataError.Network.NOT_FOUND) EnableError.ServerTooOld else EnableError.Failed(result.error),
            )
        }

        prefs.save(NotificationBinding(cursor, address, authUserId))
        scheduler.schedule()
        refreshState()
        return Result.Success(Unit)
    }

    override suspend fun disable(forget: Boolean) {
        scheduler.cancel()
        prefs.clear()
        if (forget) poster.cancelAll()
        refreshState()
    }

    override fun onPermissionDenied() {
        denied = true
        _state.value = NotificationState.Blocked
    }
}
