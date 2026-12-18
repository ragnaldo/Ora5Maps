package br.ora5maps.app.auto

import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.constraints.ConstraintManager
import androidx.car.app.model.Action
import androidx.car.app.model.CarIcon
import androidx.car.app.model.GridItem
import androidx.car.app.model.GridTemplate
import androidx.car.app.model.ItemList
import androidx.car.app.model.Template
import androidx.core.graphics.drawable.IconCompat
import br.ora5maps.app.R
import kotlin.math.ceil

/** "Atualizar %": a carga real em um toque, sem digitar. */
/** Passos da grade terminando em 100%: de 10 em 10, ou maiores se o host mostra menos itens. */
fun socSteps(limit: Int): List<Int> {
    val step = ceil(10.0 / limit.coerceAtLeast(1)).toInt() * 10
    return (100 downTo 1 step step).toList().reversed()
}

/** Quantos itens o host aceita na grade; sem resposta, 10. */
private fun hostGridLimit(context: CarContext): Int = runCatching {
    context.getCarService(ConstraintManager::class.java).getContentLimit(ConstraintManager.CONTENT_LIMIT_TYPE_GRID)
}.getOrDefault(10)

class SocScreen(
    carContext: CarContext,
    private val deps: CarDeps,
    private val gridLimit: () -> Int = { hostGridLimit(carContext) },
) : Screen(carContext) {
    override fun onGetTemplate(): Template {
        val icon = CarIcon.Builder(IconCompat.createWithResource(carContext, R.drawable.ic_battery)).build()
        val items = ItemList.Builder()
        socSteps(gridLimit()).forEach { pct ->
            items.addItem(
                GridItem.Builder().setTitle("$pct%").setImage(icon).setOnClickListener {
                    // Fecha na hora, na thread principal; a gravação segue no escopo da sessão.
                    deps.session.updateSocLater(pct.toDouble())
                    screenManager.pop()
                }.build(),
            )
        }
        return GridTemplate.Builder().setTitle("Carga atual").setHeaderAction(Action.BACK).setSingleList(items.build()).build()
    }
}
