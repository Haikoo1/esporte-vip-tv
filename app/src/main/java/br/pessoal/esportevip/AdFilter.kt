package br.pessoal.esportevip

/**
 * Corta anúncios no nível da rede, antes de carregarem, e sem avisar ninguém.
 * Pedidos da página principal do site (Referer = o próprio site) só passam para endereços conhecidos;
 * quadros do player têm outro Referer e não são afetados.
 */
object AdFilter {
    private const val SITE = "esportevip.elementfx.com"

    /** Redes de anúncio/pop-under vistas no site. */
    private val ADS = listOf(
        "capitalhospitals.org", "budgetezy.org", "al5sm.com", "255md.com",
        "doubleclick.net", "googlesyndication.com", "adservice.google.com", "popads.net", "popcash.net",
        "propellerads.com", "adsterra.com", "exoclick.com", "juicyads.com", "trafficjunky.com",
        "onclickads.net", "clickadu.com", "hilltopads.net", "adcash.com", "taboola.com", "outbrain.com",
    )

    /** Endereços que a página principal precisa de verdade. */
    private val ALLOWED = listOf(
        "elementfx.com", "x10.mx", "jsdelivr.net", "jwplatform.com", "jwpcdn.com", "jwplayer.com",
        "google.com", "google.com.br", "gstatic.com", "googleapis.com", "googletagmanager.com", "google-analytics.com",
        "cloudflare.com", "cloudflareinsights.com", "bootstrapcdn.com", "jquery.com", "unpkg.com", "fontawesome.com",
    )

    fun shouldBlock(url: String, referer: String?, accept: String?): Boolean {
        val host = Guard.host(url) ?: return false
        if (ADS.any { host == it || host.endsWith(".$it") }) return true
        if (referer == null || Guard.host(referer) != SITE) return false
        if (accept?.contains("text/html") == true) return false
        return ALLOWED.none { host == it || host.endsWith(".$it") }
    }
}
