/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package dev.jelshoj.kvitteria.feature.notifications.presentation

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNull
import assertk.assertions.single
import dev.jelshoj.kvitteria.core.domain.receipt.ReconciliationState
import dev.jelshoj.kvitteria.feature.notifications.domain.Activity
import dev.jelshoj.kvitteria.feature.notifications.domain.ActivityFailure
import dev.jelshoj.kvitteria.feature.notifications.domain.ActivityReceipt
import dev.jelshoj.kvitteria.feature.notifications.domain.IntakeSource
import dev.jelshoj.kvitteria.feature.notifications.domain.NotificationTarget
import java.math.BigDecimal
import org.junit.jupiter.api.Test

class NotificationPlannerTest {
    private fun receipt(
        id: String = "r1",
        merchant: String = "Netto",
        total: String = "284.50",
        unassigned: Int = 4,
        state: ReconciliationState = ReconciliationState.Reconciled,
    ) = ActivityReceipt(id, merchant, BigDecimal(total), unassigned, state)

    private fun activity(
        receipts: List<ActivityReceipt> = emptyList(),
        receiptsOmitted: Int = 0,
        failures: List<ActivityFailure> = emptyList(),
        failuresOmitted: Int = 0,
        unassignedTotal: Int = 0,
    ) = Activity("v1.1", receipts, receiptsOmitted, failures, failuresOmitted, unassignedTotal)

    @Test
    fun `nothing new plans nothing`() {
        assertThat(NotificationPlanner.plan(activity())).isEmpty()
    }

    @Test
    fun `a receipt with lines to sort names the merchant, the amount and the count, and opens Sort`() {
        val planned = NotificationPlanner.plan(activity(listOf(receipt()), unassignedTotal = 4)).single()

        assertThat(planned.channel).isEqualTo(NotifyChannel.Receipts)
        assertThat(planned.tag).isEqualTo("r1")
        assertThat(planned.id).isEqualTo(NotificationPlanner.RECEIPT_ID)
        assertThat(planned.title).isEqualTo(NotifyText.Raw("Netto"))
        assertThat(planned.body).isEqualTo(NotifyText.Plural(R.plurals.receipt_body_to_sort, 4, listOf("284,50 kr", 4)))
        assertThat(planned.target).isEqualTo(NotificationTarget.Sort)
        assertThat(planned.summary).isFalse()
    }

    @Test
    fun `a receipt sorted entirely by aliases has no count and opens the receipt`() {
        val planned = NotificationPlanner.plan(activity(listOf(receipt(unassigned = 0)))).single()

        assertThat(planned.body).isEqualTo(NotifyText.Raw("284,50 kr"))
        assertThat(planned.target).isEqualTo(NotificationTarget.Receipt("r1"))
    }

    @Test
    fun `an accepted difference is ordinary news`() {
        val planned = NotificationPlanner.plan(activity(listOf(receipt(state = ReconciliationState.Accepted)))).single()
        assertThat(planned.channel).isEqualTo(NotifyChannel.Receipts)
    }

    @Test
    fun `an unreconciled receipt goes to problems only, and opens the receipt`() {
        val planned = NotificationPlanner.plan(activity(listOf(receipt(state = ReconciliationState.Unreconciled)))).single()

        assertThat(planned.channel).isEqualTo(NotifyChannel.Problems)
        assertThat(planned.title).isEqualTo(NotifyText.Raw("Netto"))
        assertThat(planned.body).isEqualTo(NotifyText.Res(R.string.receipt_mismatch, listOf("284,50 kr")))
        assertThat(planned.target).isEqualTo(NotificationTarget.Receipt("r1"))
    }

    @Test
    fun `a failed mail shows its subject and opens the failures`() {
        val failure = ActivityFailure("i1", IntakeSource.Mail, "Din kvittering fra Føtex", "boom")
        val planned = NotificationPlanner.plan(activity(failures = listOf(failure))).single()

        assertThat(planned.channel).isEqualTo(NotifyChannel.Problems)
        assertThat(planned.tag).isEqualTo("i1")
        assertThat(planned.id).isEqualTo(NotificationPlanner.FAILURE_ID)
        assertThat(planned.title).isEqualTo(NotifyText.Raw("Din kvittering fra Føtex"))
        assertThat(planned.body).isEqualTo(NotifyText.Res(R.string.failure_body))
        assertThat(planned.target).isEqualTo(NotificationTarget.Failures)
    }

    @Test
    fun `a failed upload is labelled by the app, as is a mail without a subject`() {
        val planned = NotificationPlanner.plan(
            activity(
                failures = listOf(
                    ActivityFailure("i1", IntakeSource.Upload, "", null),
                    ActivityFailure("i2", IntakeSource.Mail, " ", null),
                ),
            ),
        )

        assertThat(planned.take(2).map { it.title }).containsExactly(
            NotifyText.Res(R.string.failure_upload_label),
            NotifyText.Res(R.string.failure_mail_label),
        )
    }

    @Test
    fun `several receipts are grouped under a summary with the household's lines to sort`() {
        val planned = NotificationPlanner.plan(
            activity(listOf(receipt("a"), receipt("b"), receipt("c", unassigned = 0)), unassignedTotal = 12),
        )

        assertThat(planned.map { it.tag }).containsExactly("a", "b", "c", null)
        val summary = planned.last()
        assertThat(summary.summary).isEqualTo(true)
        assertThat(summary.grouped).isEqualTo(true)
        assertThat(summary.id).isEqualTo(NotifyChannel.Receipts.summaryId)
        assertThat(summary.title).isEqualTo(NotifyText.Plural(R.plurals.summary_receipts, 3))
        assertThat(summary.body).isEqualTo(NotifyText.Plural(R.plurals.summary_lines, 12))
        assertThat(summary.target).isEqualTo(NotificationTarget.Sort)
    }

    @Test
    fun `a summary with nothing left to sort has no line count and opens the receipts`() {
        val summary = NotificationPlanner.plan(activity(listOf(receipt("a", unassigned = 0), receipt("b", unassigned = 0)))).last()

        assertThat(summary.body).isNull()
        assertThat(summary.target).isEqualTo(NotificationTarget.Receipts)
    }

    @Test
    fun `left out receipts and failures are counted in the summaries`() {
        val receipts = (1..20).map { receipt("r$it") }
        val failures = listOf(ActivityFailure("i1", IntakeSource.Mail, "s", null))
        val planned = NotificationPlanner.plan(activity(receipts, receiptsOmitted = 25, failures = failures, failuresOmitted = 2, unassignedTotal = 80))

        val summaries = planned.filter { it.summary }
        assertThat(summaries.map { it.title }).containsExactly(
            NotifyText.Plural(R.plurals.summary_receipts, 45),
            NotifyText.Plural(R.plurals.summary_problems, 3),
        )
    }

    @Test
    fun `one item on a channel needs no summary`() {
        val planned = NotificationPlanner.plan(
            activity(
                listOf(receipt("a"), receipt("b", state = ReconciliationState.Unreconciled)),
                unassignedTotal = 8,
            ),
        )

        assertThat(planned.filter { it.summary }).isEmpty()
        assertThat(planned.map { it.channel }).containsExactly(NotifyChannel.Receipts, NotifyChannel.Problems)
    }

    @Test
    fun `a channel whose only news was left out posts its summary standing alone`() {
        val shown = (1..20).map { receipt("r$it", state = ReconciliationState.Unreconciled) }
        val planned = NotificationPlanner.plan(activity(shown, receiptsOmitted = 3))

        assertThat(planned.filter { it.channel == NotifyChannel.Receipts }).single().given {
            assertThat(it.summary).isEqualTo(true)
            assertThat(it.grouped).isFalse()
            assertThat(it.title).isEqualTo(NotifyText.Plural(R.plurals.summary_receipts, 3))
        }
    }
}
