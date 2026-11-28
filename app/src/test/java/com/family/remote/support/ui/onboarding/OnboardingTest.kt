// ═══════════════════════════════════════════════════════════════════════
// v2 (Phase 5) — the onboarding plan's pure logic (ADR-04 / journey §1).
//
// startRoute: returning users (flag set) go straight HOME; first-timers
// land on Welcome. roleToDefaultTier: the role emphasis seeds the density
// tier ONLY (supported → senior; supporting → standard; skip/null → senior
// default) — never permissions. Pure JVM (AppRoutes/DensityPrefBus are
// string/enum-only types).
// ═══════════════════════════════════════════════════════════════════════
package com.family.remote.support.ui.onboarding

import com.family.remote.support.ui.DensityPrefBus
import com.family.remote.support.ui.nav.AppRoutes
import org.junit.Assert.assertEquals
import org.junit.Test

class OnboardingTest {

    @Test
    fun `returning users land on home, first-timers on welcome`() {
        assertEquals(AppRoutes.HOME, Onboarding.startRoute(completed = true))
        assertEquals(AppRoutes.ONBOARDING_WELCOME, Onboarding.startRoute(completed = false))
    }

    @Test
    fun `role emphasis seeds the density tier only`() {
        assertEquals(DensityPrefBus.Tier.SENIOR, Onboarding.roleToDefaultTier(Onboarding.ROLE_SUPPORTED))
        assertEquals(DensityPrefBus.Tier.STANDARD, Onboarding.roleToDefaultTier(Onboarding.ROLE_SUPPORTING))
    }

    @Test
    fun `skip or unknown role keeps the senior default`() {
        assertEquals(DensityPrefBus.Tier.SENIOR, Onboarding.roleToDefaultTier(null))
        assertEquals(DensityPrefBus.Tier.SENIOR, Onboarding.roleToDefaultTier("anything-else"))
    }
}
