package br.ora5maps.app.auto

import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.car.app.CarContext
import androidx.car.app.CarToast
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.CarColor
import androidx.car.app.model.CarIcon
import androidx.car.app.model.MessageTemplate
import androidx.car.app.model.Pane
import androidx.car.app.model.PaneTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import androidx.car.app.navigation.model.MapController
import androidx.car.app.navigation.model.MapWithContentTemplate
import androidx.core.graphics.drawable.IconCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import br.ora5maps.app.R
import br.ora5maps.app.trip.PlanUi
import br.ora5maps.app.trip.noPathText
import br.ora5maps.app.ui.Fmt
import br.ora5maps.core.geo.Geo
import br.ora5maps.core.geo.LatLng
import br.ora5maps.core.maps.MapsLinks
import br.ora5maps.core.plan.ActiveTrip
import br.ora5maps.core.plan.TripProgress
import br.ora5maps.core.route.positionAt
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.roundToInt

/** Abre o Google Maps navegando até [pos] (intent de navegação do Android Auto). */
fun CarContext.navigateTo(pos: LatLng, label: String) {
    startCarApp(Intent(CarContext.ACTION_NAVIGATE, Uri.parse(MapsLinks.geoUri(pos, label))))
}

/** Imagem do painel: a foto do dono ou a ilustração do Ora 5. */
fun CarContext.carImage(photoPath: String?): CarIcon {
    val bmp = photoPath?.let { File(it) }?.takeIf { it.exists() }?.let {
        BitmapFactory.decodeFile(it.path, BitmapFactory.Options().apply { inSampleSize = 4 })
    }
    val icon = bmp?.let { IconCompat.createWithBitmap(it) } ?: IconCompat.createWithResource(this, R.drawable.ora_car)
    return CarIcon.Builder(icon).build()
}

/** Viagem ativa: próxima parada, chegada, recarga e destino. */
class TripScreen(carContext: CarContext, private val deps: CarDeps) : Screen(carContext) {
    private var photoKey: String? = null
    private var photo: CarIcon? = null

    init {
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                deps.map?.frame = ::mapFrame
                deps.map?.markDirty()
            }
        })
        // Só redesenha quando muda o km inteiro, a etapa, a carga ou o aviso (limites do Android Auto).
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                combine(deps.session.active, deps.model) { t, m ->
                    t?.let { listOf(it.currentKm.toInt(), it.legIndex, TripProgress.estimatedSocPct(it, m).roundToInt(), it.needsReplan, it.offRoute, it.plan.hashCode()) }
                }.distinctUntilChanged().drop(1).collect { invalidate() }
            }
        }
    }

    /** Carro no km atual, rota à frente e paradas que faltam (zoom 12). */
    private fun mapFrame(): MapFrame? {
        val t = deps.session.active.value ?: return null
        val route = t.request.route
        val here = route.positionAt(t.currentKm)
        val heading = Geo.bearingDeg(here, route.positionAt(t.currentKm + 0.3)).toFloat()
        val pins = t.plan.stops.withIndex().drop(t.legIndex).map { (i, s) ->
            Pin(s.station.pos, "${i + 1}", PinColor.forArrival(s.arrivalSocPct, t.request.reservePct))
        }
        return MapFrame(t, deps.me.value ?: here, heading, pins, zoom = 12.0)
    }

    private fun image(): CarIcon {
        val path = deps.settings.value.carPhotoPath
        val key = path?.let { "$it@${File(it).lastModified()}" }
        if (photo == null || key != photoKey) { photo = carContext.carImage(path); photoKey = key }
        return photo!!
    }

    private fun action(title: String, primary: Boolean = false, onClick: () -> Unit): Action {
        val b = Action.Builder().setTitle(title).setOnClickListener(onClick)
        if (primary) b.setBackgroundColor(CarColor.RED).setFlags(Action.FLAG_PRIMARY)
        return b.build()
    }

    private fun replan() {
        lifecycleScope.launch {
            val text = when (val r = deps.session.replanFromHere()) {
                is PlanUi.Ready -> "Plano refeito a partir daqui"
                is PlanUi.NoPath -> noPathText(r)
                is PlanUi.Error -> r.message
                else -> null
            }
            text?.let { CarToast.makeText(carContext, it, CarToast.LENGTH_LONG).show() }
            invalidate()
        }
    }

    override fun onGetTemplate(): Template {
        val t = deps.session.active.value
            ?: return MessageTemplate.Builder(CarText.noTrip).setTitle("Viagem ativa").setHeaderAction(Action.BACK).build()
        val m = deps.model.value
        val now = deps.now()
        val stop = TripProgress.nextStop(t)
        val reserve = t.request.reservePct
        val routeEnd = t.request.route.distanceKm
        val nextKm = stop?.routeKm ?: routeEnd
        val etaNext = now + (TripProgress.minutesBetween(t, t.currentKm, nextKm, m) * 60_000).toLong()
        val arrive = TripProgress.arrivalAtNextPct(t, m)
        val below = arrive < reserve
        val pane = Pane.Builder().setImage(image())

        if (t.needsReplan) pane.addRow(Row.Builder().setTitle(CarText.askReplan).addText(CarText.red("Carga informada menor que a prevista")).build())
        if (stop != null) {
            val remaining = t.plan.stops.drop(t.legIndex)
            val destEta = now + ((TripProgress.minutesBetween(t, t.currentKm, routeEnd, m) + remaining.sumOf { it.chargeMinutes }) * 60_000).toLong()
            pane.addRow(
                Row.Builder().setTitle(CarText.nextStop(stop.station.name))
                    .addText(CarText.stopLine(TripProgress.kmToNext(t).roundToInt(), Fmt.hhmm(etaNext), (stop.connector.kw ?: 0.0).roundToInt()))
                    .build(),
            )
            val arriveText = CarText.arrive(arrive.roundToInt())
            pane.addRow(
                Row.Builder().setTitle(CarText.atStop)
                    .addText(if (below) CarText.withBelowReserve(arriveText) else arriveText)
                    .addText("${CarText.charge(stop.targetSocPct.roundToInt(), stop.chargeMinutes.roundToInt())} · ${Fmt.brl(stop.cost)}")
                    .build(),
            )
            pane.addRow(
                Row.Builder().setTitle(CarText.destinationTitle)
                    .addText(CarText.destination(Fmt.hhmm(destEta), t.plan.arrivalSocPct.roundToInt()))
                    .addText("${Fmt.km(routeEnd - t.currentKm)} até o destino")
                    .build(),
            )
        } else {
            val left = "${Fmt.km(TripProgress.kmToNext(t))} até o destino"
            pane.addRow(
                Row.Builder().setTitle(CarText.destinationTitle)
                    .addText(CarText.destination(Fmt.hhmm(etaNext), arrive.roundToInt()))
                    .addText(if (below) CarText.withBelowReserve(left) else left)
                    .build(),
            )
        }

        val navTitle = if (stop != null) "Navegar até a parada" else "Navegar até o destino"
        val navigate = { navigateTo(t) }
        if (t.needsReplan) {
            pane.addAction(action("Replanejar", primary = true, onClick = ::replan))
            pane.addAction(action(navTitle, onClick = navigate))
        } else {
            pane.addAction(action(navTitle, primary = true, onClick = navigate))
            pane.addAction(action("Atualizar %") { screenManager.push(SocScreen(carContext, deps)) })
        }

        val strip = ActionStrip.Builder()
            .addAction(action("Postos na rota") { screenManager.push(StationsScreen(carContext, deps, StationsScreen.Mode.ROUTE)) })
        if (stop != null) strip.addAction(action("Próxima etapa") { lifecycleScope.launch { deps.session.nextLeg(); invalidate() } })

        if (!deps.ownMap()) {
            // Sem o mapa próprio: o painel inteiro. A faixa do painel aceita um só botão com texto:
            // "Próxima etapa" enquanto houver parada; "Postos na rota" continua no Início.
            val one = if (stop != null) action("Próxima etapa") { lifecycleScope.launch { deps.session.nextLeg(); invalidate() } }
            else action("Postos na rota") { screenManager.push(StationsScreen(carContext, deps, StationsScreen.Mode.ROUTE)) }
            return PaneTemplate.Builder(pane.build()).setTitle("Viagem ativa").setHeaderAction(Action.BACK)
                .setActionStrip(ActionStrip.Builder().addAction(one).build()).build()
        }
        val content = PaneTemplate.Builder(pane.build()).setTitle("Viagem ativa").setHeaderAction(Action.BACK).build()
        return MapWithContentTemplate.Builder()
            .setContentTemplate(content)
            .setMapController(MapController.Builder().build())
            .setActionStrip(strip.build())
            .build()
    }

    private fun navigateTo(t: ActiveTrip) {
        val stop = TripProgress.nextStop(t)
        if (stop != null) carContext.navigateTo(stop.station.pos, stop.station.name)
        else carContext.navigateTo(t.request.route.points.last().pos, "Destino")
    }
}
