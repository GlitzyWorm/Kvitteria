/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package dev.jelshoj.kvitteria.feature.notifications.presentation

import dev.jelshoj.kvitteria.core.domain.session.ServerSettings
import dev.jelshoj.kvitteria.core.domain.session.SessionManager
import dev.jelshoj.kvitteria.feature.notifications.domain.Notifications
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

/**
 * Stops the checks and forgets the cursor whenever the member it belongs to goes away: the session ends or
 * changes account, the server changes, or the household rejects the account ([rejections], which the gate
 * reports). Sign-out, a rejected refresh and a server change all pass through these flows, so no screen has
 * to remember.
 *
 * Only changes count. Both flows start empty until something loads them, and the first value they show
 * is not a sign-out, so a value is compared only against one that was there before it.
 */
class NotificationLifecycle(
    private val sessions: SessionManager,
    private val settings: ServerSettings,
    private val notifications: Notifications,
    private val rejections: Flow<Unit>,
) {
    suspend fun run() = coroutineScope {
        launch {
            var previous = sessions.session.value
            sessions.session.collect { session ->
                val before = previous
                previous = session
                if (before != null && (session == null || session.authUserId != before.authUserId)) {
                    notifications.disable(forget = true)
                }
            }
        }
        launch {
            var previous = settings.address.value
            settings.address.collect { address ->
                val before = previous
                previous = address
                if (before != null && address != before) notifications.disable(forget = true)
            }
        }
        launch {
            rejections.collect { notifications.disable(forget = true) }
        }
    }
}
