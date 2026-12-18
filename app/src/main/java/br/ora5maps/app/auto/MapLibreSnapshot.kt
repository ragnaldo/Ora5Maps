package br.ora5maps.app.auto

import android.content.Context
import android.graphics.Bitmap
import br.ora5maps.app.map.MAP_STYLE_URL
import br.ora5maps.core.geo.MapProjection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.maps.Style
import org.maplibre.android.snapshotter.MapSnapshotter
import kotlin.coroutines.resume

private const val SNAPSHOT_TIMEOUT_MS = 15_000L

/** Imagem do mapa (estilo liberty do OpenFreeMap) para a área da projeção. `null` se falhar. */
class MapLibreSnapshot(private val context: Context) : suspend (MapProjection) -> Bitmap? {
    private var current: MapSnapshotter? = null
    private var lastRatio = 0f

    override suspend fun invoke(proj: MapProjection): Bitmap? = withContext(Dispatchers.Main) {
        MapLibre.getInstance(context)
        val ratio = proj.tileSize / 512f
        val w = (proj.widthPx / ratio).toInt()
        val h = (proj.heightPx / ratio).toInt()
        val camera = CameraPosition.Builder()
            .target(proj.middle().let { org.maplibre.android.geometry.LatLng(it.lat, it.lon) })
            .zoom(proj.zoom)
            .build()
        // Um snapshotter só, reaproveitado: criar um por quadro refaz o contexto de desenho e o estilo.
        val snapshotter = current?.takeIf { lastRatio == ratio }?.apply {
            setSize(w, h)
            setCameraPosition(camera)
        } ?: MapSnapshotter(
            context,
            MapSnapshotter.Options(w, h)
                .withStyleBuilder(Style.Builder().fromUri(MAP_STYLE_URL))
                .withCameraPosition(camera)
                .withPixelRatio(ratio)
                .withLogo(false),
        ).also { current = it; lastRatio = ratio }
        withTimeoutOrNull(SNAPSHOT_TIMEOUT_MS) {
            suspendCancellableCoroutine { cont ->
                cont.invokeOnCancellation { snapshotter.cancel() }
                snapshotter.start({ snap -> if (cont.isActive) cont.resume(snap.bitmap) }, { _ -> if (cont.isActive) cont.resume(null) })
            }
        }
    }
}
