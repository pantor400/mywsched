package com.example.mysched.ui.common

import android.view.Menu
import android.view.View
import androidx.annotation.MenuRes
import androidx.appcompat.widget.PopupMenu
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlin.math.max

private const val ITEM_HEIGHT_DP = 48f
private const val MENU_PADDING_DP = 16f

/**
 * Menú de una card: el botón ⋮ o la pulsación larga.
 *
 * `PopupMenu` ancla la lista al botón y la recorta al hueco que queda a un lado
 * del ancla. En horizontal la pantalla entera mide ~360 dp de alto y un menú de
 * cuatro ítems necesita ~208 dp, así que no cabe ni encima ni debajo del botón:
 * el sistema mostraba tres y escondía «Borrar» detrás de un scroll. Cuando el
 * hueco no basta se ofrecen las mismas opciones en un diálogo con lista, que se
 * centra y siempre las muestra todas.
 *
 * @param onItemId recibe el id del item pulsado; devuelve `false` para que el
 *   menú cierre como lo haría `PopupMenu` con un item sin manejar.
 */
fun View.showCardMenu(@MenuRes menuRes: Int, onItemId: (Int) -> Boolean) {
    val popup = PopupMenu(context, this)
    popup.menuInflater.inflate(menuRes, popup.menu)
    popup.setOnMenuItemClickListener { onItemId(it.itemId) }
    if (menuFits(popup.menu)) {
        popup.show()
    } else {
        showMenuAsDialog(popup.menu, onItemId)
    }
}

/** Altura del menú frente al mayor hueco libre por encima o por debajo del ancla. */
private fun View.menuFits(menu: Menu): Boolean {
    val where = IntArray(2)
    getLocationInWindow(where)
    var above = where[1]
    var below = rootView.height - (where[1] + height)
    ViewCompat.getRootWindowInsets(this)?.let { windowInsets ->
        val bars = windowInsets.getInsets(
            WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout(),
        )
        above -= bars.top
        below -= bars.bottom
    }
    // Cada fila del menú ocupa el objetivo táctil de 48 dp, más el acolchado
    // que la ventana emergente añade por arriba y por abajo.
    val needed = dp(menu.size() * ITEM_HEIGHT_DP + MENU_PADDING_DP)
    return max(above, below) >= needed
}

private fun View.showMenuAsDialog(menu: Menu, onItemId: (Int) -> Boolean) {
    val titles = Array(menu.size()) { menu.getItem(it).title }
    MaterialAlertDialogBuilder(context)
        .setItems(titles) { _, which -> onItemId(menu.getItem(which).itemId) }
        .show()
}

private fun View.dp(value: Float): Int = (value * resources.displayMetrics.density).toInt()
