package com.family.remote.support.ui.tracking

import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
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
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.family.remote.support.LiveLocationView
import com.family.remote.support.LocFreshness
import com.family.remote.support.R
import com.family.remote.support.locationFreshnessKind
import com.family.remote.support.ui.components.relTime
import com.family.remote.support.ui.components.tickingNow
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polygon

/**
 * ui/tracking/TrackingMap.kt — Real OSMDroid live map surface with GPS
 * accuracy ring, live ticking freshness status, reactive network check,
 * and honest waiting overlay when no coordinate has arrived yet.
 */
@Composable
fun TrackingMap(
    memberName: String,
    live: LiveLocationView?,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val now = tickingNow(30_000L)
    val freshness = locationFreshnessKind(live?.updatedAtMillis ?: 0L, now)

    var mapRef by remember { mutableStateOf<MapView?>(null) }
    var markerKey by remember { mutableStateOf<String?>(null) }
    var centeredOnce by remember { mutableStateOf(false) }

    val freshWord = stringResource(
        when (freshness) {
            LocFreshness.LIVE -> R.string.loc_fresh_live
            LocFreshness.STALE -> R.string.loc_fresh_stale
            LocFreshness.OFFLINE -> R.string.loc_fresh_offline
        }
    )
    val relAge = relTime(live?.updatedAtMillis ?: 0L, now)
    val ringColor = MaterialTheme.colorScheme.primary
    val ringFill = ringColor.copy(alpha = 0.14f).toArgb()
    val ringStroke = ringColor.copy(alpha = 0.45f).toArgb()

    // Reactive network check so offline banner clears automatically on reconnect.
    var online by remember {
        mutableStateOf(
            context.getSystemService(ConnectivityManager::class.java)?.let { cm ->
                val cap = cm.getNetworkCapabilities(cm.activeNetwork)
                cap?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
            } ?: false
        )
    }
    DisposableEffect(context) {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                online = true
            }

            override fun onLost(network: Network) {
                val cap = cm?.getNetworkCapabilities(cm.activeNetwork)
                online = cap?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
            }
        }
        try {
            cm?.registerDefaultNetworkCallback(callback)
        } catch (_: Exception) {
        }
        onDispose {
            try {
                cm?.unregisterNetworkCallback(callback)
            } catch (_: Exception) {
            }
        }
    }

    Box(modifier = modifier.fillMaxWidth()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                MapView(ctx).apply {
                    setTileSource(TileSourceFactory.MAPNIK)
                    setMultiTouchControls(true)
                    zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
                    controller.setZoom(13.5)
                    controller.setCenter(GeoPoint(23.78, 90.40))
                }.also { mapRef = it }
            },
            update = { map ->
                if (live != null) {
                    val key = "${live.lat}:${live.lng}:${live.accuracyMeters}:$freshWord:$relAge"
                    if (key != markerKey) {
                        markerKey = key
                        map.overlays.removeAll { it is Marker || it is Polygon }
                        val point = GeoPoint(live.lat, live.lng)
                        if (live.accuracyMeters in 5..500) {
                            val circle = Polygon(map).apply {
                                points = Polygon.pointsAsCircle(point, live.accuracyMeters.toDouble())
                                fillPaint.color = ringFill
                                outlinePaint.color = ringStroke
                                outlinePaint.strokeWidth = 2f
                            }
                            map.overlays.add(circle)
                        }
                        val marker = Marker(map).apply {
                            position = point
                            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                            title = memberName
                            snippet = "$freshWord · $relAge · " +
                                context.getString(R.string.loc_acc_m, live.accuracyMeters)
                        }
                        map.overlays.add(marker)
                        map.invalidate()
                    }
                    if (!centeredOnce) {
                        centeredOnce = true
                        map.controller.setZoom(15.5)
                        map.controller.animateTo(GeoPoint(live.lat, live.lng))
                    }
                } else if (markerKey != null) {
                    map.overlays.removeAll { it is Marker || it is Polygon }
                    markerKey = null
                    centeredOnce = false
                    map.invalidate()
                }
            },
        )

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
                                mapRef?.controller?.animateTo(GeoPoint(live.lat, live.lng))
                            },
                        ),
                )
            }
        } else {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
                contentColor = MaterialTheme.colorScheme.onSurface,
                shape = MaterialTheme.shapes.small,
                shadowElevation = 2.dp,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(16.dp),
            ) {
                Text(
                    text = stringResource(R.string.loc_no_fix),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
        }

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

        Text(
            text = stringResource(R.string.map_attribution_osm),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 8.dp, bottom = 4.dp),
        )
    }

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
