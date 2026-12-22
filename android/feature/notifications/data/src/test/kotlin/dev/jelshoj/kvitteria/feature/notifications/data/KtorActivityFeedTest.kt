/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package dev.jelshoj.kvitteria.feature.notifications.data

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import dev.jelshoj.kvitteria.core.data.network.ApiHttpClient
import dev.jelshoj.kvitteria.core.data.network.HttpClientFactory
import dev.jelshoj.kvitteria.core.domain.ApiError
import dev.jelshoj.kvitteria.core.domain.DataError
import dev.jelshoj.kvitteria.core.domain.Result
import dev.jelshoj.kvitteria.core.domain.receipt.ReconciliationState
import dev.jelshoj.kvitteria.core.domain.session.ServerSettings
import dev.jelshoj.kvitteria.feature.notifications.domain.Activity
import dev.jelshoj.kvitteria.feature.notifications.domain.ActivityFailure
import dev.jelshoj.kvitteria.feature.notifications.domain.ActivityReceipt
import dev.jelshoj.kvitteria.feature.notifications.domain.IntakeSource
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import java.io.IOException
import java.math.BigDecimal
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

class KtorActivityFeedTest {
    private class Server : ServerSettings {
        override val address: StateFlow<String?> = MutableStateFlow("http://server.test:8080")

        override suspend fun load(): String? = address.value

        override suspend fun save(address: String) = Unit
    }

    private val requests = mutableListOf<HttpRequestData>()
    private val json = headersOf(HttpHeaders.ContentType, "application/json")
    private val problem = headersOf(HttpHeaders.ContentType, "application/problem+json")

    private fun feed(status: HttpStatusCode, body: String, headers: io.ktor.http.Headers = json): KtorActivityFeed {
        val engine = MockEngine { request ->
            requests += request
            respond(body, status, headers)
        }
        return KtorActivityFeed(ApiHttpClient(HttpClientFactory.anonymous(engine, Server()).client))
    }

    private val answer = """
        {"cursor":"v1.639000000000000000",
         "receipts":[{"id":"r1","merchant":"Netto","grandTotal":284.50,"unassignedLines":4,"reconciliation":"Unreconciled"},
                     {"id":"r2","merchant":"Føtex","grandTotal":0.1,"unassignedLines":0,"reconciliation":"Reconciled"}],
         "receiptsOmitted":25,
         "failures":[{"intakeId":"i1","source":"Upload","subject":"","error":null},
                     {"intakeId":"i2","source":"Mail","subject":"Din kvittering fra Føtex","error":"boom"}],
         "failuresOmitted":0,
         "unassignedTotal":12}
    """.trimIndent()

    @Test
    fun `the cursor is passed through and the answer mapped`() = runTest {
        val result = feed(HttpStatusCode.OK, answer).read("v1.638000000000000000")

        val request = requests.single()
        assertThat(request.method).isEqualTo(HttpMethod.Get)
        assertThat(request.url.encodedPath).isEqualTo("/api/activity")
        assertThat(request.url.parameters["since"]).isEqualTo("v1.638000000000000000")
        assertThat(result).isEqualTo(
            Result.Success(
                Activity(
                    cursor = "v1.639000000000000000",
                    receipts = listOf(
                        ActivityReceipt("r1", "Netto", BigDecimal("284.50"), 4, ReconciliationState.Unreconciled),
                        ActivityReceipt("r2", "Føtex", BigDecimal("0.1"), 0, ReconciliationState.Reconciled),
                    ),
                    receiptsOmitted = 25,
                    failures = listOf(
                        ActivityFailure("i1", IntakeSource.Upload, "", null),
                        ActivityFailure("i2", IntakeSource.Mail, "Din kvittering fra Føtex", "boom"),
                    ),
                    failuresOmitted = 0,
                    unassignedTotal = 12,
                ),
            ),
        )
    }

    @Test
    fun `totals stay exact decimals`() = runTest {
        val result = feed(HttpStatusCode.OK, answer).read("v1.1") as Result.Success
        // 284.50 keeps its scale; through a Double it would come back as 284.5.
        assertThat(result.data.receipts[0].grandTotal.toPlainString()).isEqualTo("284.50")
        assertThat(result.data.receipts[1].grandTotal.toPlainString()).isEqualTo("0.1")
    }

    @Test
    fun `without a cursor no since is sent`() = runTest {
        feed(HttpStatusCode.OK, """{"cursor":"v1.5","receipts":[],"receiptsOmitted":0,"failures":[],"failuresOmitted":0,"unassignedTotal":0}""")
            .read(null)

        assertThat(requests.single().url.parameters["since"]).isNull()
    }

    @Test
    fun `an unknown source or state reads as unknown`() = runTest {
        val body = """
            {"cursor":"v1.5","receipts":[{"id":"r","merchant":"M","grandTotal":1,"unassignedLines":0,"reconciliation":"Later"}],
             "receiptsOmitted":0,"failures":[{"intakeId":"i","source":"Fax","subject":"s"}],"failuresOmitted":0,"unassignedTotal":0}
        """.trimIndent()
        val activity = (feed(HttpStatusCode.OK, body).read("v1.1") as Result.Success).data

        assertThat(activity.receipts.single().reconciliation).isEqualTo(ReconciliationState.Unknown)
        assertThat(activity.failures.single().source).isEqualTo(IntakeSource.Unknown)
    }

    @ParameterizedTest
    @CsvSource("400,BAD_REQUEST", "401,UNAUTHORIZED", "403,FORBIDDEN", "404,NOT_FOUND", "502,BAD_GATEWAY")
    fun `a failure maps to its api error`(status: Int, kind: DataError.Network) = runTest {
        val result = feed(HttpStatusCode.fromValue(status), """{"status":$status,"detail":"why"}""", problem).read("v1.1")
        assertThat(result).isEqualTo(Result.Error(ApiError(kind, "why")))
    }

    @Test
    fun `no connection is a network failure`() = runTest {
        val feed = KtorActivityFeed(ApiHttpClient(HttpClientFactory.anonymous(MockEngine { throw IOException("down") }, Server()).client))
        assertThat((feed.read("v1.1") as Result.Error).error.kind).isEqualTo(DataError.Network.NO_INTERNET)
    }
}
