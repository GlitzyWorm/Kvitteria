/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package dev.jelshoj.kvitteria.feature.notifications.domain

import dev.jelshoj.kvitteria.core.domain.ApiError
import dev.jelshoj.kvitteria.core.domain.EmptyResult
import dev.jelshoj.kvitteria.core.domain.Error
import dev.jelshoj.kvitteria.core.domain.Result
import dev.jelshoj.kvitteria.core.domain.receipt.ReconciliationState
import java.math.BigDecimal
import kotlinx.coroutines.flow.StateFlow

/** Where an intake came from. The app writes its own label for an upload, so it is sent as a name. */
enum class IntakeSource { Mail, Upload, Unknown }

/** A receipt stored since the cursor, as `GET /api/activity` describes it. */
data class ActivityReceipt(
    val id: String,
    val merchant: String,
    val grandTotal: BigDecimal,
    val unassignedLines: Int,
    val reconciliation: ReconciliationState,
)

/** An intake that failed since the cursor and is still failed. An upload's [subject] is empty. */
data class ActivityFailure(
    val intakeId: String,
    val source: IntakeSource,
    val subject: String,
    val error: String?,
)

/**
 * What the pipeline produced since a cursor. Each list is the newest 20 at most, with how many were left
 * out, and [cursor] passes those too.
 */
data class Activity(
    val cursor: String,
    val receipts: List<ActivityReceipt>,
    val receiptsOmitted: Int,
    val failures: List<ActivityFailure>,
    val failuresOmitted: Int,
    val unassignedTotal: Int,
)

interface ActivityFeed {
    /** Null asks for a cursor for the present and nothing else, which is how listening starts. */
    suspend fun read(since: String?): Result<Activity, ApiError>
}

/**
 * The stored part of notifications being on: where the next check continues from, and which server and
 * account that cursor belongs to. Its presence is what "enabled" means, so there's no flag to disagree
 * with it.
 */
data class NotificationBinding(
    val cursor: String,
    val address: String,
    val authUserId: String,
)

/** Kept per installation, so each phone keeps its own place. */
interface NotificationPrefs {
    /** Null while notifications are off. */
    suspend fun load(): NotificationBinding?

    suspend fun save(binding: NotificationBinding)

    /** Moves the cursor of the stored binding. Does nothing once notifications are off, so a late check can't turn them back on. */
    suspend fun saveCursor(cursor: String)

    suspend fun clear()
}

/** What Konto shows. [Blocked] means Android won't let the app post, whatever the switch says. */
enum class NotificationState { Off, On, Blocked }

sealed interface EnableError : Error {
    /** No session, or no server: nothing to bind a cursor to. */
    data object NotSignedIn : EnableError

    /** Android doesn't allow the app to post. */
    data object Blocked : EnableError

    /** A 404 on `/api/activity`: the server predates it. */
    data object ServerTooOld : EnableError

    data class Failed(val error: ApiError) : EnableError
}

interface Notifications {
    val state: StateFlow<NotificationState>

    /** Reads the switch and Android's permission again, so a change in the system settings shows up. */
    suspend fun refreshState()

    /**
     * Takes a fresh cursor, stores it with the current server and account, and starts the background
     * check. On any failure nothing is stored and the switch stays off.
     */
    suspend fun enable(): EmptyResult<EnableError>

    /**
     * Stops the check and forgets the cursor. [forget] also removes what was posted, which is what signing out
     * and changing server need; turning the switch off leaves it for the member to dismiss.
     */
    suspend fun disable(forget: Boolean)

    /** The permission request was refused, so Konto can say where to change that. */
    fun onPermissionDenied()
}

/** Where a tap on a notification leads, once the app is through the gate. Routes still carry ids only. */
sealed interface NotificationTarget {
    data object Sort : NotificationTarget

    data class Receipt(val id: String) : NotificationTarget

    data object Failures : NotificationTarget

    data object Receipts : NotificationTarget

    /** The kind and id as they travel in an intent's extras. */
    fun encode(): Pair<String, String?> = when (this) {
        Sort -> "sort" to null
        is Receipt -> "receipt" to id
        Failures -> "failures" to null
        Receipts -> "receipts" to null
    }

    companion object {
        fun decode(kind: String?, id: String?): NotificationTarget? = when (kind) {
            "sort" -> Sort
            "receipt" -> id?.takeIf { it.isNotEmpty() }?.let(::Receipt)
            "failures" -> Failures
            "receipts" -> Receipts
            else -> null
        }
    }
}
