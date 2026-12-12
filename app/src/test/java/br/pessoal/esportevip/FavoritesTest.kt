package br.pessoal.esportevip

import org.junit.Assert.*
import org.junit.Test

class FavoritesTest {
    private class Memory : KeyValue {
        val map = HashMap<String, String>()
        override fun get(key: String) = map[key]
        override fun put(key: String, value: String) { map[key] = value }
    }

    private val kv = Memory()
    private val store = Store(kv)
    private var n = 0
    private fun add(url: String, title: String = "t") = store.addFavorite(url, title, null, now = 1000L + n, id = "id${n++}")

    @Test fun addKeepsOrderAndFields() {
        val a = add("https://a.com/x", "Canal A")!!
        add("https://b.com/", "Canal B")
        assertEquals(Favorite("id0", "Canal A", "https://a.com/x", null, 1000L), a)
        assertEquals(listOf("Canal A", "Canal B"), store.favorites().map { it.title })
    }

    @Test fun duplicatesAreRejectedEvenWhenWrittenDifferently() {
        add("https://a.com/x?b=2&a=1")
        assertNull(add("http://A.com:80/x?a=1&b=2#"))
        assertNull(add("https://a.com/x/?a=1&b=2&utm_source=zap"))
        assertNotNull(add("https://a.com/y"))
        assertEquals(2, store.favorites().size)
        assertNotNull(store.favoriteFor("https://a.com/x?a=1&b=2"))
    }

    @Test fun sameAddressWithDifferentChosenItemIsAnotherFavorite() {
        val canal = """{"t":"LI","x":"iniciar('A','c1')","a":"","s":"A"}"""
        assertNotNull(store.addFavorite("https://a.com/", "Site", null))
        assertNotNull(store.addFavorite("https://a.com/", "Canal A", null, action = canal))
        assertNull(store.addFavorite("https://a.com/", "Canal A de novo", null, action = canal))
        assertEquals(2, store.favorites().size)
        assertEquals(canal, Store(kv).favorites()[1].action)
        assertNull(store.favoriteFor("https://a.com/", "outro")?.id)
        assertNotNull(store.favoriteFor("https://a.com/", canal))
    }

    @Test fun survivesRestart() {
        add("https://a.com/", "A\tcom\nquebra")
        store.setFavoriteIcon("id0", "id0.png")
        val reopened = Store(kv).favorites()
        assertEquals(listOf(Favorite("id0", "A com quebra", "https://a.com/", "id0.png", 1000L)), reopened)
    }

    @Test fun renameRemoveAndBlankTitle() {
        add("https://a.com/"); add("https://b.com/")
        store.renameFavorite("id0", "  Novo nome  ")
        assertEquals("Novo nome", store.favorites()[0].title)
        store.renameFavorite("id0", "   ")
        assertEquals("https://a.com/", store.favorites()[0].title)
        assertEquals("id1", store.removeFavorite("id1")?.id)
        assertNull(store.removeFavorite("id1"))
        assertEquals(1, store.favorites().size)
    }

    @Test fun moveReordersAndClamps() {
        listOf("a", "b", "c", "d").forEach { add("https://$it.com/", it) }
        store.moveFavorite("id0", 2)
        assertEquals(listOf("b", "c", "a", "d"), store.favorites().map { it.title })
        store.moveFavorite("id0", 99)
        assertEquals(listOf("b", "c", "d", "a"), store.favorites().map { it.title })
        store.moveFavorite("id3", -99)
        assertEquals(listOf("d", "b", "c", "a"), store.favorites().map { it.title })
        store.moveFavorite("nao-existe", 1)
        assertEquals(4, store.favorites().size)
    }

    @Test fun oldFavoritesAreMigrated() {
        kv.map["favorites"] = "https://velho.com/\tVelho\nhttps://outro.com/\tOutro"
        val favs = store.favorites()
        assertEquals(listOf("Velho", "Outro"), favs.map { it.title })
        assertEquals(2, favs.map { it.id }.toSet().size)
        assertEquals(favs, Store(kv).favorites())
    }

    @Test fun trackingAndSessionParametersAreRemoved() {
        val a = UrlCheck.analyze("https://a.com/p?id=7&utm_source=x&fbclid=1&PHPSESSID=abc&sid=9#top")
        assertEquals("https://a.com/p?id=7#top", a.clean)
        assertNull(a.warning)
    }

    @Test fun temporaryAddressesAreFlagged() {
        listOf(
            "https://a.com/v?token=abc", "https://a.com/v?X-Amz-Signature=1", "https://a.com/v?expires=99",
            "https://cdn.a.com/live/ch1.m3u8", "https://cdn.a.com/v.mp4?x=1", "https://a.com/?access_token=1",
        ).forEach { assertEquals(it, UrlWarning.TEMPORARY, UrlCheck.analyze(it).warning) }
        assertNull(UrlCheck.analyze("https://a.com/canal/5").warning)
    }

    @Test fun siteRoot() {
        assertEquals("https://a.com:8080/", UrlCheck.siteRoot("https://a.com:8080/x/y?z=1"))
        assertNull(UrlCheck.siteRoot("file:///a"))
    }

    @Test fun keyIgnoresCaseSchemeDefaultPortSlashAndParameterOrder() {
        val k = UrlCheck.analyze("https://A.com/x/?b=2&a=1").key
        assertEquals(k, UrlCheck.analyze("http://a.com:80/x?a=1&b=2").key)
        assertNotEquals(k, UrlCheck.analyze("https://a.com/x?a=1").key)
    }
}
