package io.github.pantor400.mysched.ui.common

import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.TextView
import androidx.annotation.MenuRes
import androidx.appcompat.content.res.AppCompatResources
import androidx.appcompat.widget.PopupMenu
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.get
import androidx.core.view.size
import io.github.pantor400.mysched.R
import com.google.android.material.R as MaterialR
import kotlin.math.max

private const val ELEVATION_DP = 3f
private const val GAP_DP = 4f
private const val MIN_WIDTH_DP = 112f

/**
 * Menú de una card: el botón ⋮ o la pulsación larga.
 *
 * Se pinta como un desplegable pegado al botón y, siempre que el hueco lo
 * permite, **por encima** de él: el botón vive en la esquina superior de la card,
 * así que hacia abajo se comería la card a la que pertenece.
 *
 * No se usa [PopupMenu] para mostrarlo porque no deja decidir la dirección:
 * ancla la lista por debajo del botón, la voltea sola cuando no cabe y, si
 * tampoco cabe hacia arriba, la encoje y deja el último ítem detrás de un scroll
 * — en horizontal pasa con las cards de abajo, donde sólo quedan ~124 dp libres.
 * Aquí se coloca la ventana a mano y se ajusta contra los bordes de la pantalla,
 * de modo que todos los ítems se ven siempre.
 *
 * El fondo es el drawable `popupMenuBackground` del tema, el mismo del menú del
 * sistema, para que el aspecto no cambie respecto a `PopupMenu`.
 *
 * @param onItemId recibe el id del item pulsado; devuelve `false` para los ids
 *   que no se manejen, igual que [PopupMenu.setOnMenuItemClickListener].
 */
fun View.showCardMenu(@MenuRes menuRes: Int, onItemId: (Int) -> Boolean) {
    // PopupMenu sólo presta su inflater: así los ids y los títulos salen del
    // mismo XML de siempre sin tocar clases internas de appcompat.
    val source = PopupMenu(context, this)
    source.menuInflater.inflate(menuRes, source.menu)
    val menu = source.menu

    val rows = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    val popup = PopupWindow(
        rows,
        ViewGroup.LayoutParams.WRAP_CONTENT,
        ViewGroup.LayoutParams.WRAP_CONTENT,
        true,
    )
    popup.setBackgroundDrawable(menuBackground())
    popup.elevation = ELEVATION_DP * resources.displayMetrics.density
    popup.isOutsideTouchable = true

    val inflater = LayoutInflater.from(context)
    for (i in 0 until menu.size) {
        val item = menu[i]
        val row = inflater.inflate(R.layout.popup_card_menu_item, rows, false) as TextView
        row.text = item.title
        row.setOnClickListener {
            popup.dismiss()
            onItemId(item.itemId)
        }
        rows.addView(row)
    }

    // Hay que conocer el tamaño antes de colocar la ventana. Se fija un ancho
    // explícito para que todas las filas queden iguales y el ripple no se corte
    // en las etiquetas más cortas.
    val padding = Rect()
    popup.background?.getPadding(padding)
    val unspecified = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
    rows.measure(unspecified, unspecified)
    val width = max(rows.measuredWidth, dp(MIN_WIDTH_DP)) + padding.left + padding.right
    val height = rows.measuredHeight + padding.top + padding.bottom
    popup.width = width
    popup.height = height

    val (x, y) = dropdownSpot(width, height)
    popup.showAtLocation(rootView, Gravity.NO_GRAVITY, x, y)
}

/**
 * Esquina superior izquierda del desplegable de [menuW] x [menuH] en coordenadas
 * de ventana. Sube por encima del ancla siempre que quepa entero, porque el botón
 * vive en la esquina superior de la card y hacia abajo se taparía a sí misma.
 * Sólo cae por debajo cuando arriba no hay hueco posible y abajo sí lo hay (en
 * vertical, card superior). Si no cabe en ninguno se topa contra el borde de
 * arriba: mejor solapar unos píxeles el botón que perder ítems por un corte o un
 * scroll, que era lo que hacía `PopupMenu` en horizontal.
 */
private fun View.dropdownSpot(menuW: Int, menuH: Int): Pair<Int, Int> {
    val where = IntArray(2)
    getLocationInWindow(where)
    var bars = Insets.NONE
    ViewCompat.getRootWindowInsets(this)?.let { windowInsets ->
        bars = windowInsets.getInsets(
            WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout(),
        )
    }
    val root = rootView
    val minX = bars.left
    val maxX = max(minX, root.width - bars.right - menuW)
    val minY = bars.top
    val maxY = max(minY, root.height - bars.bottom - menuH)

    val gap = dp(GAP_DP)
    val dropUp = where[1] - gap - menuH
    val dropDown = where[1] + height + gap
    val y = when {
        dropUp >= minY -> dropUp
        dropDown + menuH <= maxY -> dropDown
        else -> dropUp.coerceAtLeast(minY)
    }
    // Alineado con el borde derecho del botón, como el menú del sistema.
    val x = (where[0] + width - menuW).coerceIn(minX, maxX)
    return x to y
}

/** Drawable que el tema usa para los menús emergentes; `null` si no define uno. */
private fun View.menuBackground(): Drawable? {
    val value = TypedValue()
    var attr = MaterialR.attr.popupMenuBackground
    var hops = 0
    while (hops++ < 3 && context.theme.resolveAttribute(attr, value, true)) {
        // Los temas Material redirigen el atributo a un drawable propio; si
        // apunta a otro atributo se sigue la cadena.
        if (value.resourceId != 0 && value.type != TypedValue.TYPE_ATTRIBUTE) {
            return AppCompatResources.getDrawable(context, value.resourceId)
        }
        attr = value.data
    }
    return null
}

private fun View.dp(value: Float): Int = (value * resources.displayMetrics.density).toInt()
