package com.family.remote.support.ui.tracking

import android.net.ConnectivityManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.family.remote.support.LiveLocationView
import com.family.remote.support.LocFreshness
import com.family.remote.support.R
import com.family.remote.support.locationFreshnessKind
import com.family.remote.support.ui.components.relTime
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker

/**
 * ui/tracking/TrackingMap.kt — v0.59 (usability phase 2) — the REAL map
 * surface the Tracking tab was always promised (NEW_UI_REDESIGN_CHANGE
 * REPORT's #1 deferred item; the map previously existed only as osmdroid
 * plumbing + 7 dead strings).
 *
 * Quota/lifecycle discipline (the plan's standing rules):
 *  • NO listener of its own — the parent passes the already-watched
 *    [LiveLocationView] of the ONE selected member (the sanctioned
 *    screen-scoped single-doc watcher, the TrackingDetailScreen pattern);
 *  • osmdroid tile requests are the existing App-level configuration
 *    (user-agent = package id, capped caches) — no bulk download, OSMF
 *    tile policy respected, attribution ALWAYS visible;
 *  • the marker is rebuilt ONLY when the underlying fix actually moves
 *    (no invalidate()/marker churn on recomposition);
 *  • MapView.onPause/onResume follow the host lifecycle exactly, and the
 *    map is paused on dispose — no background tile traffic.
 *
 * Honesty rules: an old coordinate is never labeled LIVE (the shared
 * [locationFreshnessKind] thresholds), no-network tiles get an honest
 * overlay (no fake markers), no data renders no marker.
 */
@Composable
fun TrackingMap(
    memberName: String,
    live: LiveLocationView?,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val now = remember(live?.updatedAtMillis) { System.currentTimeMillis() }
    val freshness = locationFreshnessKind(live?.updatedAtMillis ?: 0L, now)

    var mapRef by remember { mutableStateOf<MapView?>(null) }
    // The last fix the marker was built for — rebuilt ONLY on change.
    var markerKey by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    // First fix centers the map once; after that the user owns the camera.
    var centeredOnce by remember { mutableStateOf(false) }

    // Composable-context strings (stringResource/relTime are @Composable —
    // the AndroidView update lambda is NOT; everything the marker snippet
    // needs is resolved HERE, per fresh live value).
    val freshWord = stringResource(
        when (freshness) {
            LocFreshness.LIVE -> R.string.loc_fresh_live
            LocFreshness.STALE -> R.string.loc_fresh_stale
            LocFreshness.OFFLINE -> R.string.loc_fresh_offline
        }
    )
    val relAge = relTime(live?.updatedAtMillis ?: 0L, now)

    // ── honest connectivity state (tiles, not data) ──
    val online = remember {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        cm?.activeNetwork != null
    }

    Box(modifier = modifier.fillMaxWidth()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                MapView(ctx).apply {
                    setTileSource(TileSourceFactory.MAPNIK)
                    setMultiTouchControls(true)
                    // The app's own big, labeled buttons replace osmdroid's
                    // built-in zoom controls (48 dp touch budget + the
                    // existing cd_map_zoom_* descriptions).
                    zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
                    // Default camera: the family fleet's home region —
                    // replaced by the member's REAL fix on first data.
                    controller.setZoom(11.5)
                    controller.setCenter(GeoPoint(23.78, 90.40))
                }.also { mapRef = it }
            },
            update = { map ->
                if (live != null) {
                    val key = live.lat to live.lng
                    if (key != markerKey) {
                        markerKey = key
                        map.overlays.removeAll { it is Marker }
                        val marker = Marker(map).apply {
                            position = GeoPoint(live.lat, live.lng)
                            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                            title = memberName
                            // Relative time — the senior-friendly form of
                            // "how fresh is this fix" (resolved in the
                            // composable body; this lambda is not one).
                            snippet = freshWord + " · " + relAge + " · " +
                                context.getString(R.string.loc_acc_m, live.accuracyMeters)
                        }
                        map.overlays.add(marker)
                        map.invalidate()
                    }
                    if (!centeredOnce) {
                        centeredOnce = true
                        map.controller.animateTo(GeoPoint(live.lat, live.lng))
                    }
                } else if (markerKey != null) {
                    // The doc vanished (sharing stopped): no fake marker.
                    map.overlays.removeAll { it is Marker }
                    markerKey = null
                    map.invalidate()
                }
            },
        )

        // ── the control cluster (48 dp, labeled) ──
        // Text-glyph zoom buttons (+ / –), NOT icons: the app deliberately
        // ships material-icons-core only (build.gradle :435) and Add/
        // Remove/MyLocation are extended-set icons. Big glyphs read better
        // for seniors anyway; TalkBack gets the real action labels.
        Column(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(8.dp),
        ) {
            MapGlyphButton(
                glyph = "+",
                label = stringResource(R.string.cd_map_zoom_in),
                onClick = { mapRef?.controller?.zoomIn() },
            )
            MapGlyphButton(
                glyph = "–",
                label = stringResource(R.string.cd_map_zoom_out),
                onClick = { mapRef?.controller?.zoomOut() },
            )
        }

        // ── recenter (only meaningful with a fix on screen) ──
        if (live != null) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceVariant,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.LocationOn,
                    contentDescription = stringResource(R.string.cd_map_recenter),
                    modifier = Modifier
                        .size(48.dp)
                        .padding(12.dp)
                        .clickable(
                            role = Role.Button,
                            onClickLabel = stringResource(R.string.cd_map_recenter),
                            onClick = {
                                mapRef?.controller
                                    ?.animateTo(GeoPoint(live.lat, live.lng))
                            },
                        ),
                )
            }
        }

        // ── offline tiles: the honest overlay ──
        if (!online) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp),
                shape = MaterialTheme.shapes.small,
            ) {
                Text(
                    text = stringResource(R.string.map_offline_tiles),
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
        }

        // ── OSM attribution: a legal notice, never hidden, never localized ──
        Text(
            text = stringResource(R.string.map_attribution_osm),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 8.dp, bottom = 4.dp),
        )
    }

    // ── MapView lifecycle == host lifecycle; paused on dispose ──
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapRef?.onResume()
                Lifecycle.Event.ON_PAUSE -> mapRef?.onPause()
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapRef?.onPause()
        }
    }
}

/** A 48 dp circular glyph button (the map's zoom controls). */
@Composable
private fun MapGlyphButton(
    glyph: String,
    label: String,
    onClick: () -> Unit,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(
                role = Role.Button,
                onClickLabel = label,
                onClick = onClick,
            ),
    ) {
        Text(
            text = glyph,
            fontSize = 22.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
