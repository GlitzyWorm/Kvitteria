/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package dev.jelshoj.kvitteria.feature.notifications.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import dev.jelshoj.kvitteria.core.data.network.ApiHttpClient
import dev.jelshoj.kvitteria.core.data.network.safeCall
import dev.jelshoj.kvitteria.core.data.serialization.MoneySerializer
import dev.jelshoj.kvitteria.core.data.serialization.NamedEnumSerializer
import dev.jelshoj.kvitteria.core.data.serialization.ReconciliationStateSerializer
import dev.jelshoj.kvitteria.core.domain.ApiError
import dev.jelshoj.kvitteria.core.domain.Result
import dev.jelshoj.kvitteria.core.domain.map
import dev.jelshoj.kvitteria.core.domain.receipt.ReconciliationState
import dev.jelshoj.kvitteria.feature.notifications.domain.Activity
import dev.jelshoj.kvitteria.feature.notifications.domain.ActivityFailure
import dev.jelshoj.kvitteria.feature.notifications.domain.ActivityFeed
import dev.jelshoj.kvitteria.feature.notifications.domain.ActivityReceipt
import dev.jelshoj.kvitteria.feature.notifications.domain.IntakeSource
import dev.jelshoj.kvitteria.feature.notifications.domain.NotificationBinding
import dev.jelshoj.kvitteria.feature.notifications.domain.NotificationPrefs
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import java.math.BigDecimal
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import org.koin.core.module.dsl.bind
import org.koin.core.module.dsl.singleOf
import org.koin.dsl.module

object IntakeSourceSerializer : NamedEnumSerializer<IntakeSource>(
    "IntakeSource",
    IntakeSource.entries.toTypedArray(),
    IntakeSource.Unknown,
)

@Serializable
data class ActivityDto(
    val cursor: String,
    val receipts: List<ActivityReceiptDto>,
    val receiptsOmitted: Int,
    val failures: List<ActivityFailureDto>,
    val failuresOmitted: Int,
    val unassignedTotal: Int,
)

@Serializable
data class ActivityReceiptDto(
    val id: String,
    val merchant: String,
    @Serializable(with = MoneySerializer::class) val grandTotal: BigDecimal,
    val unassignedLines: Int,
    @Serializable(with = ReconciliationStateSerializer::class) val reconciliation: ReconciliationState,
)

@Serializable
data class ActivityFailureDto(
    val intakeId: String,
    @Serializable(with = IntakeSourceSerializer::class) val source: IntakeSource,
    val subject: String,
    val error: String? = null,
)

fun ActivityDto.toActivity() = Activity(
    cursor = cursor,
    receipts = receipts.map { ActivityReceipt(it.id, it.merchant, it.grandTotal, it.unassignedLines, it.reconciliation) },
    receiptsOmitted = receiptsOmitted,
    failures = failures.map { ActivityFailure(it.intakeId, it.source, it.subject, it.error) },
    failuresOmitted = failuresOmitted,
    unassignedTotal = unassignedTotal,
)

/** On the authenticated client: the check is an ordinary `/api` read, refreshing the token like any other. */
class KtorActivityFeed(private val api: ApiHttpClient) : ActivityFeed {
    override suspend fun read(since: String?): Result<Activity, ApiError> =
        safeCall<ActivityDto> {
            api.client.get("/api/activity") { since?.let { parameter("since", it) } }
        }.map { it.toActivity() }
}

/**
 * In the app's one preferences file, beside the session and the address. All three values are written in one
 * edit, so a binding can't tear into a cursor for one server and the address of another.
 */
class DataStoreNotificationPrefs(private val dataStore: DataStore<Preferences>) : NotificationPrefs {
    override suspend fun load(): NotificationBinding? {
        val prefs = dataStore.data.first()
        return NotificationBinding(
            cursor = prefs[CURSOR] ?: return null,
            address = prefs[ADDRESS] ?: return null,
            authUserId = prefs[AUTH_USER] ?: return null,
        )
    }

    override suspend fun save(binding: NotificationBinding) {
        dataStore.edit {
            it[CURSOR] = binding.cursor
            it[ADDRESS] = binding.address
            it[AUTH_USER] = binding.authUserId
        }
    }

    override suspend fun saveCursor(cursor: String) {
        dataStore.edit { if (it.contains(ADDRESS)) it[CURSOR] = cursor }
    }

    override suspend fun clear() {
        dataStore.edit {
            it.remove(CURSOR)
            it.remove(ADDRESS)
            it.remove(AUTH_USER)
        }
    }

    private companion object {
        val CURSOR = stringPreferencesKey("notifications_cursor")
        val ADDRESS = stringPreferencesKey("notifications_address")
        val AUTH_USER = stringPreferencesKey("notifications_auth_user")
    }
}

val notificationsDataModule = module {
    singleOf(::KtorActivityFeed) { bind<ActivityFeed>() }
    singleOf(::DataStoreNotificationPrefs) { bind<NotificationPrefs>() }
}
