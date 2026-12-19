package com.family.remote.support

import com.family.remote.support.ui.nav.AppRoutes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RingAlertModelTest {

    private fun baseAlert(
        status: String = "RINGING",
        createdAtMillis: Long = 1_000_000L,
        expiresAtMillis: Long = 1_120_000L,
    ) = RingAlertView(
        id = "alert-1",
        relId = "helper_target",
        senderUid = "helper",
        senderName = "Mother",
        targetUid = "target",
        status = status,
        kind = "family",
        createdAtMillis = createdAtMillis,
        expiresAtMillis = expiresAtMillis,
    )

    @Test
    fun activeAlertBeforeExpiryIsActive() {
        val alert = baseAlert()
        assertTrue(alert.isActiveAt(1_050_000L))
        assertFalse(alert.isStaleRinging(1_050_000L))
        assertEquals(70_000L, alert.remainingMillis(1_050_000L))
    }

    @Test
    fun stoppedAndExpiredAlertsAreNeverActive() {
        assertFalse(baseAlert(status = "STOPPED").isActiveAt(1_050_000L))
        assertFalse(baseAlert(status = "EXPIRED").isActiveAt(1_050_000L))
        assertFalse(baseAlert(status = "STOPPED").isStaleRinging(2_000_000L))
    }

    @Test
    fun expiredAlertBecomesInactiveAndStaleAfterGrace() {
        val alert = baseAlert(expiresAtMillis = 1_120_000L)
        assertFalse(alert.isActiveAt(1_120_000L))
        assertFalse(alert.isStaleRinging(1_122_000L))
        assertTrue(alert.isStaleRinging(1_120_000L + RING_STALE_GRACE_MILLIS + 1L))
        assertEquals(0L, alert.remainingMillis(1_150_000L))
    }

    @Test
    fun missingExpiryFallsBackToCreatedPlusMaxDuration() {
        val alert = baseAlert(createdAtMillis = 1_000_000L, expiresAtMillis = 0L)
        assertTrue(alert.isActiveAt(1_000_000L + RING_MAX_DURATION_MILLIS - 1L))
        assertFalse(alert.isActiveAt(1_000_000L + RING_MAX_DURATION_MILLIS))
        assertTrue(
            alert.isStaleRinging(1_000_000L + RING_MAX_DURATION_MILLIS + RING_STALE_GRACE_MILLIS + 1L)
        )
    }

    @Test
    fun corruptAlertWithoutTimestampsIsInactiveAndStale() {
        val alert = baseAlert(createdAtMillis = 0L, expiresAtMillis = 0L)
        assertFalse(alert.isActiveAt(5_000L))
        assertTrue(alert.isStaleRinging(5_000L))
        assertEquals(0L, alert.remainingMillis(5_000L))
    }

    @Test
    fun remainingMillisIsClampedToMaxDuration() {
        val alert = baseAlert(expiresAtMillis = 9_999_999L)
        assertEquals(RING_MAX_DURATION_MILLIS, alert.remainingMillis(1_000_000L))
    }

    @Test
    fun cooldownPreventsImmediateSpam() {
        assertEquals(0L, ringCooldownRemainingMillis(0L, 100_000L))
        assertEquals(10_000L, ringCooldownRemainingMillis(95_000L, 100_000L))
        assertEquals(0L, ringCooldownRemainingMillis(80_000L, 100_000L))
    }

    @Test
    fun ringNotificationEventsCategorizeAndRouteToFamilyDetail() {
        assertEquals(NotifCategory.SECURITY, notifCategoryOf("ring_sent"))
        assertEquals(NotifCategory.SECURITY, notifCategoryOf("ring_received"))
        assertEquals(NotifCategory.SECURITY, notifCategoryOf("ring_stopped"))
        assertEquals(
            AppRoutes.FAMILY_DETAIL_ARG.replace("{relId}", "helper_target"),
            notifRouteFor("ring_received", "helper_target"),
        )
        assertEquals(AppRoutes.FAMILY, notifRouteFor("ring_sent", null))
    }
}
