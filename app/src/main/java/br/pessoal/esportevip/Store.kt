package br.pessoal.esportevip

import android.content.Context
import java.util.UUID

interface KeyValue {
    fun get(key: String): String?
    fun put(key: String, value: String)
}

data class Page(val url: String, val title: String)

/** Preferências, favoritos e histórico. */
class Store(private val kv: KeyValue) {

    val homeUrl: String get() = kv.get("homeUrl") ?: AppConfig.DEFAULT_URL

    /** Aceita só http/https; sem esquema, assume https. Devolve false se inválido. */
    fun setHomeUrl(input: String): Boolean {
        val text = input.trim()
        if (text.isEmpty()) return false
        val url = if (text.contains(":")) text else "https://$text"
        if (!NavigationPolicy.isAllowed(url)) return false
        kv.put("homeUrl", url)
        return true
    }

    var openDirect: Boolean
        get() = kv.get("openDirect") == "true"
        set(value) = kv.put("openDirect", value.toString())

    var fullscreen: Boolean
        get() = kv.get("fullscreen") != "false"
        set(value) = kv.put("fullscreen", value.toString())

    /** Força a maior resolução nos players. Desligar se a internet não aguentar. */
    var maxQuality: Boolean
        get() = kv.get("maxQuality") != "false"
        set(value) = kv.put("maxQuality", value.toString())

    var historyEnabled: Boolean
        get() = kv.get("historyEnabled") == "true"
        set(value) = kv.put("historyEnabled", value.toString())

    val zoom: Int get() = kv.get("zoom")?.toIntOrNull()?.takeIf { it in ZOOM_STEPS } ?: 100

    fun zoomIn() = setZoom(ZOOM_STEPS.firstOrNull { it > zoom } ?: ZOOM_STEPS.last())
    fun zoomOut() = setZoom(ZOOM_STEPS.lastOrNull { it < zoom } ?: ZOOM_STEPS.first())
    fun resetZoom() = setZoom(100)
    private fun setZoom(value: Int) = kv.put("zoom", value.toString())

    // --- Favoritos ---

    fun favorites(): List<Favorite> {
        kv.get(FAVORITES)?.let { return parseFavorites(it) }
        // Versão anterior: endereço TAB título. Converte uma vez e passa a usar o formato novo.
        val old = read("favorites").mapIndexed { i, p -> Favorite("m$i", clean(p.title, p.url), p.url, null, 0L) }
        if (old.isNotEmpty()) writeFavorites(old)
        return old
    }

    fun favoriteFor(url: String, action: String? = null): Favorite? {
        val key = UrlCheck.analyze(url).key
        return favorites().firstOrNull { UrlCheck.analyze(it.url).key == key && it.action == action }
    }

    /** Devolve o favorito criado, ou null se o mesmo destino já estiver salvo. */
    fun addFavorite(
        url: String, title: String, icon: String?, action: String? = null,
        now: Long = System.currentTimeMillis(), id: String = UUID.randomUUID().toString(),
    ): Favorite? {
        if (favoriteFor(url, action) != null) return null
        val clean = UrlCheck.analyze(url).clean
        val favorite = Favorite(id, clean(title, clean), clean, icon, now, action)
        writeFavorites(favorites() + favorite)
        return favorite
    }

    fun renameFavorite(id: String, title: String) =
        update(id) { it.copy(title = clean(title, it.url)) }

    fun setFavoriteIcon(id: String, icon: String?) = update(id) { it.copy(icon = icon) }

    /** Devolve o favorito removido, para quem chamou apagar o ícone. */
    fun removeFavorite(id: String): Favorite? {
        val removed = favorites().firstOrNull { it.id == id } ?: return null
        writeFavorites(favorites().filter { it.id != id })
        return removed
    }

    /** Move o favorito delta posições, sem sair dos limites da lista. */
    fun moveFavorite(id: String, delta: Int) {
        val list = favorites().toMutableList()
        val from = list.indexOfFirst { it.id == id }
        if (from < 0) return
        val item = list.removeAt(from)
        list.add((from + delta).coerceIn(0, list.size), item)
        writeFavorites(list)
    }

    private fun update(id: String, change: (Favorite) -> Favorite) =
        writeFavorites(favorites().map { if (it.id == id) change(it) else it })

    private fun clean(title: String, fallback: String) =
        title.replace('\t', ' ').replace('\n', ' ').trim().ifEmpty { fallback }

    // Uma linha por favorito: id TAB criado TAB endereço TAB nome TAB ícone.
    private fun parseFavorites(raw: String) = raw.split('\n').mapNotNull {
        val p = it.split('\t')
        if (p.size < 5) null else Favorite(p[0], p[3], p[2], p[4].ifEmpty { null }, p[1].toLongOrNull() ?: 0L,
            p.getOrNull(5)?.ifEmpty { null })
    }

    private fun writeFavorites(list: List<Favorite>) = kv.put(FAVORITES, list.joinToString("\n") {
        listOf(it.id, it.createdAt, it.url, it.title, it.icon.orEmpty(), it.action.orEmpty()).joinToString("\t")
    })

    fun history(): List<Page> = read("history")

    fun addHistory(page: Page) {
        if (!historyEnabled) return
        write("history", (listOf(page) + history().filter { it.url != page.url }).take(HISTORY_MAX))
    }

    fun clearHistory() = write("history", emptyList())

    // --- Proteção de navegação ---

    var blockRedirects: Boolean
        get() = kv.get("blockRedirects") != "false"
        set(value) = kv.put("blockRedirects", value.toString())

    var blockLookalikes: Boolean
        get() = kv.get("blockLookalikes") != "false"
        set(value) = kv.put("blockLookalikes", value.toString())

    var trustedOnly: Boolean
        get() = kv.get("trustedOnly") == "true"
        set(value) = kv.put("trustedOnly", value.toString())

    fun trustedSites(): Set<String> = readSet("trusted")
    fun blockedSites(): Set<String> = readSet("blocked")

    fun trust(url: String) {
        val site = siteName(url) ?: return
        writeSet("trusted", trustedSites() + site)
        writeSet("blocked", blockedSites() - site)
    }

    fun block(url: String) {
        val site = siteName(url) ?: return
        writeSet("blocked", blockedSites() + site)
        writeSet("trusted", trustedSites() - site)
    }

    fun untrust(site: String) = writeSet("trusted", trustedSites() - site)
    fun unblock(site: String) = writeSet("blocked", blockedSites() - site)

    /** O endereço principal e os favoritos contam como confiáveis. */
    fun rules(): Rules {
        val own = (favorites().map { it.url } + homeUrl).mapNotNull { siteName(it) }
        return Rules(trustedSites() + own, blockedSites(), blockRedirects, blockLookalikes, trustedOnly)
    }

    fun events(): List<String> = kv.get("events").orEmpty().split('\n').filter { it.isNotEmpty() }
    fun addEvent(line: String) = kv.put("events", (listOf(line) + events()).take(EVENTS_MAX).joinToString("\n"))
    fun clearEvents() = kv.put("events", "")

    private fun siteName(url: String) = Guard.host(url)?.removePrefix("www.")
    private fun readSet(key: String) = kv.get(key).orEmpty().split('\n').filter { it.isNotEmpty() }.toSet()
    private fun writeSet(key: String, values: Set<String>) = kv.put(key, values.joinToString("\n"))

    // Uma página por linha: endereço TAB título.
    private fun read(key: String): List<Page> = kv.get(key).orEmpty().split('\n').mapNotNull {
        val parts = it.split('\t', limit = 2)
        if (parts.size == 2) Page(parts[0], parts[1]) else null
    }

    private fun write(key: String, pages: List<Page>) = kv.put(key, pages.joinToString("\n") {
        val title = it.title.replace('\t', ' ').replace('\n', ' ').trim()
        "${it.url}\t${title.ifEmpty { it.url }}"
    })

    companion object {
        val ZOOM_STEPS = listOf(75, 100, 125, 150, 175, 200)
        private const val HISTORY_MAX = 30
        private const val EVENTS_MAX = 50
        private const val FAVORITES = "favorites2"

        fun from(context: Context): Store {
            val prefs = context.getSharedPreferences("app", Context.MODE_PRIVATE)
            return Store(object : KeyValue {
                override fun get(key: String) = prefs.getString(key, null)
                override fun put(key: String, value: String) {
                    prefs.edit().putString(key, value).apply()
                }
            })
        }
    }
}
