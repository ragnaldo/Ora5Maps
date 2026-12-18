package br.ora5maps.core.car

import kotlinx.serialization.Serializable

/** Faixa da curva DC: de [fromPct] a [toPct] o carro aceita no máximo [kw]. */
@Serializable
data class ChargeBand(val fromPct: Double, val toPct: Double, val kw: Double)

@Serializable
data class ChargeCurve(val bands: List<ChargeBand>)

/** Perda na recarga: paga-se 5% a mais do que entra na bateria. */
const val CHARGING_LOSS = 1.05
