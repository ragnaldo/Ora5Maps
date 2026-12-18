package br.ora5maps.core.geo

import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sinh

/**
 * Web Mercator: coordenada → pixel numa imagem [widthPx]×[heightPx]. [center] cai no ponto
 * ([anchorX], [anchorY]) — o meio da imagem, ou o meio da área visível no carro.
 */
class MapProjection(
    val center: LatLng,
    val zoom: Double,
    val widthPx: Int,
    val heightPx: Int,
    val tileSize: Int = 512,
    val anchorX: Double = widthPx / 2.0,
    val anchorY: Double = heightPx / 2.0,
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
        (worldX(p.lon) - cx + anchorX).toFloat() to (worldY(p.lat) - cy + anchorY).toFloat()

    /** Pixel → coordenada (inverso de [toPixel]). */
    fun toLatLng(x: Double, y: Double): LatLng {
        val wx = x - anchorX + cx
        val wy = y - anchorY + cy
        val lon = wx / worldPx * 360.0 - 180.0
        val lat = atan(sinh(PI * (1 - 2 * wy / worldPx))) * 180.0 / PI
        return LatLng(lat, lon)
    }

    /** Coordenada no meio da imagem: alvo da câmera do snapshot. */
    fun middle(): LatLng = toLatLng(widthPx / 2.0, heightPx / 2.0)
}
