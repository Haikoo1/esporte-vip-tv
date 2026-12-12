package br.pessoal.esportevip

/** Motivo de um bloqueio. canOverride: a pessoa pode escolher "Abrir mesmo assim". */
enum class BlockReason(val message: String, val canOverride: Boolean) {
    SCHEME("Tipo de endereço não permitido.", false),
    DECEPTIVE("O endereço tenta se passar por outro site.", false),
    BLOCKED_SITE("Este site está na sua lista de bloqueados.", false),
    LOOKALIKE("O endereço usa letras que podem imitar outro site.", true),
    REDIRECT("A página tentou levar você a outro site sem você pedir.", true),
    NEW_WINDOW("A página tentou abrir uma nova janela.", true),
    UNTRUSTED("Este site não está na lista de confiáveis.", true),
    DOWNLOAD("Download bloqueado.", false),
    PERMISSION("Pedido de câmera, microfone ou localização negado.", false),
    CERTIFICATE("Certificado de segurança inválido.", false),
    MALWARE("Site identificado como perigoso.", false),
}

data class Rules(
    val trusted: Set<String> = emptySet(),
    val blocked: Set<String> = emptySet(),
    val blockRedirects: Boolean = true,
    val blockLookalikes: Boolean = true,
    val trustedOnly: Boolean = false,
)

/** Um pedido de navegação. currentUrl é a página que pediu. */
data class Nav(
    val url: String,
    val currentUrl: String?,
    val mainFrame: Boolean = true,
    val hasGesture: Boolean = true,
    val isRedirect: Boolean = false,
    val newWindow: Boolean = false,
)

object Guard {
    private val AUTHORITY = Regex("^https?://([^/?#\\\\]*)", RegexOption.IGNORE_CASE)
    // Esquemas que players usam dentro de quadros e que não saem do app.
    private val FRAME_SCHEMES = listOf("about:", "data:", "blob:")
    private val SECOND_LEVEL = setOf("com", "net", "org", "gov", "edu", "co")

    /** Devolve null se pode abrir. */
    fun check(nav: Nav, rules: Rules): BlockReason? {
        val url = nav.url
        if (url == "about:blank") return null
        val authority = AUTHORITY.find(url)?.groupValues?.get(1)
        val host = host(url)
        if (authority == null || host == null) {
            val internal = !nav.mainFrame && FRAME_SCHEMES.any { url.startsWith(it, ignoreCase = true) }
            return if (internal) null else BlockReason.SCHEME
        }
        // "https://banco.com@golpe.com" abre golpe.com.
        if ('@' in authority) return BlockReason.DECEPTIVE
        if (matches(host, rules.blocked)) return BlockReason.BLOCKED_SITE
        // Quadros (players, login embutido) passam pelas demais regras.
        if (!nav.mainFrame) return null

        val trusted = matches(host, rules.trusted)
        if (!trusted && imitates(host, rules.trusted)) return BlockReason.DECEPTIVE
        if (nav.newWindow && !nav.hasGesture) return BlockReason.NEW_WINDOW
        if (trusted) return null
        if (rules.blockLookalikes && isLookalike(host)) return BlockReason.LOOKALIKE
        if (rules.trustedOnly) return BlockReason.UNTRUSTED

        val currentHost = nav.currentUrl?.let { host(it) }
        val otherSite = currentHost != null && site(currentHost) != site(host)
        if (nav.newWindow) return if (otherSite) BlockReason.NEW_WINDOW else null
        if (rules.blockRedirects && otherSite && !nav.hasGesture && !nav.isRedirect) return BlockReason.REDIRECT
        return null
    }

    /** Nome do site de um endereço http/https, em minúsculas e sem porta; null se não houver. */
    fun host(url: String): String? {
        val authority = AUTHORITY.find(url)?.groupValues?.get(1) ?: return null
        val hostPort = authority.substringAfterLast('@')
        val host = if (hostPort.startsWith("[")) hostPort.substringBefore(']') + "]" else hostPort.substringBefore(':')
        return host.lowercase().trimEnd('.').takeIf { it.isNotEmpty() && ' ' !in it }
    }

    fun matches(host: String, domains: Set<String>) = domains.any { host == it || host.endsWith(".$it") }

    /** "banco.com.golpe.com" começa com um domínio confiável mas pertence a outro. */
    private fun imitates(host: String, trusted: Set<String>) = trusted.any { domain ->
        if (!host.startsWith("$domain.") && ".$domain." !in host) return@any false
        // "site.com" + ".br" é a versão de um país, não imitação.
        host.substringAfter("$domain.").length > 2
    }

    private fun isLookalike(host: String) =
        host.any { it.code > 127 } || host.split('.').any { it.startsWith("xn--") }

    /** Domínio principal aproximado: a.exemplo.com.br -> exemplo.com.br */
    private fun site(host: String): String {
        val labels = host.split('.')
        val country = labels.size > 2 && labels.last().length == 2 && labels[labels.size - 2] in SECOND_LEVEL
        return labels.takeLast(if (country) 3 else 2).joinToString(".")
    }
}
