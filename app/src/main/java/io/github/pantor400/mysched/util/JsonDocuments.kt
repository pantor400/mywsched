package io.github.pantor400.mysched.util

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * Lectura/escritura de los JSON que entran y salen por el selector de
 * documentos (SAF) o por un `content://` recibido al compartir. Tres pantallas
 * lo necesitaban y las tres repetían el `openInputStream` + `readBytes`, así
 * que vive en un sitio. Todo en [Dispatchers.IO]: son archivos reales.
 */
object JsonDocuments {

    suspend fun read(context: Context, uri: Uri): String = withContext(Dispatchers.IO) {
        context.contentResolver.openInputStream(uri)?.use {
            it.readBytes().decodeToString()
        } ?: throw IOException("No se pudo abrir $uri")
    }

    suspend fun write(context: Context, uri: Uri, text: String) = withContext(Dispatchers.IO) {
        context.contentResolver.openOutputStream(uri, "wt")?.use { out ->
            out.write(text.toByteArray())
        } ?: throw IOException("No se pudo abrir $uri para escritura")
    }
}
