/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package dev.jelshoj.kvitteria.feature.notifications.presentation

import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import dev.jelshoj.kvitteria.core.domain.receipt.ReconciliationState
import dev.jelshoj.kvitteria.core.presentation.KrFormat
import dev.jelshoj.kvitteria.feature.notifications.domain.Activity
import dev.jelshoj.kvitteria.feature.notifications.domain.ActivityFailure
import dev.jelshoj.kvitteria.feature.notifications.domain.ActivityReceipt
import dev.jelshoj.kvitteria.feature.notifications.domain.IntakeSource
import dev.jelshoj.kvitteria.feature.notifications.domain.NotificationTarget

/** The two channels. A member mutes either in Android's settings, so each kind of news has its own. */
enum class NotifyChannel(val id: String, val groupKey: String, val summaryId: Int) {
    Receipts("receipts", "dev.jelshoj.kvitteria.receipts", 100),
    Problems("problems", "dev.jelshoj.kvitteria.problems", 101),
}

/** Text that is resolved only when it is posted, so the planner stays free of a `Context`. */
sealed interface NotifyText {
    /** Household data and amounts: shown as they are, never translated. */
    data class Raw(val value: String) : NotifyText

    data class Res(@param:StringRes val id: Int, val args: List<Any> = emptyList()) : NotifyText

    data class Plural(@param:PluralsRes val id: Int, val count: Int, val args: List<Any> = listOf(count)) : NotifyText
}

/**
 * One notification to post. [tag] and [id] together are its identity: a receipt or intake id as the tag,
 * so a check that is repeated after a crash replaces what it posted rather than adding to it. A summary
 * has no tag and its channel's fixed id, so a newer one replaces the older.
 */
data class PlannedNotification(
    val channel: NotifyChannel,
    val tag: String?,
    val id: Int,
    val title: NotifyText,
    val body: NotifyText?,
    val target: NotificationTarget,
    val summary: Boolean = false,
    /** False for a summary whose channel has no item of its own, which is then posted standing alone. */
    val grouped: Boolean = true,
)

/** What one check announces. The text decisions all live here, apart from Android, so they can be tested. */
object NotificationPlanner {
    const val RECEIPT_ID = 1
    const val FAILURE_ID = 2

    fun plan(activity: Activity): List<PlannedNotification> {
        val receipts = mutableListOf<PlannedNotification>()
        val problems = mutableListOf<PlannedNotification>()

        activity.receipts.forEach { receipt ->
            if (receipt.reconciliation == ReconciliationState.Unreconciled) problems += mismatch(receipt) else receipts += stored(receipt)
        }
        activity.failures.forEach { problems += failure(it) }

        // A tap on any summary leads to the work: Sortér while lines wait, Kvitteringer otherwise.
        val summaryTarget = if (activity.unassignedTotal > 0) NotificationTarget.Sort else NotificationTarget.Receipts
        val lines = activity.unassignedTotal.takeIf { it > 0 }?.let { NotifyText.Plural(R.plurals.summary_lines, it) }

        val receiptCount = receipts.size + activity.receiptsOmitted
        val problemCount = problems.size + activity.failuresOmitted

        return buildList {
            addAll(receipts)
            if (receiptCount > 1) {
                add(summary(NotifyChannel.Receipts, NotifyText.Plural(R.plurals.summary_receipts, receiptCount), lines, summaryTarget, receipts.isNotEmpty()))
            }
            addAll(problems)
            if (problemCount > 1) {
                add(summary(NotifyChannel.Problems, NotifyText.Plural(R.plurals.summary_problems, problemCount), null, summaryTarget, problems.isNotEmpty()))
            }
        }
    }

    private fun stored(receipt: ActivityReceipt): PlannedNotification {
        val amount = KrFormat.amount(receipt.grandTotal)
        val toSort = receipt.unassignedLines
        return PlannedNotification(
            channel = NotifyChannel.Receipts,
            tag = receipt.id,
            id = RECEIPT_ID,
            title = NotifyText.Raw(receipt.merchant),
            body = if (toSort > 0) NotifyText.Plural(R.plurals.receipt_body_to_sort, toSort, listOf(amount, toSort)) else NotifyText.Raw(amount),
            target = if (toSort > 0) NotificationTarget.Sort else NotificationTarget.Receipt(receipt.id),
        )
    }

    private fun mismatch(receipt: ActivityReceipt) = PlannedNotification(
        channel = NotifyChannel.Problems,
        tag = receipt.id,
        id = RECEIPT_ID,
        title = NotifyText.Raw(receipt.merchant),
        body = NotifyText.Res(R.string.receipt_mismatch, listOf(KrFormat.amount(receipt.grandTotal))),
        target = NotificationTarget.Receipt(receipt.id),
    )

    private fun failure(failure: ActivityFailure) = PlannedNotification(
        channel = NotifyChannel.Problems,
        tag = failure.intakeId,
        id = FAILURE_ID,
        title = label(failure),
        body = NotifyText.Res(R.string.failure_body),
        target = NotificationTarget.Failures,
    )

    /** An upload has no subject, so the app names it in its own language. */
    private fun label(failure: ActivityFailure): NotifyText = when {
        failure.source == IntakeSource.Upload -> NotifyText.Res(R.string.failure_upload_label)
        failure.subject.isBlank() -> NotifyText.Res(R.string.failure_mail_label)
        else -> NotifyText.Raw(failure.subject)
    }

    private fun summary(channel: NotifyChannel, title: NotifyText, body: NotifyText?, target: NotificationTarget, grouped: Boolean) =
        PlannedNotification(
            channel = channel,
            tag = null,
            id = channel.summaryId,
            title = title,
            body = body,
            target = target,
            summary = true,
            grouped = grouped,
        )
}
