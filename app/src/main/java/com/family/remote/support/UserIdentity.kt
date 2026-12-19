package com.family.remote.support

import android.content.Context
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.tasks.await

/**
 * Manages the user's private-friendly public display username so personal
 * Gmail addresses are never exposed to other users on linked phones.
 *
 * Precedence for showing another person's name:
 *   1. Local nickname set by this user ([Nicknames.get])
 *   2. Counterpart's chosen username (if stored / non-email)
 *   3. Device model fallback (when available)
 *   4. Generic localized fallback ("Member" / "সদস্য")
 *
 * Raw email addresses are intentionally never returned to other users.
 */
object UserIdentity {

    private const val PREFS = "user_identity"
    private const val KEY_USERNAME = "username"

    fun getLocalUsername(context: Context): String? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_USERNAME, null)
            ?.trim()
            ?.takeIf { it.isNotEmpty() && !it.contains('@') }

    fun setLocalUsername(context: Context, name: String) {
        val cleaned = name.trim()
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_USERNAME, cleaned)
            .apply()
    }

    fun clearLocal(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .apply()
    }

    /**
     * Best safe label for THIS signed-in user (never leaks raw `@gmail.com`).
     */
    fun myPublicName(context: Context, user: FirebaseUser?): String {
        getLocalUsername(context)?.let { return it }
        user?.displayName?.trim()?.takeIf { it.isNotEmpty() && !it.contains('@') }?.let { return it }
        user?.email?.substringBefore('@')?.trim()?.takeIf { it.isNotEmpty() }?.let { return maskHandle(it) }
        return context.getString(R.string.shell_member)
    }

    /**
     * Persist the chosen username locally, on Firebase Auth profile, and in
     * `users/{uid}` (strictly within the allowed schema fields).
     */
    suspend fun saveUsername(context: Context, user: FirebaseUser, rawName: String): String {
        val cleaned = rawName.trim().replace(Regex("\\s+"), " ").take(40)
        setLocalUsername(context, cleaned)
        user.updateProfile(
            UserProfileChangeRequest.Builder()
                .setDisplayName(cleaned)
                .build()
        ).await()
        runCatching {
            Fb.db.collection("users").document(user.uid)
                .set(
                    mapOf(
                        "displayName" to cleaned,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                    SetOptions.merge(),
                )
                .awaitWithTimeout("updating username")
        }
        return cleaned
    }

    /**
     * Returns a privacy-safe label for any raw string that might be an email.
     * Raw email addresses are NEVER returned verbatim to other users.
     */
    fun sanitizeCounterpart(raw: String?, deviceModel: String? = null, fallback: String): String {
        val candidate = raw?.trim().orEmpty()
        if (candidate.isNotEmpty() && !candidate.contains('@')) {
            return candidate
        }
        val model = deviceModel?.trim().orEmpty()
        if (model.isNotEmpty()) {
            return model
        }
        return fallback
    }

    /**
     * Masks an email address for the owner's own private Settings screen
     * (e.g., `ba***@gmail.com`).
     */
    fun maskEmail(email: String?): String {
        val trimmed = email?.trim().orEmpty()
        val at = trimmed.indexOf('@')
        if (at <= 0) return ""
        val local = trimmed.substring(0, at)
        val domain = trimmed.substring(at)
        val visible = local.take(2)
        return "$visible•••$domain"
    }

    private fun maskHandle(localPart: String): String =
        if (localPart.length <= 3) localPart else localPart.take(3) + "•••"
}
