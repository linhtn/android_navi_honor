package com.band6.gnav.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.band6.gnav.data.NavMode
import com.band6.gnav.data.NavigationSessionManager
import com.band6.gnav.domain.LatLng
import com.band6.gnav.domain.MapTheme
import com.band6.gnav.domain.NavRoute
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.XYTileSource
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline

private val OSM_STANDARD_TILES = XYTileSource(
    "OpenStreetMapStandard",
    2,
    19,
    256,
    ".png",
    arrayOf("https://tile.openstreetmap.org/")
)

private val DARK_MAP_COLOR_FILTER = ColorMatrixColorFilter(
    floatArrayOf(
        -0.92f, 0f, 0f, 0f, 240f,
        0f, -0.92f, 0f, 0f, 245f,
        0f, 0f, -0.88f, 0f, 246f,
        0f, 0f, 0f, 1f, 0f
    )
)

private class MapOverlayHolder {
    var activeTheme: MapTheme? = null
    var lastFittedRouteId: Int = -1
    var lastFittedDestKey: String = ""
    var lastFollowNavMode: NavMode = NavMode.IDLE
    var altPolylines: MutableList<Polyline> = mutableListOf()
    var haloPolyline: Polyline? = null
    var mainPolyline: Polyline? = null
    var userMarker: Marker? = null
    var destMarker: Marker? = null
    var hasCenteredInitialUser: Boolean = false
}

@Composable
fun SimpleOsmMapView(
    modifier: Modifier = Modifier,
    mapTheme: MapTheme,
    userLocation: LatLng?,
    userBearing: Float,
    destination: LatLng?,
    routes: List<NavRoute>,
    selectedRouteIndex: Int,
    navMode: NavMode,
    headingUp: Boolean,
    recenterSignal: Int,
    onMapLongPress: (LatLng) -> Unit,
    onRouteSelected: (Int) -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val holder = remember { MapOverlayHolder() }
    val userDrawable = remember(context) { createUserArrowDrawable(context) }
    val destDrawable = remember(context) { createDestinationPinDrawable(context) }

    val mapView = remember(context) {
        MapView(context).apply {
            setMultiTouchControls(true)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            isTilesScaledToDpi = true
            setTileSource(OSM_STANDARD_TILES)
            overlayManager.tilesOverlay.setColorFilter(
                if (mapTheme == MapTheme.DARK_MINIMAL) DARK_MAP_COLOR_FILTER else null
            )
            holder.activeTheme = mapTheme
            val start = userLocation ?: NavigationSessionManager.DEFAULT_ORIGIN
            controller.setZoom(15.5)
            controller.setCenter(GeoPoint(start.lat, start.lng))

            val eventsOverlay = MapEventsOverlay(object : MapEventsReceiver {
                override fun singleTapConfirmedHelper(p: GeoPoint?): Boolean = false
                override fun longPressHelper(p: GeoPoint?): Boolean {
                    p?.let { onMapLongPress(LatLng(it.latitude, it.longitude)) }
                    return true
                }
            })
            overlays.add(eventsOverlay)
        }
    }

    // Track last recenter signal to trigger camera moves only when incremented
    val lastRecenterRef = remember { intArrayOf(recenterSignal) }

    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onDetach()
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { mapView },
        update = { mv ->
            // 1. Theme switch (official OpenStreetMap tiles + night-mode color filter)
            if (holder.activeTheme != mapTheme) {
                mv.overlayManager.tilesOverlay.setColorFilter(
                    if (mapTheme == MapTheme.DARK_MINIMAL) DARK_MAP_COLOR_FILTER else null
                )
                holder.activeTheme = mapTheme
            }

            // 2. Remove old route overlays before redrawing
            holder.altPolylines.forEach { mv.overlays.remove(it) }
            holder.altPolylines.clear()
            holder.haloPolyline?.let { mv.overlays.remove(it) }
            holder.mainPolyline?.let { mv.overlays.remove(it) }
            holder.haloPolyline = null
            holder.mainPolyline = null

            val selectedRoute = routes.getOrNull(selectedRouteIndex) ?: routes.firstOrNull()

            // Alternative routes (tappable cobalt blue with subtle dark halo)
            routes.forEachIndexed { idx, route ->
                if (idx != selectedRouteIndex && route.geometry.size >= 2) {
                    val altPoints = route.geometry.map { GeoPoint(it.lat, it.lng) }
                    val altHalo = Polyline(mv).apply {
                        setPoints(altPoints)
                        outlinePaint.color = Color.parseColor("#0F172A")
                        outlinePaint.strokeWidth = 15f
                        outlinePaint.isAntiAlias = true
                        setOnClickListener { _, _, _ ->
                            onRouteSelected(idx)
                            true
                        }
                    }
                    val altLine = Polyline(mv).apply {
                        setPoints(altPoints)
                        outlinePaint.color = Color.argb(215, 59, 130, 246)
                        outlinePaint.strokeWidth = 10f
                        outlinePaint.isAntiAlias = true
                        setOnClickListener { _, _, _ ->
                            onRouteSelected(idx)
                            true
                        }
                    }
                    mv.overlays.add(altHalo)
                    mv.overlays.add(altLine)
                    holder.altPolylines.add(altHalo)
                    holder.altPolylines.add(altLine)
                }
            }

            // Selected route (double-stroke halo + bright emerald)
            if (selectedRoute != null && selectedRoute.geometry.size >= 2) {
                val points = selectedRoute.geometry.map { GeoPoint(it.lat, it.lng) }
                val halo = Polyline(mv).apply {
                    setPoints(points)
                    outlinePaint.color = Color.parseColor("#022C22")
                    outlinePaint.strokeWidth = 22f
                    outlinePaint.isAntiAlias = true
                }
                val main = Polyline(mv).apply {
                    setPoints(points)
                    outlinePaint.color = Color.parseColor("#10B981")
                    outlinePaint.strokeWidth = 13f
                    outlinePaint.isAntiAlias = true
                }
                mv.overlays.add(halo)
                mv.overlays.add(main)
                holder.haloPolyline = halo
                holder.mainPolyline = main
            }

            // 3. Destination pin
            if (destination != null) {
                val marker = holder.destMarker ?: Marker(mv).also {
                    it.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                    it.icon = destDrawable
                    it.setInfoWindow(null)
                    mv.overlays.add(it)
                    holder.destMarker = it
                }
                marker.position = GeoPoint(destination.lat, destination.lng)
            } else {
                holder.destMarker?.let { mv.overlays.remove(it) }
                holder.destMarker = null
            }

            // 4. User location arrow (always on top)
            if (userLocation != null) {
                val marker = holder.userMarker ?: Marker(mv).also {
                    it.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                    it.isFlat = true
                    it.icon = userDrawable
                    it.setInfoWindow(null)
                    mv.overlays.add(it)
                    holder.userMarker = it
                }
                // Keep user marker on top of polylines
                mv.overlays.remove(marker)
                mv.overlays.add(marker)
                marker.position = GeoPoint(userLocation.lat, userLocation.lng)
                marker.rotation = userBearing
            }

            // 5. Camera behavior
            val isNavigating = navMode == NavMode.NAVIGATING_GPS || navMode == NavMode.NAVIGATING_DEMO
            val recenterRequested = recenterSignal != lastRecenterRef[0]
            if (recenterRequested) {
                lastRecenterRef[0] = recenterSignal
            }

            val destKey = if (destination != null) "${destination.lat},${destination.lng}" else ""
            when {
                isNavigating && userLocation != null -> {
                    mv.controller.animateTo(GeoPoint(userLocation.lat, userLocation.lng))
                    if (holder.lastFollowNavMode != navMode || recenterRequested) {
                        mv.controller.setZoom(17.5)
                    }
                    mv.mapOrientation = if (headingUp) -userBearing else 0f
                }

                navMode == NavMode.PREVIEW && selectedRoute != null && selectedRoute.geometry.size >= 2 &&
                    (holder.lastFittedRouteId != selectedRoute.id || holder.lastFittedDestKey != destKey || recenterRequested) -> {
                    holder.lastFittedRouteId = selectedRoute.id
                    holder.lastFittedDestKey = destKey
                    mv.mapOrientation = 0f
                    val box = BoundingBox.fromGeoPoints(selectedRoute.geometry.map { GeoPoint(it.lat, it.lng) })
                    mv.post {
                        runCatching { mv.zoomToBoundingBox(box, true, 140) }
                    }
                }

                userLocation != null && (!holder.hasCenteredInitialUser || recenterRequested) -> {
                    holder.hasCenteredInitialUser = true
                    mv.mapOrientation = 0f
                    mv.controller.animateTo(GeoPoint(userLocation.lat, userLocation.lng))
                    mv.controller.setZoom(16.0)
                }

                recenterRequested && userLocation == null -> {
                    mv.mapOrientation = 0f
                    mv.controller.animateTo(
                        GeoPoint(NavigationSessionManager.DEFAULT_ORIGIN.lat, NavigationSessionManager.DEFAULT_ORIGIN.lng)
                    )
                }

                !isNavigating && mv.mapOrientation != 0f -> {
                    mv.mapOrientation = 0f
                }
            }

            holder.lastFollowNavMode = navMode
            mv.invalidate()
        }
    )
}

private fun createUserArrowDrawable(context: Context): Drawable {
    val size = 84
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val cx = size / 2f
    val cy = size / 2f

    // Subtle outer halo
    val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(70, 56, 189, 248)
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, cy, 34f, haloPaint)

    // Crisp dark border behind arrow
    val borderPath = Path().apply {
        moveTo(cx, 12f)
        lineTo(cx + 22f, size - 16f)
        lineTo(cx, size - 27f)
        lineTo(cx - 22f, size - 16f)
        close()
    }
    val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = 6f
        strokeJoin = Paint.Join.ROUND
    }
    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#38BDF8")
        style = Paint.Style.FILL
    }
    canvas.drawPath(borderPath, fillPaint)
    canvas.drawPath(borderPath, strokePaint)
    return BitmapDrawable(context.resources, bitmap)
}

private fun createDestinationPinDrawable(context: Context): Drawable {
    val w = 72
    val h = 88
    val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val cx = w / 2f

    val pinPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#EF4444")
        style = Paint.Style.FILL
    }
    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = 4f
    }
    val path = Path().apply {
        moveTo(cx, h - 6f)
        cubicTo(cx - 24f, h - 30f, cx - 26f, 18f, cx, 12f)
        cubicTo(cx + 26f, 18f, cx + 24f, h - 30f, cx, h - 6f)
        close()
    }
    canvas.drawPath(path, pinPaint)
    canvas.drawPath(path, borderPaint)

    val innerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, 35f, 10f, innerPaint)
    return BitmapDrawable(context.resources, bitmap)
}
