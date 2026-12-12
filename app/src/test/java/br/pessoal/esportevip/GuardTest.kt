package br.pessoal.esportevip

import org.junit.Assert.*
import org.junit.Test

class GuardTest {
    private val rules = Rules(trusted = setOf("esportevip.elementfx.com", "contas.com"), blocked = setOf("ruim.com"))
    private val page = "https://esportevip.elementfx.com/"

    private fun check(
        url: String, current: String? = page, mainFrame: Boolean = true, gesture: Boolean = true,
        redirect: Boolean = false, newWindow: Boolean = false, r: Rules = rules,
    ) = Guard.check(Nav(url, current, mainFrame, gesture, redirect, newWindow), r)

    @Test fun userClicksAndServerRedirectsPass() {
        assertNull(check("https://outro.com/x"))
        assertNull(check("https://login.provedor.com/auth", gesture = false, redirect = true))
        assertNull(check("http://esportevip.elementfx.com/b", gesture = false))
    }

    @Test fun dangerousSchemesBlocked() {
        listOf("intent://x#Intent;end", "market://details?id=a", "file:///sdcard/a", "javascript:alert(1)",
            "data:text/html,a", "tel:123", "coisa://x", "https://")
            .forEach { assertEquals(it, BlockReason.SCHEME, check(it)) }
    }

    @Test fun playersCanUseInternalFrameSchemes() {
        listOf("about:blank", "data:text/html,a", "blob:https://a.com/1")
            .forEach { assertNull(it, check(it, mainFrame = false)) }
        assertEquals(BlockReason.SCHEME, check("intent://x", mainFrame = false))
    }

    @Test fun deceptiveAddressesBlocked() {
        assertEquals(BlockReason.DECEPTIVE, check("https://contas.com@golpe.com/"))
        assertEquals(BlockReason.DECEPTIVE, check("https://contas.com.golpe.com/login"))
        assertNull(check("https://www.contas.com/a?email=x@y.com"))
    }

    @Test fun lookalikeLettersBlockedOnlyWhenEnabled() {
        assertEquals(BlockReason.LOOKALIKE, check("https://xn--contas-abc.com/"))
        assertEquals(BlockReason.LOOKALIKE, check("https://cоntas.com/")) // "о" cirílico
        assertNull(check("https://xn--contas-abc.com/", r = rules.copy(blockLookalikes = false)))
    }

    @Test fun blockedSitesIncludeSubdomainsAndFrames() {
        assertEquals(BlockReason.BLOCKED_SITE, check("https://ruim.com/"))
        assertEquals(BlockReason.BLOCKED_SITE, check("https://ads.RUIM.com.:443/x", mainFrame = false))
        assertNull(check("https://naoruim.com/"))
    }

    @Test fun scriptRedirectToAnotherSiteBlockedOnlyWhenEnabled() {
        assertEquals(BlockReason.REDIRECT, check("https://anuncio.com/", gesture = false))
        assertNull(check("https://anuncio.com/", gesture = false, r = rules.copy(blockRedirects = false)))
        assertNull(check("https://www.contas.com/", gesture = false))
        assertNull(check("https://b.site.com.br/", current = "https://a.site.com.br/", gesture = false))
        assertEquals(BlockReason.REDIRECT, check("https://golpe.com.br/", current = "https://site.com.br/", gesture = false))
    }

    @Test fun newWindows() {
        assertNull(check("https://esportevip.elementfx.com/canal", newWindow = true))
        assertNull(check("https://contas.com/entrar", newWindow = true))
        assertEquals(BlockReason.NEW_WINDOW, check("https://anuncio.com/", newWindow = true))
        assertEquals(BlockReason.NEW_WINDOW, check("https://esportevip.elementfx.com/", gesture = false, newWindow = true))
    }

    @Test fun trustedOnlyMode() {
        val strict = rules.copy(trustedOnly = true)
        assertEquals(BlockReason.UNTRUSTED, check("https://outro.com/", r = strict))
        assertNull(check("https://contas.com/", r = strict))
        assertNull(check("https://player.com/e", mainFrame = false, r = strict))
    }

    @Test fun essentialBlocksCannotBeOverridden() {
        listOf(BlockReason.SCHEME, BlockReason.DECEPTIVE, BlockReason.BLOCKED_SITE, BlockReason.DOWNLOAD,
            BlockReason.PERMISSION, BlockReason.CERTIFICATE, BlockReason.MALWARE)
            .forEach { assertFalse(it.name, it.canOverride) }
    }

    @Test fun storedSettingsAndLog() {
        val map = HashMap<String, String>()
        val store = Store(object : KeyValue {
            override fun get(key: String) = map[key]
            override fun put(key: String, value: String) { map[key] = value }
        })
        assertTrue(store.blockRedirects); assertTrue(store.blockLookalikes); assertFalse(store.trustedOnly)
        store.addFavorite("https://www.fav.com/x", "f", null)
        store.trust("https://confio.com/a")
        assertTrue(store.rules().trusted.containsAll(listOf("esportevip.elementfx.com", "fav.com", "confio.com")))
        store.block("https://confio.com/a")
        assertTrue("confio.com" in store.rules().blocked)
        assertFalse("confio.com" in store.trustedSites())
        store.unblock("confio.com")
        assertTrue(store.rules().blocked.isEmpty())
        repeat(60) { store.addEvent("e$it") }
        assertEquals(50, store.events().size)
        assertEquals("e59", store.events()[0])
        store.clearEvents()
        assertTrue(store.events().isEmpty())
    }
}
