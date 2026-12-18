package br.ora5maps.app.auto

import android.os.Looper
import androidx.car.app.OnDoneCallback
import androidx.car.app.model.Action
import androidx.car.app.model.CarText
import androidx.car.app.model.GridItem
import androidx.car.app.model.GridTemplate
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.MessageTemplate
import androidx.car.app.model.OnClickDelegate
import androidx.car.app.model.PaneTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import androidx.car.app.navigation.model.MapWithContentTemplate
import androidx.car.app.testing.TestCarContext
import androidx.test.core.app.ApplicationProvider
import br.ora5maps.app.data.AppSettings
import br.ora5maps.app.testing.TestContainer
import br.ora5maps.app.testing.straightRoute
import br.ora5maps.core.car.Ora5
import br.ora5maps.core.car.Ora5Version
import br.ora5maps.core.energy.ConsumptionModel
import br.ora5maps.core.geo.LatLng
import br.ora5maps.core.plan.PlanRequest
import br.ora5maps.core.plan.PlanResult
import br.ora5maps.core.plan.TripPlanner
import br.ora5maps.core.route.positionAt
import br.ora5maps.core.station.StationFilter
import br.ora5maps.core.station.corridor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.robolectric.Shadows.shadowOf

const val NOW = 1_797_588_000_000L

/** Rota de 432 km com postos; a parada planejada é o "Eletroposto Queluz/SP" (km 245). */
class AutoFixture {
    val route = straightRoute(432.0)
    val container = TestContainer(route, listOf(120.0, 180.0, 220.0, 245.0, 300.0), mapOf(245.0 to "Eletroposto Queluz/SP"))
    val session get() = container.trip
    val model = ConsumptionModel(Ora5.preset(Ora5Version.BEV58))
    val stations = runBlocking { container.stations.all().first() }
    val carContext: TestCarContext = TestCarContext.createCarContext(ApplicationProvider.getApplicationContext())

    fun deps(activeAtKm: Double? = 150.0, me: LatLng? = activeAtKm?.let { route.positionAt(it) }): CarDeps {
        if (activeAtKm != null) runBlocking {
            val c = corridor(route, stations, model.car, StationFilter())
            val req = PlanRequest(route, 92.0, departureEpochMs = NOW, requiredStopIds = setOf("s245"))
            session.start(req, TripPlanner(model).plan(req, c) as PlanResult.Ok)
            session.onLocation(route.positionAt(activeAtKm))
        }
        return CarDeps(session, MutableStateFlow(AppSettings()), MutableStateFlow(model), MutableStateFlow(stations), MutableStateFlow(me), now = { NOW })
    }
}

fun unwrap(t: Template): Template = (t as? MapWithContentTemplate)?.contentTemplate ?: t

fun paneTexts(t: Template): List<String> =
    (unwrap(t) as PaneTemplate).pane.rows.flatMap { r -> listOf(r.title.toString()) + r.texts.map(CarText::toString) }

fun allActions(t: Template): List<Action> = buildList {
    (t as? MapWithContentTemplate)?.actionStrip?.let { addAll(it.actions) }
    (unwrap(t) as? PaneTemplate)?.let { addAll(it.pane.actions); it.actionStrip?.let { s -> addAll(s.actions) } }
    (unwrap(t) as? MessageTemplate)?.let { addAll(it.actions) }
}

fun listRows(t: Template): List<Row> = (unwrap(t) as ListTemplate).singleList!!.items.map { it as Row }

fun messageText(t: Template): String = (unwrap(t) as MessageTemplate).message.toString()

fun gridItems(t: Template): List<GridItem> = (unwrap(t) as GridTemplate).singleList!!.items.map { it as GridItem }

fun click(d: OnClickDelegate) {
    d.sendClick(object : OnDoneCallback {})
    shadowOf(Looper.getMainLooper()).idle()
}

fun clickAction(t: Template, title: String) = click(allActions(t).first { it.title.toString() == title }.onClickDelegate!!)
