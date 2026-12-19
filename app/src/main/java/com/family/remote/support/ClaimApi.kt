package com.family.remote.support

import android.content.Context
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.CancellationException
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * v2 (Phase 7, T1 / B1 / ADR-07) — the Worker `/claim` client tier.
 *
 * The pairing redemption's trust moved server-side (rate-limited, hashed,
 * transactional); this object is the app's half of the contract. The error
 * code table is the frozen contract (NEW_BACKEND_ARCHITECTURE §5/§6):
 *
 *   404 not-found · 400 own-code · 401 wrong-token · 409 already-used /
 *   kind-conflict / race · 410 expired · 429 rate-limited.
 *
 * Fallback doctrine (W1 — MIGRATION_AND_COMPATIBILITY_PLAN §3): while BOTH
 * paths are alive, a worker that is UNREACHABLE or not configured falls back
 * to the proven client transaction; a worker that ANSWERED is authoritative
 * (its business verdicts never fall back — that would undo the B1 fix).
 *
 * Pure JVM test target: [errorToRes] (the error→message mapping).
 */
object ClaimApi {

    sealed class Result {
        /** Claimed server-side; [relationship] is the full view. */
        data class Claimed(val relationship: WorkerRelationship) : Result()

        /** Worker unreachable / not configured → use the client transaction. */
        object UseClientFallback : Result()

        /** Authoritative business rejection (never falls back). */
        data class Failure(val http: Int, val error: String) : Result()
    }

    /** The relationship fields the Worker returns on a successful claim. */
    data class WorkerRelationship(
        val id: String,
        val status: String,
        val kind: String,
        val helperUid: String,
        val helperEmail: String,
        val recipientUid: String,
        val recipientEmail: String,
        val recipientDeviceId: String,
        val recipientDeviceModel: String,
        val pairKey: String,
        val guestExpiresAtMillis: Long,
    )

    /** The /claim endpoint on the same Worker origin /notify lives on. */
    internal suspend fun endpoint(): String? {
        val notifyUrl = SessionPush.workerUrl() ?: return null
        val origin = URL(notifyUrl).run { "$protocol://$authority" }
        return "$origin/claim"
    }

    suspend fun claim(
        context: Context,
        user: FirebaseUser,
        invitationId: String,
        token: String,
    ): Result {
        val url = endpoint() ?: return Result.UseClientFallback
        val idToken = user.getIdToken(false)
            .awaitWithTimeout("getting the ID token for claim", 10_000L)
        val body = JSONObject()
            .put("invitationId", invitationId)
            .put("token", token)
            .put("email", UserIdentity.myPublicName(context, user))
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 8_000
            readTimeout = 8_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Authorization", "Bearer $idToken")
        }
        return try {
            conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val text = try {
                (if (code in 200..299) conn.inputStream else conn.errorStream)
                    ?.bufferedReader()?.use { it.readText() } ?: ""
            } catch (_: Exception) { "" }
            val j = try { JSONObject(text) } catch (_: Exception) { JSONObject() }
            when {
                code in 200..299 && j.optBoolean("ok") -> {
                    val rel = j.optJSONObject("relationship") ?: JSONObject()
                    val guestIso = rel.optString("guestExpiresAt").takeIf { it.isNotEmpty() }
                    Result.Claimed(
                        WorkerRelationship(
                            id = rel.optString("id"),
                            status = rel.optString("status", "ACTIVE"),
                            kind = rel.optString("kind", "family"),
                            helperUid = rel.optString("helperUid"),
                            helperEmail = rel.optString("helperEmail"),
                            recipientUid = rel.optString("recipientUid"),
                            recipientEmail = rel.optString("recipientEmail"),
                            recipientDeviceId = rel.optString("recipientDeviceId"),
                            recipientDeviceModel = rel.optString("recipientDeviceModel"),
                            pairKey = rel.optString("pairKey"),
                            guestExpiresAtMillis = guestIso
                                ?.let { runCatching { java.time.Instant.parse(it).toEpochMilli() }.getOrNull() }
                                ?: 0L,
                        )
                    )
                }
                // 404/400/401/409/410/429 are AUTHORITATIVE verdicts — surface them.
                code == 404 || code == 400 || code == 401 || code == 409 ||
                    code == 410 || code == 429 ->
                    Result.Failure(code, j.optString("error"))
                else -> Result.UseClientFallback // 5xx / odd gateway → W1 client net
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            Result.UseClientFallback // transport failure → W1 client net
        } finally {
            conn.disconnect()
        }
    }

    /**
     * Pure: the worker error code → the user-facing string resource.
     * null = no specific message (the caller shows the generic conflict line).
     */
    fun errorToRes(http: Int): Int? = when (http) {
        404 -> R.string.err_code_not_found
        400 -> R.string.err_own_code
        401 -> R.string.err_wrong_code
        409 -> R.string.err_already_used
        410 -> R.string.err_expired
        429 -> R.string.err_claim_rate
        else -> null
    }
}
