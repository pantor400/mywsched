package io.github.pantor400.mysched.util

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File
import java.text.Normalizer
import java.util.Locale

/**
 * Comparte un JSON por cualquier canal (Drive, WhatsApp, Bluetooth, otro
 * móvil con mySched).
 *
 * Un `content://` del caché privado no se puede pasar directamente: hay que
 * publicarlo con un [FileProvider], que emite una URI temporal con permiso de
 * lectura para la app receptora. Los archivos viven en `cacheDir/shared`, así
 * que el sistema los borra si falta espacio y nunca se acumulan: se limpia el
 * directorio en cada uso.
 */
object ScheduleShare {

    /** Nombre de archivo legible a partir del nombre del horario. */
    fun fileNameFor(scheduleName: String): String {
        val ascii = Normalizer.normalize(scheduleName, Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
        val slug = ascii.lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
            .take(40)
            .ifEmpty { "horario" }
        return "mysched-$slug.json"
    }

    /**
     * Escribe [json] y devuelve el intent de elección de destino ya listo para
     * `startActivity`. [text] es el cuerpo visible que acompañan algunos
     * receptores (correo, mensajería); se omite si viene nulo.
     */
    fun sendIntent(context: Context, fileName: String, json: String, text: String?): Intent {
        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val file = File(dir, fileName)
        file.writeText(json)

        val uri = FileProvider.getUriForFile(
            context, "${context.packageName}.fileprovider", file,
        )
        val send = Intent(Intent.ACTION_SEND).apply {
            type = MIME_TYPE
            putExtra(Intent.EXTRA_STREAM, uri)
            text?.let { putExtra(Intent.EXTRA_TEXT, it) }
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(send, null).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    const val MIME_TYPE = "application/json"
}
