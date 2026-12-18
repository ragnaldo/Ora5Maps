package br.ora5maps.app.ui

import br.ora5maps.core.station.ConnectorType
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/** Formatação em português do Brasil (vírgula decimal). */
object Fmt {
    val PT_BR: Locale = Locale("pt", "BR")

    fun pct(v: Double) = "${v.roundToInt()}%"
    fun km(v: Double) = "${v.roundToInt()} km"
    fun kw(v: Double) = "${v.roundToInt()} kW"
    fun kwh(v: Double) = String.format(PT_BR, "%.1f kWh", v)
    fun kwhPer100(v: Double) = String.format(PT_BR, "%.1f kWh/100 km", v)
    fun minutes(v: Double) = "${v.roundToInt()} min"
    fun brl(v: Double) = "R$ " + String.format(PT_BR, "%.2f", v)
    fun brlWhole(v: Double) = "R$ ${v.roundToInt()}"
    fun pricePerKwh(v: Double) = brl(v) + "/kWh"
    fun hhmm(epochMs: Long): String = SimpleDateFormat("HH:mm", PT_BR).format(Date(epochMs))
    fun date(epochMs: Long): String = SimpleDateFormat("dd/MM/yyyy", PT_BR).format(Date(epochMs))

    /** "45 min" ou "5h26". */
    fun duration(min: Double): String {
        val total = min.roundToInt()
        return if (total < 60) "$total min" else "${total / 60}h" + String.format(PT_BR, "%02d", total % 60)
    }

    fun connector(t: ConnectorType) = when (t) {
        ConnectorType.CCS2 -> "CCS2"
        ConnectorType.TYPE2 -> "Tipo 2"
        ConnectorType.CHADEMO -> "CHAdeMO"
        ConnectorType.GBT -> "GB/T"
        ConnectorType.TYPE1 -> "Tipo 1"
        ConnectorType.CCS1 -> "CCS1"
        ConnectorType.OTHER -> "conector desconhecido"
    }
}
