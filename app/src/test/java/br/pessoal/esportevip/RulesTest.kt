package br.pessoal.esportevip

import org.junit.Assert.*
import org.junit.Test

class RulesTest {
    @Test fun allowsOnlyWebUrlsWithHost() {
        listOf("https://esportevip.elementfx.com/", "http://a.com", "HTTPS://A.COM/x?q=a|b")
            .forEach { assertTrue(it, NavigationPolicy.isAllowed(it)) }
        listOf("intent://x#Intent;end", "market://details?id=a", "file:///sdcard/a",
            "javascript:alert(1)", "data:text/html,a", "https://", "", null)
            .forEach { assertFalse("$it", NavigationPolicy.isAllowed(it)) }
    }

    @Test fun backFollowsSpecOrder() {
        val all = BackState(menuOpen = true, fullscreen = true, cursorOn = true, canGoBack = true, atHome = false)
        assertEquals(BackAction.CLOSE_MENU, decideBack(all))
        assertEquals(BackAction.EXIT_FULLSCREEN, decideBack(all.copy(menuOpen = false)))
        assertEquals(BackAction.DISABLE_CURSOR, decideBack(all.copy(menuOpen = false, fullscreen = false)))
        assertEquals(BackAction.GO_BACK, decideBack(BackState(canGoBack = true, atHome = false)))
        assertEquals(BackAction.GO_HOME, decideBack(BackState(atHome = false)))
        assertEquals(BackAction.EXIT_APP, decideBack(BackState()))
    }

    @Test fun threeQuickPressesEscape() {
        val e = BackEscape()
        assertFalse(e.register(0)); assertFalse(e.register(500)); assertTrue(e.register(1000))
    }

    @Test fun slowPressesDoNotEscape() {
        val e = BackEscape()
        assertFalse(e.register(0)); assertFalse(e.register(1000)); assertFalse(e.register(2000))
    }
}
