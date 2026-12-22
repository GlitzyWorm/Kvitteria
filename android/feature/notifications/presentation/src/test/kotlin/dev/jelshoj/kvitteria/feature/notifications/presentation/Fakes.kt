/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package dev.jelshoj.kvitteria.feature.notifications.presentation

import dev.jelshoj.kvitteria.core.domain.ApiError
import dev.jelshoj.kvitteria.core.domain.EmptyResult
import dev.jelshoj.kvitteria.core.domain.Result
import dev.jelshoj.kvitteria.core.domain.member.CurrentMember
import dev.jelshoj.kvitteria.core.domain.session.ServerSettings
import dev.jelshoj.kvitteria.core.domain.session.SessionManager
import dev.jelshoj.kvitteria.core.domain.session.SessionState
import dev.jelshoj.kvitteria.core.domain.session.StoredSession
import dev.jelshoj.kvitteria.feature.notifications.domain.Activity
import dev.jelshoj.kvitteria.feature.notifications.domain.ActivityFeed
import dev.jelshoj.kvitteria.feature.notifications.domain.EnableError
import dev.jelshoj.kvitteria.feature.notifications.domain.NotificationBinding
import dev.jelshoj.kvitteria.feature.notifications.domain.NotificationPrefs
import dev.jelshoj.kvitteria.feature.notifications.domain.NotificationState
import dev.jelshoj.kvitteria.feature.notifications.domain.Notifications
import java.time.Instant
import java.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow

const val ADDRESS = "http://server.test:8080"

/** A session whose access token is a JWT with [authUserId] as its subject. */
fun sessionFor(authUserId: String): StoredSession {
    val encoder = Base64.getUrlEncoder().withoutPadding()
    val token = "${encoder.encodeToString("{}".toByteArray())}.${encoder.encodeToString("""{"sub":"$authUserId"}""".toByteArray())}.s"
    return StoredSession(token, "refresh-$authUserId", Instant.parse("2030-01-01T00:00:00Z"), "$authUserId@household.dk")
}

class FakeSessions(initial: StoredSession? = null, private val stored: StoredSession? = initial) : SessionManager {
    override val session = MutableStateFlow(initial)
    override val member = MutableStateFlow<CurrentMember?>(null)
    var loads = 0

    override suspend fun load(): StoredSession? {
        loads++
        session.value = stored
        return stored
    }

    override suspend fun adopt(session: StoredSession) {
        this.session.value = session
    }

    override fun setMember(member: CurrentMember?) {
        this.member.value = member
    }

    override suspend fun ensureFresh(): SessionState = session.value?.let(SessionState::Active) ?: SessionState.Ended

    override suspend fun refresh(spentAccessToken: String): SessionState = ensureFresh()

    override suspend fun signOut() = clear()

    override suspend fun clear() {
        session.value = null
    }
}

class FakeSettings(initial: String? = ADDRESS, private val stored: String? = initial) : ServerSettings {
    override val address = MutableStateFlow(initial)

    override suspend fun load(): String? {
        address.value = stored
        return stored
    }

    override suspend fun save(address: String) {
        this.address.value = address
    }
}

class FakeFeed(var answer: Result<Activity, ApiError>) : ActivityFeed {
    val asked = mutableListOf<String?>()

    override suspend fun read(since: String?): Result<Activity, ApiError> {
        asked += since
        return answer
    }
}

class FakePrefs(var binding: NotificationBinding? = null) : NotificationPrefs {
    /** Runs inside the first load after it's set, to change things while a request is out. */
    var duringNextLoad: (() -> Unit)? = null
    var loads = 0

    override suspend fun load(): NotificationBinding? {
        loads++
        if (loads > 1) duringNextLoad?.invoke()?.also { duringNextLoad = null }
        return binding
    }

    override suspend fun save(binding: NotificationBinding) {
        this.binding = binding
    }

    override suspend fun saveCursor(cursor: String) {
        binding = binding?.copy(cursor = cursor)
    }

    override suspend fun clear() {
        binding = null
    }
}

class FakePoster(var allowed: Boolean = true) : NotificationPoster {
    val posted = mutableListOf<Pair<List<PlannedNotification>, String>>()
    var cancelled = 0

    /** What the stored cursor was at the moment of posting, to prove the order. */
    var cursorWhenPosted: String? = null
    var prefs: FakePrefs? = null

    override fun canPost() = allowed

    override fun post(plan: List<PlannedNotification>, authUserId: String) {
        cursorWhenPosted = prefs?.binding?.cursor
        posted += plan to authUserId
    }

    override fun cancelAll() {
        cancelled++
    }
}

class FakeScheduler : CheckScheduler {
    var scheduled = 0
    var cancelled = 0

    override fun schedule() {
        scheduled++
    }

    override fun cancel() {
        cancelled++
    }
}

class FakeNotifications : Notifications {
    override val state = MutableStateFlow(NotificationState.On)
    val disabled = mutableListOf<Boolean>()

    override suspend fun refreshState() = Unit

    override suspend fun enable(): EmptyResult<EnableError> = Result.Success(Unit)

    override suspend fun disable(forget: Boolean) {
        disabled += forget
    }

    override fun onPermissionDenied() = Unit
}
