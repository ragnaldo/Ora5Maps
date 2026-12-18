package br.ora5maps.app.auto

import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.CarIcon
import androidx.car.app.model.GridItem
import androidx.car.app.model.GridTemplate
import androidx.car.app.model.ItemList
import androidx.car.app.model.Template
import androidx.core.graphics.drawable.IconCompat
import androidx.lifecycle.lifecycleScope
import br.ora5maps.app.R
import kotlinx.coroutines.launch

/** "Atualizar %": a carga real em um toque, sem digitar. */
class SocScreen(carContext: CarContext, private val deps: CarDeps) : Screen(carContext) {
    override fun onGetTemplate(): Template {
        val icon = CarIcon.Builder(IconCompat.createWithResource(carContext, R.drawable.ic_battery)).build()
        val items = ItemList.Builder()
        (1..10).map { it * 10 }.forEach { pct ->
            items.addItem(
                GridItem.Builder().setTitle("$pct%").setImage(icon).setOnClickListener {
                    lifecycleScope.launch {
                        deps.session.updateSoc(pct.toDouble())
                        screenManager.pop()
                    }
                }.build(),
            )
        }
        return GridTemplate.Builder().setTitle("Carga atual").setHeaderAction(Action.BACK).setSingleList(items.build()).build()
    }
}
