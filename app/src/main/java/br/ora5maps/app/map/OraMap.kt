package br.ora5maps.app.map

import android.content.Context
import android.graphics.RectF
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import br.ora5maps.app.R
import br.ora5maps.core.geo.LatLng
import br.ora5maps.core.station.Station
import com.google.gson.JsonObject
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point
import org.maplibre.android.geometry.LatLng as MLatLng

const val MAP_STYLE_URL = "https://tiles.openfreemap.org/styles/liberty"

private const val SRC_STATIONS = "stations"
private const val SRC_ROUTE = "route"
private const val SRC_CAR = "car"
private const val LAYER_PINS = "stations-pins"
private const val LAYER_SELECTED = "stations-selected"
private const val IMG_CAR = "ora_car"

/** Pino numerado da viagem (paradas do plano). */
data class MapStop(val pos: LatLng, val label: String)

/**
 * Mapa MapLibre com estilo OpenFreeMap: postos (verde DC, azul AC, anel vermelho no
 * selecionado), rota em azul e o Ora 5 girando pelo rumo. Seguindo o carro, a câmera
 * inclina 45°: é o efeito 3D.
 */
@Composable
fun OraMap(
    stations: List<Station>,
    selectedId: String?,
    me: Fix?,
    camera: CameraTarget,
    modifier: Modifier = Modifier,
    follow: Boolean = true,
    route: List<LatLng> = emptyList(),
    onStationClick: (String?) -> Unit = {},
    onLongPress: (LatLng) -> Unit = {},
    onUserMovedMap: () -> Unit = {},
) {
    val context = LocalContext.current
    val mapView = remember {
        MapLibre.getInstance(context)
        MapView(context).apply { onCreate(null) }
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, mapView) {
        val observer = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer); mapView.onDestroy() }
    }

    val clickHandler by rememberUpdatedState(onStationClick)
    val longPressHandler by rememberUpdatedState(onLongPress)
    val movedHandler by rememberUpdatedState(onUserMovedMap)
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var style by remember { mutableStateOf<Style?>(null) }

    LaunchedEffect(mapView) {
        mapView.getMapAsync { m ->
            map = m
            m.cameraPosition = CameraPosition.Builder()
                .target(MLatLng(camera.center.lat, camera.center.lon)).zoom(camera.zoom).tilt(camera.tiltDeg).build()
            m.setStyle(Style.Builder().fromUri(MAP_STYLE_URL)) { s -> setupLayers(context, s); style = s }
            m.addOnMapClickListener { p ->
                val pt = m.projection.toScreenLocation(p)
                val hit = m.queryRenderedFeatures(RectF(pt.x - 24, pt.y - 24, pt.x + 24, pt.y + 24), LAYER_PINS).firstOrNull()
                clickHandler(hit?.getStringProperty("id"))
                true
            }
            m.addOnMapLongClickListener { p -> longPressHandler(LatLng(p.latitude, p.longitude)); true }
            m.addOnCameraMoveStartedListener { reason ->
                if (reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) movedHandler()
            }
        }
    }

    LaunchedEffect(style, stations) {
        style?.getSourceAs<GeoJsonSource>(SRC_STATIONS)?.setGeoJson(
            FeatureCollection.fromFeatures(stations.map { s ->
                Feature.fromGeometry(Point.fromLngLat(s.pos.lon, s.pos.lat), JsonObject().apply {
                    addProperty("id", s.id)
                    addProperty("dc", s.connectors.any { it.dc })
                })
            })
        )
    }
    LaunchedEffect(style, selectedId) {
        (style?.getLayer(LAYER_SELECTED) as? CircleLayer)?.setFilter(
            Expression.eq(Expression.get("id"), Expression.literal(selectedId ?: ""))
        )
    }
    LaunchedEffect(style, route) {
        style?.getSourceAs<GeoJsonSource>(SRC_ROUTE)?.setGeoJson(
            if (route.size < 2) FeatureCollection.fromFeatures(emptyList())
            else FeatureCollection.fromFeature(Feature.fromGeometry(LineString.fromLngLats(route.map { Point.fromLngLat(it.lon, it.lat) })))
        )
    }
    LaunchedEffect(style, me) {
        style?.getSourceAs<GeoJsonSource>(SRC_CAR)?.setGeoJson(
            if (me == null) FeatureCollection.fromFeatures(emptyList())
            else FeatureCollection.fromFeature(Feature.fromGeometry(Point.fromLngLat(me.pos.lon, me.pos.lat), JsonObject().apply {
                addProperty("bearing", me.bearingDeg)
            }))
        )
    }
    LaunchedEffect(map, camera, follow) {
        val m = map ?: return@LaunchedEffect
        if (!follow) return@LaunchedEffect
        m.animateCamera(
            CameraUpdateFactory.newCameraPosition(
                CameraPosition.Builder()
                    .target(MLatLng(camera.center.lat, camera.center.lon))
                    .zoom(camera.zoom)
                    .tilt(camera.tiltDeg)
                    .build()
            ),
            600,
        )
    }

    AndroidView(factory = { mapView }, modifier = modifier)
}

private fun setupLayers(context: Context, s: Style) {
    ContextCompat.getDrawable(context, R.drawable.ora_car)?.let { d ->
        val px = (58 * context.resources.displayMetrics.density).toInt()
        s.addImage(IMG_CAR, d.toBitmap(px, px))
    }
    s.addSource(GeoJsonSource(SRC_ROUTE))
    s.addSource(GeoJsonSource(SRC_STATIONS))
    s.addSource(GeoJsonSource(SRC_CAR))
    s.addLayer(
        LineLayer("route-casing", SRC_ROUTE).withProperties(
            PropertyFactory.lineColor("#FFFFFF"), PropertyFactory.lineWidth(9f),
            PropertyFactory.lineCap(Property.LINE_CAP_ROUND), PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
        )
    )
    s.addLayer(
        LineLayer("route-line", SRC_ROUTE).withProperties(
            PropertyFactory.lineColor("#1F6FD1"), PropertyFactory.lineWidth(6f),
            PropertyFactory.lineCap(Property.LINE_CAP_ROUND), PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
        )
    )
    s.addLayer(
        CircleLayer(LAYER_PINS, SRC_STATIONS).withProperties(
            PropertyFactory.circleRadius(7f),
            PropertyFactory.circleColor(
                Expression.switchCase(Expression.get("dc"), Expression.color(0xFF12A46A.toInt()), Expression.color(0xFF1F6FD1.toInt()))
            ),
            PropertyFactory.circleStrokeColor("#FFFFFF"),
            PropertyFactory.circleStrokeWidth(2f),
        )
    )
    s.addLayer(
        CircleLayer(LAYER_SELECTED, SRC_STATIONS).withProperties(
            PropertyFactory.circleRadius(13f),
            PropertyFactory.circleOpacity(0f),
            PropertyFactory.circleStrokeColor("#D7263D"),
            PropertyFactory.circleStrokeWidth(3f),
        ).withFilter(Expression.eq(Expression.get("id"), Expression.literal("")))
    )
    s.addLayer(
        SymbolLayer("car", SRC_CAR).withProperties(
            PropertyFactory.iconImage(IMG_CAR),
            PropertyFactory.iconRotate(Expression.get("bearing")),
            PropertyFactory.iconRotationAlignment(Property.ICON_ROTATION_ALIGNMENT_MAP),
            PropertyFactory.iconPitchAlignment(Property.ICON_PITCH_ALIGNMENT_MAP),
            PropertyFactory.iconAllowOverlap(true),
            PropertyFactory.iconIgnorePlacement(true),
        )
    )
}
