package br.pessoal.esportevip

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File

/** Ícones pequenos dos favoritos, um PNG por favorito. */
object FavoriteIcons {
    private const val MAX = 96

    private fun dir(context: Context) = File(context.filesDir, "favicons").apply { mkdirs() }

    /** Devolve o nome do arquivo gravado, ou null se não deu. */
    fun save(context: Context, id: String, icon: Bitmap): String? = try {
        val scale = minOf(1f, MAX.toFloat() / maxOf(icon.width, icon.height))
        val small = if (scale < 1f) Bitmap.createScaledBitmap(icon, (icon.width * scale).toInt().coerceAtLeast(1),
            (icon.height * scale).toInt().coerceAtLeast(1), true) else icon
        File(dir(context), "$id.png").outputStream().use { small.compress(Bitmap.CompressFormat.PNG, 100, it) }
        "$id.png"
    } catch (e: Exception) {
        null
    }

    fun load(context: Context, name: String?): Bitmap? =
        name?.let { BitmapFactory.decodeFile(File(dir(context), it).path) }

    fun delete(context: Context, name: String?) {
        if (name != null) File(dir(context), name).delete()
    }
}
