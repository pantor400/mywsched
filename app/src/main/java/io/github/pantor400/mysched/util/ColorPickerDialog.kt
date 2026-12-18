package io.github.pantor400.mysched.util

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.view.LayoutInflater
import android.widget.SeekBar
import io.github.pantor400.mysched.R
import io.github.pantor400.mysched.databinding.DialogColorPickerBinding
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/**
 * Selector libre de color (HSV) para fijar el color manual de una actividad.
 *
 * Se ofrece además «Automático» para volver al color que le toca por la
 * paleta del horario ([io.github.pantor400.mysched.data.prefs.ColorPrefs]). El color
 * elegido se guarda solo en local: no entra en el JSON de importar/exportar.
 */
object ColorPickerDialog {

    fun show(
        context: Context,
        initial: Int,
        onAccept: (Int) -> Unit,
        onAuto: () -> Unit,
    ) {
        val binding = DialogColorPickerBinding.inflate(LayoutInflater.from(context))
        val hsv = FloatArray(3)
        Color.colorToHSV(initial, hsv)
        binding.hueBar.progress = hsv[0].toInt()
        binding.satBar.progress = (hsv[1] * 100).toInt()
        binding.brilloBar.progress = (hsv[2] * 100).toInt()

        fun current(): Int = Color.HSVToColor(
            floatArrayOf(
                binding.hueBar.progress.toFloat(),
                binding.satBar.progress / 100f,
                binding.brilloBar.progress / 100f,
            ),
        )

        fun repaint() {
            binding.preview.backgroundTintList = ColorStateList.valueOf(current())
        }
        repaint()

        val listener = object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar?, progress: Int, fromUser: Boolean) =
                repaint()

            override fun onStartTrackingTouch(bar: SeekBar?) = Unit
            override fun onStopTrackingTouch(bar: SeekBar?) = Unit
        }
        binding.hueBar.setOnSeekBarChangeListener(listener)
        binding.satBar.setOnSeekBarChangeListener(listener)
        binding.brilloBar.setOnSeekBarChangeListener(listener)

        val dialog = MaterialAlertDialogBuilder(context)
            .setTitle(R.string.color_dialog_title)
            .setView(binding.root)
            // Los tres botones usan la barra nativa del diálogo Material3
            // (neutral «Automático», negativa «Cancelar», positiva «Aceptar»).
            .setNeutralButton(R.string.color_auto) { _, _ -> onAuto() }
            .setNegativeButton(R.string.action_cancel, null)
            .setPositiveButton(R.string.action_accept) { _, _ -> onAccept(current()) }
            .create()
        dialog.show()
    }
}