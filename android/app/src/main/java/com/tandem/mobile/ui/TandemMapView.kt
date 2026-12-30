package com.tandem.mobile.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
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
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource

/** One member drawn on the map. Positions arrive already animated by the screen. */
internal data class MapMember(
    val userId: Long,
    val displayName: String,
    val point: GeoPoint,
    val accuracyMeters: Double?,
    val stale: Boolean
)

private class TandemMapState {
    var map: MapLibreMap? = null
    var styleLoaded: Boolean = false
    var members: List<MapMember> = emptyList()
    var selectedUserId: Long? = null
    var trail: List<GeoPoint> = emptyList()
    var followPoint: GeoPoint? = null
    var recenterSignal: Int = 0
    var darkStyle: Boolean = false
    var zoomSignal: Int = 0
    var styleReloadSignal: Int = 0
    var loadedStyleUrl: String? = null
    var lastZoomSignal: Int = 0
    var lastStyleReloadSignal: Int = 0
    val imageIds = mutableSetOf<String>()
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
private fun markerBitmap(
    context: android.content.Context,
    member: MapMember,
    selected: Boolean
): Bitmap {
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
    return bitmap
}

/**
 * MapLibre vector map (OpenFreeMap Liberty style, no key or billing) with
 * diffed member markers.
 *
 * Markers, trail and the accuracy circle are GeoJSON sources updated in
 * place, so 10-second polling and marker animation never rebuild the map.
 * Dragging the map reports [onUserDrag] so the screen can stop following.
 * Attribution is always visible. Directions are handed off to the Google
 * Maps app by the screen; this view only renders live positions.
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
    modifier: Modifier = Modifier,
    darkStyle: Boolean = false,
    zoomSignal: Int = 0,
    styleReloadSignal: Int = 0,
    onStyleLoaded: () -> Unit = {},
    onStyleError: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val state = remember { TandemMapState() }
    val currentOnMarkerClick by rememberUpdatedState(onMarkerClick)
    val currentOnUserDrag by rememberUpdatedState(onUserDrag)
    val currentOnStyleLoaded by rememberUpdatedState(onStyleLoaded)
    val currentOnStyleError by rememberUpdatedState(onStyleError)
    val lifecycleOwner = LocalLifecycleOwner.current
    val mapViewRef = remember { arrayOfNulls<MapView>(1) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> mapViewRef[0]?.onStart()
                Lifecycle.Event.ON_RESUME -> mapViewRef[0]?.onResume()
                Lifecycle.Event.ON_PAUSE -> mapViewRef[0]?.onPause()
                Lifecycle.Event.ON_STOP -> mapViewRef[0]?.onStop()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapViewRef[0]?.onPause()
            mapViewRef[0]?.onStop()
            mapViewRef[0]?.onDestroy()
            mapViewRef[0] = null
            state.map = null
            state.styleLoaded = false
        }
    }

    Box(modifier) {
        AndroidView(
            modifier = Modifier.matchParentSize(),
            factory = { ctx ->
                state.members = members
                state.selectedUserId = selectedUserId
                state.trail = trail
                state.followPoint = followPoint
                state.darkStyle = darkStyle
                MapLibre.getInstance(ctx)
                MapView(ctx).apply {
                    mapViewRef[0] = this
                    // MapLibre 11.11.0: the loading-failure listener lives
                    // on MapView, not MapLibreMap.
                    addOnDidFailLoadingMapListener { message ->
                        currentOnStyleError(message ?: "Map style failed to load")
                    }
                    onCreate(null)
                    onStart()
                    onResume()
                    getMapAsync { map ->
                        state.map = map
                        map.uiSettings.isCompassEnabled = false
                        // Attribution is the small credit line drawn by this
                        // composable; MapLibre's own attribution + logo on
                        // top of it covered the map corner.
                        map.uiSettings.isAttributionEnabled = false
                        map.uiSettings.isLogoEnabled = false
                        map.uiSettings.isRotateGesturesEnabled = false
                        map.setMinZoomPreference(3.0)
                        map.setMaxZoomPreference(19.0)
                        map.cameraPosition = CameraPosition.Builder()
                            .target(LatLng(23.8103, 90.4125))
                            .zoom(13.0)
                            .build()
                        map.addOnMoveListener(object : MapLibreMap.OnMoveListener {
                            override fun onMoveBegin(detector: org.maplibre.android.gestures.MoveGestureDetector) {
                                currentOnUserDrag()
                            }

                            override fun onMove(detector: org.maplibre.android.gestures.MoveGestureDetector) = Unit
                            override fun onMoveEnd(detector: org.maplibre.android.gestures.MoveGestureDetector) = Unit
                        })
                        map.addOnMapClickListener { latLng ->
                            val screenPoint = map.projection.toScreenLocation(latLng)
                            val tapBox = RectF(
                                screenPoint.x - TAP_RADIUS_PX,
                                screenPoint.y - TAP_RADIUS_PX,
                                screenPoint.x + TAP_RADIUS_PX,
                                screenPoint.y + TAP_RADIUS_PX
                            )
                            val feature = map.queryRenderedFeatures(tapBox, MARKERS_LAYER)
                                .firstOrNull()
                            val userId = feature?.getNumberProperty("userId")?.toLong()
                            if (userId != null) {
                                currentOnMarkerClick(userId)
                                true
                            } else {
                                false
                            }
                        }
                        loadStyle(ctx, state, map) {
                            currentOnStyleLoaded()
                        }
                    }
                }
            },
            update = {
                state.members = members
                state.selectedUserId = selectedUserId
                state.trail = trail
                state.followPoint = followPoint
                state.recenterSignal = recenterSignal
                state.darkStyle = darkStyle
                state.zoomSignal = zoomSignal
                state.styleReloadSignal = styleReloadSignal
                val map = state.map
                if (map != null) {
                    val wantedStyle = tandemMapStyleUrl(darkStyle)
                    if (state.loadedStyleUrl != wantedStyle ||
                        state.styleReloadSignal != state.lastStyleReloadSignal
                    ) {
                        state.lastStyleReloadSignal = state.styleReloadSignal
                        loadStyle(context, state, map) { currentOnStyleLoaded() }
                    } else if (state.styleLoaded) {
                        syncMap(context, state)
                    }
                }
            }
        )
        Text(
            text = TANDEM_MAP_ATTRIBUTION,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 8.dp, bottom = 8.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.82f))
                .padding(horizontal = 7.dp, vertical = 3.dp)
        )
    }
}

private fun loadStyle(
    context: android.content.Context,
    state: TandemMapState,
    map: MapLibreMap,
    onLoaded: () -> Unit
) {
    val styleUrl = tandemMapStyleUrl(state.darkStyle)
    state.loadedStyleUrl = styleUrl
    state.styleLoaded = false
    // A fresh style discards our sources, layers and marker images.
    state.imageIds.clear()
    map.setStyle(styleUrl) { style ->
        declutterBasemapLabels(style)
        installLayers(style, state.darkStyle)
        state.styleLoaded = true
        syncMap(context, state)
        onLoaded()
    }
}

/**
 * One Latin/English label line, decluttered by zoom. The stock style stacks
 * Latin over non-Latin names and shows POI/minor-road labels early; on a
 * phone that is the "broken, overlapping names" members reported.
 */
private fun declutterBasemapLabels(style: Style) {
    val latinName = Expression.coalesce(
        Expression.get("name_en"),
        Expression.get("name:latin"),
        Expression.get("name")
    )
    style.layers.forEach { layer ->
        if (layer !is SymbolLayer || !isBasemapLabelLayer(layer.id)) return@forEach
        runCatching {
            declutteredLabelMinZoom(layer.id, layer.minZoom)?.let { layer.minZoom = it }
            layer.setProperties(
                PropertyFactory.textField(latinName),
                PropertyFactory.textPadding(4f),
                PropertyFactory.textAllowOverlap(false),
                PropertyFactory.textIgnorePlacement(false),
                PropertyFactory.textOptional(true),
                PropertyFactory.symbolSpacing(320f)
            )
        }
    }
}

private fun installLayers(style: Style, darkStyle: Boolean) {
    style.addSource(GeoJsonSource(ACCURACY_SOURCE))
    style.addSource(GeoJsonSource(TRAIL_SOURCE))
    style.addSource(GeoJsonSource(MEMBERS_SOURCE))
    style.addLayer(
        FillLayer(ACCURACY_FILL_LAYER, ACCURACY_SOURCE).withProperties(
            PropertyFactory.fillColor(0x2E0B7BC0),
            PropertyFactory.fillOpacity(0.18f)
        )
    )
    style.addLayer(
        LineLayer(ACCURACY_LINE_LAYER, ACCURACY_SOURCE).withProperties(
            PropertyFactory.lineColor(0x660B7BC0),
            PropertyFactory.lineWidth(1.5f)
        )
    )
    style.addLayer(
        LineLayer(TRAIL_LAYER, TRAIL_SOURCE).withProperties(
            PropertyFactory.lineColor(0xFF0B7BC0.toInt()),
            PropertyFactory.lineWidth(4f),
            PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
            PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)
        )
    )
    // Guaranteed-visible member dots. The initials icon is a SymbolLayer
    // image; if image registration or glyph rendering fails on a device,
    // this circle layer still shows every member at the right coordinate.
    style.addLayer(
        CircleLayer(MARKER_DOTS_LAYER, MEMBERS_SOURCE).withProperties(
            PropertyFactory.circleColor(Expression.get("color")),
            PropertyFactory.circleRadius(12f),
            PropertyFactory.circleStrokeColor(0xFFFFFFFF.toInt()),
            PropertyFactory.circleStrokeWidth(3f),
            PropertyFactory.circleOpacity(1f),
            PropertyFactory.visibility(Property.VISIBLE)
        )
    )
    style.addLayer(
        SymbolLayer(MARKERS_LAYER, MEMBERS_SOURCE).withProperties(
            PropertyFactory.iconImage(Expression.get("icon")),
            PropertyFactory.iconAnchor(Property.ICON_ANCHOR_CENTER),
            PropertyFactory.iconAllowOverlap(true),
            PropertyFactory.iconIgnorePlacement(true),
            PropertyFactory.iconOpacity(1f),
            PropertyFactory.visibility(Property.VISIBLE),
            // Name under the pin, as in the approved preview. Optional and
            // collision-aware so names never stack on each other.
            PropertyFactory.textField(Expression.get("name")),
            PropertyFactory.textAnchor(Property.TEXT_ANCHOR_TOP),
            PropertyFactory.textOffset(arrayOf(0f, 1.5f)),
            PropertyFactory.textSize(12f),
            PropertyFactory.textColor(
                if (darkStyle) 0xFFFFFFFF.toInt() else 0xFF1B2430.toInt()
            ),
            PropertyFactory.textHaloColor(
                if (darkStyle) 0xFF10151D.toInt() else 0xFFFFFFFF.toInt()
            ),
            PropertyFactory.textHaloWidth(1.4f),
            PropertyFactory.textAllowOverlap(false),
            PropertyFactory.textIgnorePlacement(false),
            PropertyFactory.textOptional(true),
            PropertyFactory.textPadding(3f)
        )
    )
}

private fun syncMap(context: android.content.Context, state: TandemMapState) {
    val map = state.map ?: return
    val style = map.style ?: return
    if (style.getSourceAs<GeoJsonSource>(MEMBERS_SOURCE) == null ||
        style.getLayer(MARKER_DOTS_LAYER) == null ||
        style.getLayer(MARKERS_LAYER) == null
    ) {
        // A style reload can finish after the last sync; reinstall our
        // sources/layers instead of silently writing into a wiped style.
        state.imageIds.clear()
        runCatching { installLayers(style, state.darkStyle) }
    }
    val members = state.members
    android.util.Log.i("TandemSharing", "map_sync_members count=${members.size}")

    // Marker images: add new variants, drop ones no longer drawn.
    val wantedImages = mutableSetOf<String>()
    members.forEach { member ->
        val selected = member.userId == state.selectedUserId
        val signature = "${member.displayName}|${member.stale}|$selected"
        val imageId = memberMarkerImageId(member.userId, signature)
        wantedImages += imageId
        if (imageId !in state.imageIds) {
            style.addImage(imageId, markerBitmap(context, member, selected))
            state.imageIds += imageId
        }
    }
    (state.imageIds - wantedImages).forEach { staleId ->
        runCatching { style.removeImage(staleId) }
        state.imageIds -= staleId
    }

    style.getSourceAs<GeoJsonSource>(MEMBERS_SOURCE)
        ?.setGeoJson(membersGeoJson(members, state.selectedUserId))
    style.getSourceAs<GeoJsonSource>(TRAIL_SOURCE)
        ?.setGeoJson(trailGeoJson(state.trail))
    val selectedMember = members.firstOrNull { it.userId == state.selectedUserId }
    style.getSourceAs<GeoJsonSource>(ACCURACY_SOURCE)
        ?.setGeoJson(accuracyGeoJson(selectedMember?.point, selectedMember?.accuracyMeters))

    if (!state.fittedOnce && members.isNotEmpty()) {
        state.fittedOnce = true
        if (members.size == 1) {
            val only = members.first().point
            map.moveCamera(
                CameraUpdateFactory.newLatLngZoom(LatLng(only.latitude, only.longitude), 16.0)
            )
        } else {
            val bounds = LatLngBounds.Builder().apply {
                members.forEach { include(LatLng(it.point.latitude, it.point.longitude)) }
            }.build()
            runCatching {
                map.moveCamera(CameraUpdateFactory.newLatLngBounds(bounds, 90))
            }
        }
    }

    val followPoint = state.followPoint
    if (followPoint != null && followPoint != state.lastFollowPoint) {
        state.lastFollowPoint = followPoint
        // Displayed positions are already interpolated by the screen, so an
        // instant camera move tracks smoothly without queueing animations.
        map.moveCamera(
            CameraUpdateFactory.newLatLng(LatLng(followPoint.latitude, followPoint.longitude))
        )
    }
    if (state.zoomSignal != state.lastZoomSignal) {
        val steps = state.zoomSignal - state.lastZoomSignal
        state.lastZoomSignal = state.zoomSignal
        runCatching {
            map.animateCamera(CameraUpdateFactory.zoomBy(steps.toDouble()), 300)
        }
    }
    if (state.recenterSignal != state.lastRecenterSignal) {
        state.lastRecenterSignal = state.recenterSignal
        val target = selectedMember?.point ?: followPoint ?: members.firstOrNull()?.point
        if (target != null) {
            map.animateCamera(
                CameraUpdateFactory.newLatLngZoom(LatLng(target.latitude, target.longitude), 16.0),
                650
            )
        }
    }
}

private const val MEMBERS_SOURCE = "tandem-members"
private const val TRAIL_SOURCE = "tandem-trail"
private const val ACCURACY_SOURCE = "tandem-accuracy"
private const val MARKERS_LAYER = "tandem-markers"
private const val MARKER_DOTS_LAYER = "tandem-marker-dots"
private const val TRAIL_LAYER = "tandem-trail-line"
private const val ACCURACY_FILL_LAYER = "tandem-accuracy-fill"
private const val ACCURACY_LINE_LAYER = "tandem-accuracy-line"
private const val TAP_RADIUS_PX = 36f
