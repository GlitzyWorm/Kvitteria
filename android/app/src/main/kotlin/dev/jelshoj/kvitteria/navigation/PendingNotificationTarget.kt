/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package dev.jelshoj.kvitteria.navigation

import dev.jelshoj.kvitteria.feature.notifications.domain.NotificationTarget
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Where a tapped notification leads, held from `MainActivity` until the shell can open it, the way a share
 * waits in `PendingCapture`. A tap may arrive before the gate has resolved anyone, or after the session ended,
 * so it remembers the account it was posted for and is dropped for any other.
 */
class PendingNotificationTarget {
    data class Pending(val target: NotificationTarget, val authUserId: String)

    private val _pending = MutableStateFlow<Pending?>(null)
    val pending: StateFlow<Pending?> = _pending.asStateFlow()

    fun set(target: NotificationTarget, authUserId: String) {
        _pending.value = Pending(target, authUserId)
    }

    /**
     * The target to open for [currentAuthUserId], the account a member was resolved for. Null leaves it
     * waiting, because nobody is resolved yet. Taken once: anything else clears it, including a tap for an
     * account that isn't this one.
     */
    fun consume(currentAuthUserId: String?): NotificationTarget? {
        val pending = _pending.value ?: return null
        if (currentAuthUserId == null) return null
        _pending.value = null
        return pending.target.takeIf { pending.authUserId == currentAuthUserId }
    }
}

/** The gate reaching its rejected state, for the notification lifecycle, which lives outside the auth feature. */
class GateRejections {
    private val _events = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val events: SharedFlow<Unit> = _events.asSharedFlow()

    fun rejected() {
        _events.tryEmit(Unit)
    }
}
