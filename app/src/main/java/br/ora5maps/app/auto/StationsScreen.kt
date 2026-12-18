package br.ora5maps.app.auto

import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.CarColor
import androidx.car.app.model.CarLocation
import androidx.car.app.model.ItemList
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.MessageTemplate
import androidx.car.app.model.Metadata
import androidx.car.app.model.Pane
import androidx.car.app.model.PaneTemplate
import androidx.car.app.model.Place
import androidx.car.app.model.PlaceListMapTemplate
import androidx.car.app.model.PlaceMarker
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import androidx.car.app.navigation.model.MapController
import androidx.car.app.navigation.model.MapWithContentTemplate
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import br.ora5maps.app.ui.Fmt
import br.ora5maps.core.geo.Geo
import br.ora5maps.core.geo.LatLng
import br.ora5maps.core.plan.TripProgress
import br.ora5maps.core.route.positionAt
import br.ora5maps.core.station.Station
import br.ora5maps.core.station.bestConnectorFor
import br.ora5maps.core.station.corridor
import br.ora5maps.core.station.matches
import kotlin.math.roundToInt

private const val MAX_ROWS = 6

/** Postos perto (6 mais próximos) ou na rota (até 6 à frente, com a carga na chegada). */
class StationsScreen(carContext: CarContext, private val deps: CarDeps, private val mode: Mode) : Screen(carContext) {
    enum class Mode { NEAR, ROUTE }

    private class Entry(val station: Station, val distanceKm: Double, val line: CharSequence, val color: Int)

    init {
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                deps.map?.frame = ::mapFrame
                deps.map?.markDirty()
            }
        })
    }

    /** Onde o carro está: GPS, ou o km atual da viagem. */
    private fun here(): LatLng? =
        deps.me.value ?: deps.session.active.value?.let { it.request.route.positionAt(it.currentKm) }

    private fun entries(): List<Entry>? = if (mode == Mode.ROUTE) routeEntries() else nearEntries()

    private fun routeEntries(): List<Entry>? {
        val t = deps.session.active.value ?: return null
        val m = deps.model.value
        val est = TripProgress.estimatedSocPct(t, m)
        val reserve = t.request.reservePct
        return corridor(t.request.route, deps.stations.value, m.car, deps.settings.value.filter)
            .filter { it.routeKm > t.currentKm }
            .take(MAX_ROWS)
            .map { c ->
                val arrival = est - TripProgress.energyKwh(t, t.currentKm, c.routeKm, m) / m.car.usableKwh * 100.0
                val base = "${Fmt.connector(c.connector.type)} ${Fmt.kw(c.connector.kw ?: 0.0)} · chega com ${arrival.roundToInt()}%"
                val line = if (arrival < reserve) CarText.withBelowReserve(base) else base
                Entry(c.station, c.routeKm - t.currentKm + c.offsetKm, line, PinColor.forArrival(arrival, reserve))
            }
    }

    private fun nearEntries(): List<Entry>? {
        val me = here() ?: return null
        val f = deps.settings.value.filter
        val car = deps.model.value.car
        return deps.stations.value
            .filter { it.matches(f) }
            .map { it to Geo.distanceKm(me, it.pos) }
            .sortedBy { it.second }
            .take(MAX_ROWS)
            .map { (st, km) ->
                val c = st.bestConnectorFor(car, f)
                val line = c?.let { "${Fmt.connector(it.type)} ${it.kw?.let(Fmt::kw) ?: "potência desconhecida"}" } ?: "conector desconhecido"
                Entry(st, km, line, PinColor.GREEN)
            }
    }

    private fun mapFrame(): MapFrame? {
        val me = here() ?: return null
        val pins = entries().orEmpty().mapIndexed { i, e -> Pin(e.station.pos, "${i + 1}", e.color) }
        val heading = deps.session.active.value?.let { t ->
            Geo.bearingDeg(t.request.route.positionAt(t.currentKm), t.request.route.positionAt(t.currentKm + 0.3)).toFloat()
        } ?: deps.bearing.value ?: 0f
        return MapFrame(deps.session.active.value, me, heading, pins, zoom = 9.0)
    }

    private fun row(e: Entry, index: Int, withPlace: Boolean): Row {
        val b = Row.Builder().setTitle(e.station.name)
            .addText("${CarText.place(e.station)} · ${Fmt.km(e.distanceKm)}")
            .addText(e.line)
            .setBrowsable(true)
            .setOnClickListener { screenManager.push(StationScreen(carContext, e.station)) }
        if (withPlace) {
            val color = when (e.color) { PinColor.RED -> CarColor.RED; PinColor.AMBER -> CarColor.YELLOW; else -> CarColor.GREEN }
            val marker = PlaceMarker.Builder().setLabel("${index + 1}").setColor(color).build()
            b.setMetadata(Metadata.Builder().setPlace(Place.Builder(CarLocation.create(e.station.pos.lat, e.station.pos.lon)).setMarker(marker).build()).build())
        }
        return b.build()
    }

    override fun onGetTemplate(): Template {
        val title = if (mode == Mode.ROUTE) "Postos na rota" else "Postos perto"
        val list = entries()
            ?: return MessageTemplate.Builder(if (mode == Mode.ROUTE) CarText.noTrip else "Sem localização no momento")
                .setTitle(title).setHeaderAction(Action.BACK).build()
        val own = deps.ownMap()
        val items = ItemList.Builder().setNoItemsMessage("Nenhum posto compatível")
        list.forEachIndexed { i, e -> items.addItem(row(e, i, withPlace = !own)) }
        if (!own) {
            // Pinos desenhados pelo Android Auto (sem o carro 3D).
            val b = PlaceListMapTemplate.Builder().setTitle(title).setHeaderAction(Action.BACK).setItemList(items.build())
            here()?.let { b.setAnchor(Place.Builder(CarLocation.create(it.lat, it.lon)).build()) }
            return b.build()
        }
        val content = ListTemplate.Builder().setTitle(title).setHeaderAction(Action.BACK).setSingleList(items.build()).build()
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
