package br.pessoal.esportevip

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogTest {
    private val json = File("src/main/assets/canais.json").readText()

    @Test fun parsesBundledCatalog() {
        val groups = Catalog.parse(json)
        assertEquals(24, groups.size)
        assertTrue(groups.sumOf { it.channels.size } > 900)
        assertTrue(groups.all { g -> g.channels.all { it.key.startsWith("iniciar(") } })
    }

    @Test fun actionHasChannelThenFirstOption() {
        val channel = Catalog.parse(json).first().channels.first()
        val action = org.json.JSONObject(Catalog.action(channel))
        assertEquals(channel.name, action.getString("title"))
        assertEquals(2, action.getJSONArray("steps").length())
        assertEquals("OPT", action.getJSONArray("steps").getJSONObject(1).getString("t"))
    }
}
