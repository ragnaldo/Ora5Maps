package br.ora5maps.app.auto

import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.ItemList
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import br.ora5maps.app.trip.activeTripLine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Início: "Viagem ativa", "Postos perto" e, com viagem, "Postos na rota". */
class HomeScreen(carContext: CarContext, private val deps: CarDeps) : Screen(carContext) {
    init {
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) { deps.map?.frame = { null } }
        })
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                deps.session.active.map { it != null }.distinctUntilChanged().drop(1).collect { invalidate() }
            }
        }
    }

    private fun row(title: String, text: String, onClick: () -> Unit) =
        Row.Builder().setTitle(title).addText(text).setBrowsable(true).setOnClickListener(onClick).build()

    override fun onGetTemplate(): Template {
        val t = deps.session.active.value
        val list = ItemList.Builder()
            .addItem(row("Viagem ativa", t?.let(::activeTripLine) ?: "Nenhuma viagem ativa") { screenManager.push(TripScreen(carContext, deps)) })
            .addItem(row("Postos perto", "Os 6 mais perto de você") { screenManager.push(StationsScreen(carContext, deps, StationsScreen.Mode.NEAR)) })
        if (t != null) {
            list.addItem(row("Postos na rota", "Até 6 à frente, com a carga na chegada") {
                screenManager.push(StationsScreen(carContext, deps, StationsScreen.Mode.ROUTE))
            })
        }
        return ListTemplate.Builder().setTitle("Ora5Maps").setHeaderAction(Action.APP_ICON).setSingleList(list.build()).build()
    }
}
