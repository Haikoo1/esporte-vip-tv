package br.pessoal.esportevip

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import org.json.JSONArray
import org.json.JSONObject

/** Um canal do site: nome e o trecho do onclick que o identifica na página. */
data class Channel(val name: String, val key: String, val logo: String? = null)

/** Grupo de canais (ex.: AFILIADAS · TV GLOBO), na mesma ordem do site. */
data class ChannelGroup(val region: String, val category: String, val title: String, val channels: List<Channel>) {
    val subtitle get() = shortRegion(region).ifEmpty { if (category == "AFILIADAS") category else "" }

    private fun shortRegion(value: String) = when {
        value.startsWith("BRASIL") -> ""
        value.startsWith("EXTERIOR") -> "EXTERIOR"
        value.startsWith("INTERNACIONAL") -> "INTERNACIONAL"
        else -> value
    }
}

object Catalog {
    @Volatile private var cached: List<ChannelGroup>? = null

    /** Lista de canais gerada a partir do site (assets/canais.json). */
    fun groups(context: Context): List<ChannelGroup> = cached ?: synchronized(this) {
        cached ?: parse(context.assets.open("canais.json").bufferedReader().use { it.readText() }).also { cached = it }
    }

    fun parse(json: String): List<ChannelGroup> {
        val array = JSONArray(json)
        return (0 until array.length()).map { index ->
            val group = array.getJSONObject(index)
            val list = group.getJSONArray("ch")
            ChannelGroup(
                group.getString("r"), group.getString("c"), group.getString("s"),
                (0 until list.length()).map { list.getJSONObject(it).let { c -> Channel(c.getString("n"), c.getString("x"), c.optString("l").ifEmpty { null }) } },
            )
        }
    }

    // Cache pequeno (Fire Stick tem 1 GB): só as logos usadas há pouco ficam na memória.
    private val logos = object : android.util.LruCache<String, Bitmap>(3 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    fun trimMemory() = synchronized(logos) { logos.evictAll() }

    /** Logo (PNG transparente, clara) do canal de nome exato, ou null se não houver. */
    fun logo(context: Context, name: String): Bitmap? = synchronized(logos) {
        logos.get(name) ?: run {
            val file = groups(context).asSequence().flatMap { it.channels.asSequence() }.firstOrNull { it.name == name }?.logo
            file?.let { runCatching { context.assets.open("logo/$it.png").use { s -> BitmapFactory.decodeStream(s) } }.getOrNull() }
                ?.also { logos.put(name, it) }
        }
    }

    /** Código do guia de programação do canal (2º argumento de iniciar(...) no site), se houver. */
    fun guide(channel: Channel): String? =
        Regex("""iniciar\('(?:[^'\\\\]|\\\\.)*','([^']+)'""").find(channel.key)?.groupValues?.get(1)

    /** Passos que o navegador repete: escolhe o canal e depois a primeira fonte. */
    fun action(channel: Channel): String = JSONObject()
        .put("title", channel.name)
        .put("steps", JSONArray()
            .put(JSONObject().put("t", "LI").put("x", channel.key).put("a", "").put("s", channel.name))
            .put(JSONObject().put("t", "OPT")))
        .toString()
}
