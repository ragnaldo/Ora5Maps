package br.ora5maps.app.auto

import android.text.SpannableString
import android.text.Spanned
import androidx.car.app.model.CarColor
import androidx.car.app.model.ForegroundCarColorSpan
import br.ora5maps.core.station.Station

/** Textos da tela do carro, iguais à maquete. */
object CarText {
    fun nextStop(name: String) = "Próxima parada: $name"
    fun stopLine(km: Int, eta: String, kw: Int) = "$km km · chegada $eta · CCS2 $kw kW"
    fun arrive(pct: Int) = "Chega com $pct%"
    fun charge(target: Int, min: Int) = "Carregar até $target% · $min min"
    fun destination(eta: String, pct: Int) = "Chegada $eta · chega com $pct%"

    /** Títulos fixos: o host conta título novo como outra tela (limite de passos). */
    const val atStop = "Na parada"
    const val destinationTitle = "Destino"
    const val belowReserve = "abaixo da reserva"
    const val noTrip = "Nenhuma viagem ativa. Planeje no celular."
    const val askReplan = "Carga abaixo do previsto: replanejar?"

    /** Texto todo em vermelho. */
    fun red(text: String): CharSequence = SpannableString(text).apply {
        setSpan(ForegroundCarColorSpan.create(CarColor.RED), 0, length, Spanned.SPAN_INCLUSIVE_EXCLUSIVE)
    }

    /** "base · abaixo da reserva", com o aviso em vermelho. */
    fun withBelowReserve(base: String): CharSequence {
        val full = "$base · $belowReserve"
        return SpannableString(full).apply {
            setSpan(ForegroundCarColorSpan.create(CarColor.RED), base.length + 3, full.length, Spanned.SPAN_INCLUSIVE_EXCLUSIVE)
        }
    }

    /** "Queluz/SP" a partir de "Rua X, Queluz - SP"; sem cidade, o endereço. */
    fun place(s: Station): String {
        val town = s.address.split(", ").lastOrNull { it.contains(" - ") }
        return town?.replace(" - ", "/") ?: s.address.ifBlank { s.name }
    }
}
