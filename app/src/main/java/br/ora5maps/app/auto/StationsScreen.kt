package br.ora5maps.app.auto

import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.CarColor
import androidx.car.app.model.ItemList
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.MessageTemplate
import androidx.car.app.model.Pane
import androidx.car.app.model.PaneTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import androidx.car.app.navigation.model.MapController
import androidx.car.app.navigation.model.MapWithContentTemplate
import br.ora5maps.app.ui.Fmt
import br.ora5maps.core.geo.Geo
import br.ora5maps.core.plan.TripProgress
import br.ora5maps.core.station.Station
import br.ora5maps.core.station.bestConnectorFor
import br.ora5maps.core.station.corridor
import br.ora5maps.core.station.matches
import kotlin.math.roundToInt

private const val MAX_ROWS = 6

/** Postos perto (6 mais próximos) ou na rota (até 6 à frente, com a carga na chegada). */
class StationsScreen(carContext: CarContext, private val deps: CarDeps, private val mode: Mode) : Screen(carContext) {
    enum class Mode { NEAR, ROUTE }

    private fun row(s: Station, distanceKm: Double, line: CharSequence) =
        Row.Builder().setTitle(s.name)
            .addText("${CarText.place(s)} · ${Fmt.km(distanceKm)}")
            .addText(line)
            .setBrowsable(true)
            .setOnClickListener { screenManager.push(StationScreen(carContext, s)) }
            .build()

    private fun routeRows(list: ItemList.Builder): Boolean {
        val t = deps.session.active.value ?: return false
        val m = deps.model.value
        val s = deps.settings.value
        val est = TripProgress.estimatedSocPct(t, m)
        corridor(t.request.route, deps.stations.value, m.car, s.filter)
            .filter { it.routeKm > t.currentKm }
            .take(MAX_ROWS)
            .forEach { c ->
                val arrival = est - TripProgress.energyKwh(t, t.currentKm, c.routeKm, m) / m.car.usableKwh * 100.0
                val base = "${Fmt.connector(c.connector.type)} ${Fmt.kw(c.connector.kw ?: 0.0)} · chega com ${arrival.roundToInt()}%"
                val line = if (arrival < t.request.reservePct) CarText.withBelowReserve(base) else base
                list.addItem(row(c.station, c.routeKm - t.currentKm + c.offsetKm, line))
            }
        return true
    }

    private fun nearRows(list: ItemList.Builder): Boolean {
        val me = deps.me.value ?: return false
        val s = deps.settings.value
        val car = deps.model.value.car
        deps.stations.value
            .filter { it.matches(s.filter) }
            .map { it to Geo.distanceKm(me, it.pos) }
            .sortedBy { it.second }
            .take(MAX_ROWS)
            .forEach { (st, km) ->
                val c = st.bestConnectorFor(car, s.filter)
                val line = c?.let { "${Fmt.connector(it.type)} ${it.kw?.let(Fmt::kw) ?: "potência desconhecida"}" } ?: "conector desconhecido"
                list.addItem(row(st, km, line))
            }
        return true
    }

    override fun onGetTemplate(): Template {
        val title = if (mode == Mode.ROUTE) "Postos na rota" else "Postos perto"
        val list = ItemList.Builder().setNoItemsMessage("Nenhum posto compatível")
        val ok = if (mode == Mode.ROUTE) routeRows(list) else nearRows(list)
        if (!ok) {
            val msg = if (mode == Mode.ROUTE) CarText.noTrip else "Sem localização no momento"
            return MessageTemplate.Builder(msg).setTitle(title).setHeaderAction(Action.BACK).build()
        }
        val content = ListTemplate.Builder().setTitle(title).setHeaderAction(Action.BACK).setSingleList(list.build()).build()
        return MapWithContentTemplate.Builder()
            .setContentTemplate(content)
            .setMapController(MapController.Builder().build())
            .build()
    }
}

/** Detalhe do posto com "Navegar". */
class StationScreen(carContext: CarContext, private val s: Station) : Screen(carContext) {
    override fun onGetTemplate(): Template {
        val pane = Pane.Builder()
            .addRow(Row.Builder().setTitle(s.name).addText(s.address.ifBlank { CarText.place(s) }).build())
            .addRow(
                Row.Builder().setTitle("Conectores")
                    .addText(s.connectors.joinToString(" · ") { c -> "${Fmt.connector(c.type)} ${c.kw?.let(Fmt::kw) ?: "?"} ×${c.count}" })
                    .build(),
            )
        val price = s.pricePerKwh?.let(Fmt::pricePerKwh) ?: s.priceText
        if (!price.isNullOrBlank()) pane.addRow(Row.Builder().setTitle("Preço").addText(price).build())
        if (s.operational == false) pane.addRow(Row.Builder().setTitle("Situação").addText(CarText.red("Fora de operação")).build())
        pane.addAction(
            Action.Builder().setTitle("Navegar").setBackgroundColor(CarColor.RED).setFlags(Action.FLAG_PRIMARY)
                .setOnClickListener { carContext.navigateTo(s.pos, s.name) }.build(),
        )
        return PaneTemplate.Builder(pane.build()).setTitle(CarText.place(s)).setHeaderAction(Action.BACK).build()
    }
}
