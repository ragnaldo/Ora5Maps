package br.ora5maps.app.auto

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.view.Surface
import androidx.car.app.AppManager
import androidx.car.app.CarContext
import androidx.car.app.SurfaceCallback
import androidx.car.app.SurfaceContainer
import androidx.core.content.ContextCompat
import br.ora5maps.app.R
import br.ora5maps.core.geo.Geo
import br.ora5maps.core.geo.LatLng
import br.ora5maps.core.geo.MapProjection
import br.ora5maps.core.plan.ActiveTrip
import br.ora5maps.core.route.sliceFrom
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.hypot

/** Cores dos pinos (iguais às do app). */
object PinColor {
    const val GREEN = 0xFF12A46A.toInt()
    const val AMBER = 0xFFE9A23B.toInt()
    const val RED = 0xFFD7263D.toInt()
    const val ROUTE = 0xFF1F6FD1.toInt()

    /** Verde; âmbar perto da reserva (até 5 pontos acima); vermelho abaixo. */
    fun forArrival(arrivalPct: Double, reservePct: Double): Int = when {
        arrivalPct < reservePct -> RED
        arrivalPct < reservePct + 5 -> AMBER
        else -> GREEN
    }
}

data class Pin(val pos: LatLng, val label: String, val color: Int)

/** O que desenhar: posição e rumo do carro, rota da viagem (se houver), pinos e zoom. */
data class MapFrame(val trip: ActiveTrip?, val me: LatLng, val headingDeg: Float, val pins: List<Pin>, val zoom: Double)

data class Overlay(val routePx: List<Pair<Float, Float>>, val pinsPx: List<Pair<Float, Float>>, val carPx: Pair<Float, Float>)

/** Pixels da rota à frente (a partir do km atual), dos pinos e do carro. Pula pontos a menos de 2 px. */
fun overlayPositions(proj: MapProjection, trip: ActiveTrip?, me: LatLng, pins: List<LatLng>): Overlay {
    val route = mutableListOf<Pair<Float, Float>>()
    trip?.let { t ->
        for (p in t.request.route.sliceFrom(t.currentKm).points) {
            val px = proj.toPixel(p.pos)
            val last = route.lastOrNull()
            if (last == null || hypot(px.first - last.first, px.second - last.second) >= 2f) route += px
        }
    }
    return Overlay(route, pins.map(proj::toPixel), proj.toPixel(me))
}

/**
 * Mapa próprio na superfície do Android Auto: snapshot do MapLibre (OpenFreeMap) e,
 * por cima, a rota, os pinos numerados e o Ora 5 girado pelo rumo.
 */
class CarMapRenderer(
    private val carContext: CarContext,
    private val snapshot: suspend (MapProjection) -> Bitmap?,
) : SurfaceCallback {
    companion object {
        const val MAX_FAILURES = 3
        const val MIN_MOVE_M = 30.0
        const val PERIOD_MS = 2_000L
        private const val DEFAULT_W = 800
        private const val DEFAULT_H = 480
    }

    var frame: () -> MapFrame? = { null }

    /** Mapa próprio ligado em Ajustes; desligado, nada de snapshot (economiza rede e bateria). */

    var enabled: () -> Boolean = { true }
    var onFallback: () -> Unit = {}
    var failures = 0
        private set
    var fellBack = false
        private set

    private var surface: Surface? = null
    private var width = 0
    private var height = 0
    private var dpi = 160
    private var visible: Rect? = null
    private var dirty = true
    private var lastDrawn: MapFrame? = null
    private var job: Job? = null
    private val carBitmap: Bitmap? by lazy {
        ContextCompat.getDrawable(carContext, R.drawable.ora_car)?.let { d ->
            val size = (56 * dpi / 160f).toInt().coerceAtLeast(32)
            Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).also { b -> d.setBounds(0, 0, size, size); d.draw(Canvas(b)) }
        }
    }

    /** Liga na superfície e redesenha a cada 2 s, se o carro andou ≥ 30 m ou algo mudou. */
    fun start(scope: CoroutineScope) {
        carContext.getCarService(AppManager::class.java).setSurfaceCallback(this)
        job?.cancel()
        job = scope.launch {
            while (isActive) {
                if (!fellBack && needsRedraw()) renderOnce()
                delay(PERIOD_MS)
            }
        }
    }

    fun stop() {
        job?.cancel(); job = null
        carContext.getCarService(AppManager::class.java).setSurfaceCallback(null)
    }

    /** A lista ou a tela mudou: redesenhar no próximo ciclo. */
    fun markDirty() { dirty = true }

    private fun needsRedraw(): Boolean {
        val f = frame() ?: return false
        val last = lastDrawn ?: return true
        if (dirty) return true
        if (f.pins != last.pins || f.zoom != last.zoom || f.trip?.legIndex != last.trip?.legIndex) return true
        return Geo.distanceKm(f.me, last.me) * 1000 >= MIN_MOVE_M
    }

    /** Um ciclo: snapshot + desenho. Três falhas seguidas ligam o modo de pinos do Android Auto. */
    suspend fun renderOnce() {
        if (!enabled()) return
        val f = frame() ?: return
        val w = if (width > 0) width else DEFAULT_W
        val h = if (height > 0) height else DEFAULT_H
        val ratio = dpi / 160f
        // O carro fica no meio da área que o painel do Android Auto não cobre.
        val v = visible?.takeIf { !it.isEmpty }
        val proj = MapProjection(
            f.me, f.zoom, w, h, (512 * ratio).toInt(),
            anchorX = v?.exactCenterX()?.toDouble() ?: (w / 2.0),
            anchorY = v?.exactCenterY()?.toDouble() ?: (h / 2.0),
        )
        val bmp = try { snapshot(proj) } catch (e: Exception) { null }
        if (bmp == null) {
            failures++
            if (failures >= MAX_FAILURES && !fellBack) { fellBack = true; onFallback() }
            return
        }
        failures = 0
        dirty = false
        lastDrawn = f
        draw(bmp, proj, f)
    }

    private fun draw(map: Bitmap, proj: MapProjection, f: MapFrame) {
        val s = surface?.takeIf { it.isValid } ?: return
        val canvas = try { s.lockCanvas(null) } catch (e: Exception) { return }
        try {
            canvas.drawColor(Color.WHITE)
            canvas.drawBitmap(map, null, Rect(0, 0, proj.widthPx, proj.heightPx), null)
            val o = overlayPositions(proj, f.trip, f.me, f.pins.map { it.pos })
            val ratio = dpi / 160f
            if (o.routePx.size >= 2) {
                val path = Path().apply {
                    moveTo(o.routePx[0].first, o.routePx[0].second)
                    o.routePx.drop(1).forEach { lineTo(it.first, it.second) }
                }
                val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND }
                canvas.drawPath(path, stroke.apply { color = Color.WHITE; strokeWidth = 10 * ratio })
                canvas.drawPath(path, stroke.apply { color = PinColor.ROUTE; strokeWidth = 6 * ratio })
            }
            val fill = Paint(Paint.ANTI_ALIAS_FLAG)
            val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textAlign = Paint.Align.CENTER; textSize = 13 * ratio; isFakeBoldText = true }
            o.pinsPx.forEachIndexed { i, (x, y) ->
                val pin = f.pins[i]
                canvas.drawCircle(x, y, 13 * ratio, fill.apply { color = Color.WHITE })
                canvas.drawCircle(x, y, 11 * ratio, fill.apply { color = pin.color })
                canvas.drawText(pin.label, x, y + 4.5f * ratio, text)
            }
            carBitmap?.let { car ->
                val (x, y) = o.carPx
                canvas.drawCircle(x + 3 * ratio, y + 5 * ratio, car.width / 2.6f, fill.apply { color = 0x40000000 })
                canvas.save()
                canvas.rotate(f.headingDeg, x, y)
                canvas.drawBitmap(car, x - car.width / 2f, y - car.height / 2f, null)
                canvas.restore()
            }
        } finally {
            s.unlockCanvasAndPost(canvas)
        }
    }

    override fun onSurfaceAvailable(container: SurfaceContainer) {
        surface = container.surface; width = container.width; height = container.height; dpi = container.dpi.takeIf { it > 0 } ?: 160
        dirty = true
    }

    override fun onVisibleAreaChanged(visibleArea: Rect) { visible = visibleArea; dirty = true }

    override fun onSurfaceDestroyed(container: SurfaceContainer) { surface = null }
}
