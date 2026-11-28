package com.family.remote.support.ui.onboarding

import android.content.Context
import com.family.remote.support.ui.nav.AppRoutes
import com.family.remote.support.ui.DensityPrefBus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * v2 (Phase 5, ADR-04 — F1's fix) — the first-launch journey state.
 *
 * The audit's F1: no Welcome/role/permission-priming existed; a brand-new
 * user landed on an empty Home with zero guidance. The onboarding layer is
 * deliberately THREE taps, once:
 *
 *   WELCOME (3 value slides + language selector — Bangla default, ZERO
 *   Android permissions asked; the permission matrix doctrine is untouched)
 *   → ROLE ("Who will you mostly be?" — sets Home emphasis + the density
 *   tier ONLY; it NEVER changes what is allowed — pairing, consent and
 *   scopes stay exactly the per-instance grants they already are)
 *   → HOME (flag set; every later launch goes straight there).
 *
 * The flag/role live in SharedPreferences (local, survives process death,
 * zero Firestore). `startRoute` and `roleToDefaultTier` are PURE (JVM tests);
 * the Context-touching [OnboardingBus] is the persistence shell around them.
 */
object Onboarding {

    /** Where a cold start lands: returning users go straight HOME. */
    fun startRoute(completed: Boolean): String =
        if (completed) AppRoutes.HOME else AppRoutes.ONBOARDING_WELCOME

    /**
     * The role's ONLY effect: the default density tier (B+'s two-tier
     * system). "Supported person" → the senior tier (18 sp body / 64 dp
     * targets); "Supporting family" → the standard tier; skip/null/unknown
     * keeps the SENIOR default (the product's binding constraint — the
     * elder persona is who the app defaults to, never silently downgraded).
     * Both remain a Settings toggle away — nothing is locked.
     */
    fun roleToDefaultTier(role: String?): DensityPrefBus.Tier =
        if (role == ROLE_SUPPORTING) DensityPrefBus.Tier.STANDARD else DensityPrefBus.Tier.SENIOR

    const val ROLE_SUPPORTED = "supported"
    const val ROLE_SUPPORTING = "supporting"
}

/** The persisted completion flag + chosen role emphasis. */
object OnboardingBus {

    private const val PREFS = "onboarding_pref"
    private const val KEY_DONE = "done"
    private const val KEY_ROLE = "role"

    private val _done = MutableStateFlow(false)

    /** The live completion state (seeds from the persisted value). */
    val done: StateFlow<Boolean> = _done.asStateFlow()

    /** The persisted flag (defensive: absent = not done). */
    fun isDone(context: Context): Boolean {
        val done = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_DONE, false)
        _done.value = done
        return done
    }

    /**
     * Finish onboarding: the flag is always set; a chosen role seeds the
     * density tier (the tier itself stays a Settings toggle — never locked).
     */
    fun markDone(context: android.content.Context, role: String?) {
        val editor = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_DONE, true)
        if (role != null) editor.putString(KEY_ROLE, role)
        editor.apply()
        if (role != null) {
            DensityPrefBus.persist(context, Onboarding.roleToDefaultTier(role))
        }
        _done.value = true
    }

    /** The chosen role emphasis (null when skipped / not chosen). */
    fun role(context: Context): String? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_ROLE, null)
}
