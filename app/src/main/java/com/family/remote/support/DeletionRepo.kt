package com.family.remote.support

import android.content.Context
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.CancellationException
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * v2 (Phase 6, T5 / B13) — the account-deletion client tier.
 *
 * The Worker owns the cascade (ADR-13); the client only manages the MARKER:
 * request (typed "DELETE" — the Worker re-checks the literal), cancel
 * (pre-cascade only). The 24-hour grace window is enforced server-side;
 * [requestDeletion] returns its end so the Settings screen can show the
 * honest schedule, and [readPending] re-derives the pending state from the
 * user doc's `deletionRequestedAt` field (a self-read the rules allow —
 * one bounded read, only while the Account section is open).
 *
 * HTTP shape mirrors SessionPush.notifyBlocking (same Worker deployment,
 * same ID-token authorization, same bounded timeouts; the config/notify
 * {url} origin is reused — no new config doc, no new secret in the APK).
 */
object DeletionRepo {

    /** The typed-confirmation literal (matches the Worker's check). */
    const val CONFIRM_LITERAL = "DELETE"

    sealed class Outcome {
        /** Marker written; the grace window ends at [graceUntilMillis]. */
        data class Requested(val graceUntilMillis: Long) : Outcome()

        /** Marker removed — nothing happened (pre-cascade only). */
        object Cancelled : Outcome()

        /** Honest failure with a displayable message. */
        data class Failed(val message: String) : Outcome()
    }

    /** The /deleteAccount URL on the same Worker origin /notify lives on. */
    internal suspend fun endpoint(): String? {
        val notifyUrl = SessionPush.workerUrl() ?: return null
        val origin = URL(notifyUrl).run { "$protocol://$authority" }
        return "$origin/deleteAccount"
    }

    suspend fun requestDeletion(confirm: String): Outcome {
        if (confirm.trim().uppercase() != CONFIRM_LITERAL) {
            return Outcome.Failed("confirmation-required")
        }
        val user = FirebaseAuth.getInstance().currentUser
            ?: return Outcome.Failed("not-signed-in")
        return call { body.put("action", "request").put("confirm", confirm) }
    }

    suspend fun cancelDeletion(): Outcome {
        FirebaseAuth.getInstance().currentUser
            ?: return Outcome.Failed("not-signed-in")
        return call { body.put("action", "cancel") }
    }

    private suspend fun call(fill: (JSONObject) -> JSONObject): Outcome {
        val url = endpoint() ?: return Outcome.Failed("worker-not-configured")
        val idToken = user().getIdToken(false)
            .awaitWithTimeout("getting the ID token for deletion", 10_000L)
        val body = fill(JSONObject())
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
            when (conn.responseCode) {
                in 200..299 -> {
                    val text = conn.inputStream.bufferedReader().use { it.readText() }
                    val j = try { JSONObject(text) } catch (_: Exception) { JSONObject() }
                    if (j.optBoolean("cancelled")) Outcome.Cancelled
                    else Outcome.Requested(
                        // graceUntil ISO → millis; the Worker also carries the hours.
                        (j.optString("graceUntil").ifEmpty { null }
                            ?.let { runCatching { java.time.Instant.parse(it).toEpochMilli() }.getOrNull() }
                            ?: (System.currentTimeMillis() + 24 * 60 * 60 * 1000L))
                    )
                }
                409 -> Outcome.Failed(justError(conn))
                else -> Outcome.Failed("HTTP ${conn.responseCode}")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Outcome.Failed(e.message ?: "network")
        } finally {
            conn.disconnect()
        }
    }

    private fun justError(conn: HttpURLConnection): String {
        return try {
            conn.errorStream?.bufferedReader()?.use { it.readText() }?.let {
                try { JSONObject(it).optString("error") } catch (_: Exception) { it.take(80) }
            } ?: "conflict"
        } catch (_: Exception) {
            "conflict"
        }
    }

    private fun user() = FirebaseAuth.getInstance().currentUser!!

    /**
     * Re-derive the pending state (grace end) from the user doc — one
     * bounded self-read; the field is Worker-written, client-never (the
     * rules' hasOnly list excludes it — probe N5).
     */
    suspend fun readPending(context: Context): Long? {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return null
        return try {
            val snap = Fb.db.collection("users").document(uid)
                .get()
                .awaitWithTimeout("reading the deletion marker", 5_000L)
            snap.getTimestamp("deletionRequestedAt")?.toDate()?.time
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null // offline/permission hiccup — the schedule is simply unknown
        }
    }
}
