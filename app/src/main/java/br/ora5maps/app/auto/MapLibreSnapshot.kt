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
    override suspend fun invoke(proj: MapProjection): Bitmap? = withContext(Dispatchers.Main) {
        MapLibre.getInstance(context)
        val ratio = proj.tileSize / 512f
        val opts = MapSnapshotter.Options((proj.widthPx / ratio).toInt(), (proj.heightPx / ratio).toInt())
            .withStyleBuilder(Style.Builder().fromUri(MAP_STYLE_URL))
            .withCameraPosition(
                CameraPosition.Builder()
                    .target(org.maplibre.android.geometry.LatLng(proj.center.lat, proj.center.lon))
                    .zoom(proj.zoom)
                    .build(),
            )
            .withPixelRatio(ratio)
            .withLogo(false)
        val snapshotter = MapSnapshotter(context, opts)
        withTimeoutOrNull(SNAPSHOT_TIMEOUT_MS) {
            suspendCancellableCoroutine { cont ->
                cont.invokeOnCancellation { snapshotter.cancel() }
                snapshotter.start({ snap -> if (cont.isActive) cont.resume(snap.bitmap) }, { _ -> if (cont.isActive) cont.resume(null) })
            }
        }
    }
}
