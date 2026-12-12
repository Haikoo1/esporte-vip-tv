package br.pessoal.esportevip

import org.junit.Assert.*
import org.junit.Test

class StoreTest {
    private val kv = object : KeyValue {
        val map = HashMap<String, String>()
        override fun get(key: String) = map[key]
        override fun put(key: String, value: String) { map[key] = value }
    }
    private val store = Store(kv)

    @Test fun defaults() {
        assertEquals(AppConfig.DEFAULT_URL, store.homeUrl)
        assertFalse(store.openDirect)
        assertTrue(store.fullscreen)
        assertFalse(store.historyEnabled)
        assertEquals(100, store.zoom)
    }

    @Test fun invalidHomeUrlIsRejected() {
        assertFalse(store.setHomeUrl("file:///a"))
        assertFalse(store.setHomeUrl("   "))
        assertEquals(AppConfig.DEFAULT_URL, store.homeUrl)
        assertTrue(store.setHomeUrl("  https://a.com/  "))
        assertEquals("https://a.com/", store.homeUrl)
    }

    @Test fun addressWithoutSchemeGetsHttps() {
        assertTrue(store.setHomeUrl("a.com"))
        assertEquals("https://a.com", store.homeUrl)
    }

    @Test fun historyOffRecordsNothing() {
        store.addHistory(Page("https://a.com", "A"))
        assertTrue(store.history().isEmpty())
    }

    @Test fun historyNewestFirstNoDuplicatesCapped() {
        store.historyEnabled = true
        for (i in 1..40) store.addHistory(Page("https://a.com/$i", "$i"))
        store.addHistory(Page("https://a.com/20", "20"))
        assertEquals(30, store.history().size)
        assertEquals("20", store.history()[0].title)
        assertEquals(1, store.history().count { it.title == "20" })
        store.clearHistory()
        assertTrue(store.history().isEmpty())
    }

    @Test fun zoomStepsStayInRange() {
        repeat(20) { store.zoomIn() }
        assertEquals(200, store.zoom)
        repeat(20) { store.zoomOut() }
        assertEquals(75, store.zoom)
    }
}
