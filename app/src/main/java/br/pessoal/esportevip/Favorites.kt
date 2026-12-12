package br.pessoal.esportevip

/** Um favorito. A posição é a ordem na lista. icon é o nome do arquivo de ícone, se houver. */
data class Favorite(
    val id: String,
    val title: String,
    val url: String,
    val icon: String?,
    val createdAt: Long,
    /** Último item escolhido na página (JSON do script), reaberto ao abrir o favorito. */
    val action: String? = null,
)

enum class UrlWarning { TEMPORARY }

/**
 * clean: endereço sem parâmetros de rastreio ou sessão.
 * key: forma comparável, para detectar o mesmo destino escrito de jeitos diferentes.
 * warning: o endereço parece não servir para abrir de novo depois.
 */
data class UrlAnalysis(val clean: String, val key: String, val warning: UrlWarning?)

object UrlCheck {
    private val PARTS = Regex("^(https?)://([^/?#]*)([^?#]*)(?:\\?([^#]*))?(#.*)?$", RegexOption.IGNORE_CASE)
    // Mudam a cada visita e não identificam a página.
    private val DROP = setOf("fbclid", "gclid", "dclid", "msclkid", "mc_eid", "igshid", "_ga",
        "sid", "sessid", "sessionid", "session_id", "phpsessid", "jsessionid")
    // Costumam expirar ou valer para uma só sessão.
    private val TEMPORARY = setOf("token", "access_token", "auth", "authkey", "signature", "sig", "expires",
        "expire", "exp", "x-amz-signature", "x-amz-expires", "hdnts", "wmsauthsign", "validfrom", "validto", "nonce")
    private val MEDIA_FILE = Regex("\\.(m3u8|mpd|mp4|ts|m4s|webm|mp3|aac)$", RegexOption.IGNORE_CASE)

    fun analyze(url: String): UrlAnalysis {
        val m = PARTS.find(url) ?: return UrlAnalysis(url, url.lowercase(), null)
        val (scheme, authority, path, query, fragment) = m.destructured
        val kept = query.split('&').filter { it.isNotEmpty() }.filterNot { dropped(it) }
        val frag = if (fragment == "#") "" else fragment
        val clean = "$scheme://$authority$path" + (if (kept.isEmpty()) "" else "?" + kept.joinToString("&")) + frag

        val host = authority.substringAfterLast('@').lowercase().removeSuffix(":80").removeSuffix(":443")
        val key = host + path.trimEnd('/') + (if (kept.isEmpty()) "" else "?" + kept.sorted().joinToString("&")) + frag

        val temporary = MEDIA_FILE.containsMatchIn(path) || kept.any { name(it) in TEMPORARY }
        return UrlAnalysis(clean, key, if (temporary) UrlWarning.TEMPORARY else null)
    }

    /** Página inicial do site de um endereço, ou null se não for http/https. */
    fun siteRoot(url: String): String? {
        val m = PARTS.find(url) ?: return null
        return "${m.groupValues[1]}://${m.groupValues[2]}/"
    }

    private fun name(param: String) = param.substringBefore('=').lowercase()
    private fun dropped(param: String) = name(param).let { it in DROP || it.startsWith("utm_") }
}
