package br.ora5maps.core.geo

import kotlin.math.PI
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sin

/** Web Mercator: coordenada → pixel numa imagem [widthPx]×[heightPx] centrada em [center]. */
class MapProjection(
    val center: LatLng,
    val zoom: Double,
    val widthPx: Int,
    val heightPx: Int,
    val tileSize: Int = 512,
) {
    private val worldPx = tileSize * 2.0.pow(zoom)
    private val cx = worldX(center.lon)
    private val cy = worldY(center.lat)

    private fun worldX(lon: Double) = (lon + 180.0) / 360.0 * worldPx

    private fun worldY(lat: Double): Double {
        val s = sin(lat * PI / 180.0).coerceIn(-0.9999, 0.9999)
        return (0.5 - ln((1 + s) / (1 - s)) / (4 * PI)) * worldPx
    }

    fun toPixel(p: LatLng): Pair<Float, Float> =
        (worldX(p.lon) - cx + widthPx / 2.0).toFloat() to (worldY(p.lat) - cy + heightPx / 2.0).toFloat()
}
