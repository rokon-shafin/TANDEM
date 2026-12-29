package com.tandem.mobile.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.BitmapDrawable
import android.view.MotionEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polygon
import org.osmdroid.views.overlay.Polyline
import org.osmdroid.views.overlay.CopyrightOverlay
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.util.GeoPoint as OsmGeoPoint

/** One member drawn on the map. Positions arrive already animated by the screen. */
internal data class MapMember(
    val userId: Long,
    val displayName: String,
    val point: GeoPoint,
    val accuracyMeters: Double?,
    val stale: Boolean
)

private class TandemMapState {
    val markers = mutableMapOf<Long, Marker>()
    val markerSignatures = mutableMapOf<Long, String>()
    var accuracyCircle: Polygon? = null
    var trailLine: Polyline? = null
    var trailSignature: Int = 0
    var accuracySignature: String = ""
    var lastFollowPoint: GeoPoint? = null
    var lastRecenterSignal: Int = 0
    var fittedOnce: Boolean = false
}

private val markerPalette = listOf(
    0xFF0B7BC0.toInt(), 0xFF0E9F6E.toInt(), 0xFF6D5EF0.toInt(),
    0xFFE07B24.toInt(), 0xFFD64570.toInt(), 0xFF0E7490.toInt()
)

private fun markerColor(userId: Long, stale: Boolean): Int =
    if (stale) 0xFF8A94A6.toInt()
    else markerPalette[(userId.mod(markerPalette.size.toLong())).toInt()]

/** Circular initials avatar bitmap used as the marker icon. */
private fun markerBitmap(context: android.content.Context, member: MapMember, selected: Boolean): BitmapDrawable {
    val density = context.resources.displayMetrics.density
    val sizePx = ((if (selected) 52 else 44) * density).toInt().coerceAtLeast(44)
    val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val center = sizePx / 2f
    val radius = center - 3f * density
    val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = markerColor(member.userId, member.stale)
        style = Paint.Style.FILL
    }
    val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = (if (selected) 4f else 3f) * density
    }
    canvas.drawCircle(center, center, radius, fill)
    canvas.drawCircle(center, center, radius - ring.strokeWidth / 2f, ring)
    val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
        textSize = sizePx * 0.34f
    }
    val initials = markerInitials(member.displayName)
    val baseline = center - (text.descent() + text.ascent()) / 2f
    canvas.drawText(initials, center, baseline, text)
    return BitmapDrawable(context.resources, bitmap)
}

/**
 * OpenStreetMap view (osmdroid, MAPNIK tiles) with diffed member markers.
 *
 * <p>Markers are keyed by user id and only their position/icon are updated,
 * so 10-second polling and 900 ms marker animation never rebuild the map.
 * Dragging the map reports [onUserDrag] so the screen can stop following.
 * The OpenStreetMap attribution is always visible.
 */
@Composable
internal fun TandemMapView(
    members: List<MapMember>,
    selectedUserId: Long?,
    trail: List<GeoPoint>,
    followPoint: GeoPoint?,
    recenterSignal: Int,
    onMarkerClick: (Long) -> Unit,
    onUserDrag: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val state = remember { TandemMapState() }
    val currentOnMarkerClick by rememberUpdatedState(onMarkerClick)
    val currentOnUserDrag by rememberUpdatedState(onUserDrag)
    val lifecycleOwner = LocalLifecycleOwner.current
    var mapViewRef = remember { arrayOfNulls<MapView>(1) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapViewRef[0]?.onResume()
                Lifecycle.Event.ON_PAUSE -> mapViewRef[0]?.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapViewRef[0]?.onDetach()
            mapViewRef[0] = null
        }
    }

    Box(modifier) {
        AndroidView(
            modifier = Modifier.matchParentSize(),
            factory = { ctx ->
                MapView(ctx).apply {
                    mapViewRef[0] = this
                    setTileSource(TileSourceFactory.MAPNIK)
                    setMultiTouchControls(true)
                    zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
                    isTilesScaledToDpi = true
                    controller.setZoom(13.0)
                    controller.setCenter(OsmGeoPoint(23.8103, 90.4125))
                    overlays.add(CopyrightOverlay(ctx))
                    setOnTouchListener { _, event ->
                        if (event.actionMasked == MotionEvent.ACTION_MOVE) {
                            currentOnUserDrag()
                        }
                        false
                    }
                }
            },
            update = { mapView ->
                syncMarkers(mapView, state, members, selectedUserId) { userId ->
                    currentOnMarkerClick(userId)
                }
                syncAccuracyCircle(mapView, state, members, selectedUserId)
                syncTrail(mapView, state, trail)
                if (!state.fittedOnce && members.isNotEmpty()) {
                    state.fittedOnce = true
                    val points = members.map { OsmGeoPoint(it.point.latitude, it.point.longitude) }
                    mapView.post {
                        if (points.size == 1) {
                            mapView.controller.setZoom(16.0)
                            mapView.controller.setCenter(points.first())
                        } else {
                            runCatching {
                                mapView.zoomToBoundingBox(
                                    BoundingBox.fromGeoPointsSafe(points),
                                    true,
                                    90
                                )
                            }
                        }
                    }
                }
                if (followPoint != null && followPoint != state.lastFollowPoint) {
                    state.lastFollowPoint = followPoint
                    mapView.controller.animateTo(
                        OsmGeoPoint(followPoint.latitude, followPoint.longitude)
                    )
                }
                if (recenterSignal != state.lastRecenterSignal) {
                    state.lastRecenterSignal = recenterSignal
                    val target = members.firstOrNull { it.userId == selectedUserId }?.point
                        ?: followPoint
                        ?: members.firstOrNull()?.point
                    if (target != null) {
                        mapView.controller.animateTo(
                            OsmGeoPoint(target.latitude, target.longitude),
                            16.0,
                            650L
                        )
                    }
                }
                mapView.invalidate()
            }
        )
        Text(
            text = "© OpenStreetMap contributors",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(8.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.82f))
                .padding(horizontal = 7.dp, vertical = 3.dp)
        )
    }
}

private fun syncMarkers(
    mapView: MapView,
    state: TandemMapState,
    members: List<MapMember>,
    selectedUserId: Long?,
    onMarkerClick: (Long) -> Unit
) {
    val wantedIds = members.map { it.userId }.toSet()
    val removed = state.markers.keys.filter { it !in wantedIds }
    removed.forEach { userId ->
        state.markers.remove(userId)?.let { mapView.overlays.remove(it) }
        state.markerSignatures.remove(userId)
    }
    members.forEach { member ->
        val selected = member.userId == selectedUserId
        val signature = "${member.displayName}|${member.stale}|$selected"
        val marker = state.markers.getOrPut(member.userId) {
            Marker(mapView).apply {
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                setInfoWindow(null)
                setOnMarkerClickListener { _, _ ->
                    onMarkerClick(member.userId)
                    true
                }
                mapView.overlays.add(this)
            }
        }
        marker.position = OsmGeoPoint(member.point.latitude, member.point.longitude)
        marker.title = member.displayName
        if (state.markerSignatures[member.userId] != signature) {
            state.markerSignatures[member.userId] = signature
            marker.icon = markerBitmap(mapView.context, member, selected)
        }
    }
}

private fun syncAccuracyCircle(
    mapView: MapView,
    state: TandemMapState,
    members: List<MapMember>,
    selectedUserId: Long?
) {
    val selected = members.firstOrNull { it.userId == selectedUserId }
    val accuracy = selected?.accuracyMeters?.takeIf { it > 5.0 }
    if (selected == null || accuracy == null) {
        state.accuracyCircle?.let { mapView.overlays.remove(it) }
        state.accuracyCircle = null
        state.accuracySignature = ""
        return
    }
    val circle = state.accuracyCircle ?: Polygon(mapView).apply {
        fillPaint.color = 0x2E0B7BC0
        fillPaint.style = Paint.Style.FILL
        outlinePaint.color = 0x660B7BC0
        outlinePaint.strokeWidth = 2f
        outlinePaint.style = Paint.Style.STROKE
        state.accuracyCircle = this
        mapView.overlays.add(0, this)
    }
    // Rebuilding the circle polygon every marker frame is wasted work;
    // only redo it when centre/accuracy actually change.
    val signature = "${selected.userId}|${selected.point.latitude}|${selected.point.longitude}|$accuracy"
    if (signature != state.accuracySignature) {
        state.accuracySignature = signature
        circle.points = Polygon.pointsAsCircle(
            OsmGeoPoint(selected.point.latitude, selected.point.longitude),
            accuracy
        )
    }
}

private fun syncTrail(mapView: MapView, state: TandemMapState, trail: List<GeoPoint>) {
    // Cheap identity check instead of building a string of the whole
    // trail on every marker-animation frame.
    val signature = trail.hashCode()
    if (signature == state.trailSignature) return
    state.trailSignature = signature
    if (trail.size < 2) {
        state.trailLine?.let { mapView.overlays.remove(it) }
        state.trailLine = null
        return
    }
    val line = state.trailLine ?: Polyline(mapView).apply {
        outlinePaint.color = 0xFF0B7BC0.toInt()
        outlinePaint.strokeWidth = 7f
        outlinePaint.strokeCap = Paint.Cap.ROUND
        outlinePaint.strokeJoin = Paint.Join.ROUND
        state.trailLine = this
        mapView.overlays.add(0, this)
    }
    line.setPoints(trail.map { OsmGeoPoint(it.latitude, it.longitude) })
}
