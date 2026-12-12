package br.pessoal.esportevip

import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.util.Collections

/**
 * Força a melhor qualidade em qualquer player que peça a lista pela rede (HLS ou DASH):
 * a lista de qualidades é reescrita para sobrar só a maior. Sem opção, o player não tem como baixar.
 */
object QualityFilter {
    // Listas que não têm qualidades para escolher: passam direto nas próximas vezes (ao vivo pede a cada poucos segundos).
    private val plain: MutableSet<String> = Collections.synchronizedSet(HashSet<String>())

    fun intercept(request: WebResourceRequest): WebResourceResponse? {
        if (request.method != "GET") return null
        val path = request.url.path?.lowercase() ?: return null
        val hls = path.endsWith(".m3u8")
        if (!hls && !path.endsWith(".mpd")) return null
        val url = request.url.toString()
        val key = url.substringBefore('?')
        if (key in plain) return null
        return try {
            val connection = URL(url).openConnection() as HttpURLConnection
            connection.connectTimeout = 8000
            connection.readTimeout = 8000
            request.requestHeaders.forEach { (name, value) ->
                if (!name.equals("Accept-Encoding", true) && !name.equals("Range", true)) connection.setRequestProperty(name, value)
            }
            CookieManager.getInstance().getCookie(url)?.let { connection.setRequestProperty("Cookie", it) }
            if (connection.responseCode != 200) return null
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            val finalUrl = connection.url.toString()
            val best = if (hls) bestHls(body, finalUrl) else if (finalUrl == url) bestDash(body) else null
            if (best == null) {
                plain.add(key)
                return null
            }
            val origin = request.requestHeaders.entries.firstOrNull { it.key.equals("Origin", true) }?.value
            val headers = HashMap<String, String>()
            headers["Access-Control-Allow-Origin"] = origin ?: "*"
            if (origin != null) headers["Access-Control-Allow-Credentials"] = "true"
            headers["Cache-Control"] = "no-cache"
            val type = if (hls) "application/vnd.apple.mpegurl" else "application/dash+xml"
            WebResourceResponse(type, "utf-8", 200, "OK", headers, best.byteInputStream())
        } catch (e: Exception) {
            null
        }
    }

    /** Lista mestra HLS só com a maior variante (endereços absolutos); null se não houver o que escolher. */
    fun bestHls(body: String, base: String): String? {
        val lines = body.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val variants = lines.indices.filter { lines[it].startsWith("#EXT-X-STREAM-INF") && it + 1 < lines.size }
        if (variants.size < 2) return null
        val best = variants.maxByOrNull { Regex("(?<![-A-Z])BANDWIDTH=(\\d+)").find(lines[it])?.groupValues?.get(1)?.toLong() ?: 0L }!!
        val dropped = variants.filter { it != best }.flatMap { listOf(it, it + 1) }.toSet()
        fun absolute(value: String) = runCatching { URI(base).resolve(value).toString() }.getOrDefault(value)
        return lines.indices
            .filter { it !in dropped && !lines[it].startsWith("#EXT-X-I-FRAME-STREAM-INF") }
            .joinToString("\n", postfix = "\n") { i ->
                val line = lines[i]
                if (!line.startsWith("#")) absolute(line)
                else Regex("URI=\"([^\"]+)\"").replace(line) { "URI=\"${absolute(it.groupValues[1])}\"" }
            }
    }

    /** DASH: em cada conjunto de vídeo fica só a maior representação; null se nada mudar. */
    fun bestDash(body: String): String? {
        var changed = false
        val representation = Regex("<Representation\\b[^>]*?(?:/>|>.*?</Representation>)", RegexOption.DOT_MATCHES_ALL)
        val result = Regex("<AdaptationSet\\b.*?</AdaptationSet>", RegexOption.DOT_MATCHES_ALL).replace(body) { set ->
            val all = representation.findAll(set.value).toList()
            val video = set.value.contains("video") || set.value.contains(" height=")
            if (!video || all.size < 2) return@replace set.value
            val best = all.maxByOrNull { Regex("\\bbandwidth=\"(\\d+)\"").find(it.value)?.groupValues?.get(1)?.toLong() ?: 0L }!!
            changed = true
            all.filter { it != best }.fold(set.value) { text, other -> text.replace(other.value, "") }
        }
        return if (changed) result else null
    }
}
