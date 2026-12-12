package br.pessoal.esportevip

object NavigationPolicy {
    // Regex em vez de java.net.URI, que rejeita endereços reais com "|" e afins.
    private val WEB = Regex("^https?://[^/?#\\s]+.*", RegexOption.IGNORE_CASE)

    fun isAllowed(url: String?): Boolean = url != null && WEB.matches(url)
}
