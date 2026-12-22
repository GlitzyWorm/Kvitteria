/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package dev.jelshoj.kvitteria.core.domain.session

import java.time.Duration
import java.time.Instant
import java.util.Base64
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

/**
 * The part of a GoTrue session worth keeping between launches.
 *
 * [refreshToken] is single-use: GoTrue rotates it on every refresh with a ten-second reuse interval, so
 * two concurrent refreshes spend the session. [email] travels with it so the rejected state can name
 * the address that was refused.
 */
data class StoredSession(
    val accessToken: String,
    val refreshToken: String,
    val expiresAt: Instant,
    val email: String,
) {
    fun isExpiring(now: Instant, skew: Duration = REFRESH_SKEW): Boolean =
        Duration.between(now, expiresAt) <= skew

    /**
     * The identity provider's id for this account, the access token's `sub`. Read from the token rather than
     * stored beside it, so sessions saved before it mattered have it too, and a refresh can't change it. Null
     * for a token that isn't a readable JWT. The signature isn't checked: the server does that.
     */
    val authUserId: String? get() = subjectOf(accessToken)

    companion object {
        /**
         * How early a token counts as spent. A request starting inside this window would very likely
         * arrive after expiry, and a proactive refresh is cheaper than a 401 and a retry.
         */
        val REFRESH_SKEW: Duration = Duration.ofSeconds(60)

        private fun subjectOf(jwt: String): String? {
            val payload = jwt.split('.').takeIf { it.size == 3 }?.get(1) ?: return null
            return try {
                val json = String(Base64.getUrlDecoder().decode(payload.trimEnd('=')), Charsets.UTF_8)
                val sub = Json.parseToJsonElement(json).jsonObject["sub"] as? JsonPrimitive
                sub?.takeIf { it.isString }?.content?.takeIf { it.isNotEmpty() }
            } catch (_: IllegalArgumentException) {
                // Not base64url, or not JSON, which kotlinx reports as a subclass of this.
                null
            }
        }

        /**
         * Builds a session from a GoTrue token response. [expiresAt] wins because it comes from the
         * server's clock. The relative form is only correct at the moment the response is read, and a
         * response with neither is already spent, which sends it straight to a refresh.
         */
        fun fromTokenResponse(
            accessToken: String,
            refreshToken: String,
            expiresAt: Long?,
            expiresIn: Long?,
            email: String,
            now: Instant,
        ): StoredSession = StoredSession(
            accessToken = accessToken,
            refreshToken = refreshToken,
            expiresAt = expiresAt?.let(Instant::ofEpochSecond) ?: now.plusSeconds(expiresIn ?: 0),
            email = email,
        )
    }
}
