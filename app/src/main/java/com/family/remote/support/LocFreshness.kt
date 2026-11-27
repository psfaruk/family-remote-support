package com.family.remote.support

/**
 * v0.59 (usability phase 2) — the location-freshness classifier, extracted
 * from TrackingDetailScreen's inline @Composable into a PURE, SDK-free
 * function so the map surface, the detail screen, and the JVM tests all
 * share ONE definition. The thresholds are the existing ones (§3 of the
 * location design): LIVE ≤ 90 s, STALE ≤ 10 min, OFFLINE after — an old
 * coordinate is NEVER labeled LIVE (the master prompt's absolute rule).
 */
enum class LocFreshness { LIVE, STALE, OFFLINE }

fun locationFreshnessKind(updatedAtMillis: Long, nowMillis: Long): LocFreshness {
    if (updatedAtMillis <= 0L) return LocFreshness.OFFLINE
    val age = nowMillis - updatedAtMillis
    return when {
        age <= 90_000L -> LocFreshness.LIVE
        age <= 10 * 60_000L -> LocFreshness.STALE
        else -> LocFreshness.OFFLINE
    }
}
