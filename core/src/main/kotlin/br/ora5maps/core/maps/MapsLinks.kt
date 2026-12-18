package br.ora5maps.core.maps

import br.ora5maps.core.geo.LatLng
import java.util.Locale

/** Links para o Google Maps. Coordenadas sempre com ponto (Locale.US). */
object MapsLinks {
    /** O link web do Maps aceita no máximo 3 paradas intermediárias. */
    const val MAX_WAYPOINTS = 3

    private fun fmt(p: LatLng) = String.format(Locale.US, "%.6f,%.6f", p.lat, p.lon)

    fun geoUri(pos: LatLng, label: String): String {
        val clean = label.replace("(", "").replace(")", "").trim()
        return "geo:0,0?q=${fmt(pos)}($clean)"
    }

    fun navigationUri(pos: LatLng): String = "google.navigation:q=${fmt(pos)}"

    /** Rota inteira; com mais de 3 paradas, só o primeiro trecho (até a primeira parada). */
    fun fullRoute(origin: LatLng, dest: LatLng, stops: List<LatLng>): String {
        val sb = StringBuilder("https://www.google.com/maps/dir/?api=1")
        sb.append("&origin=").append(fmt(origin))
        if (stops.size > MAX_WAYPOINTS) {
            sb.append("&destination=").append(fmt(stops.first()))
        } else {
            sb.append("&destination=").append(fmt(dest))
            if (stops.isNotEmpty()) sb.append("&waypoints=").append(stops.joinToString("%7C") { fmt(it) })
        }
        sb.append("&travelmode=driving")
        return sb.toString()
    }
}
