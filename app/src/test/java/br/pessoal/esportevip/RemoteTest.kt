package br.pessoal.esportevip

import org.junit.Assert.*
import org.junit.Test

class RemoteTest {
    @Test fun shortPress() {
        val m = MenuPress()
        assertNull(m.down(0, 0)); assertEquals(MenuResult.SHORT, m.up(100))
    }

    @Test fun longPressFiresOnce() {
        val m = MenuPress()
        m.down(0, 0)
        assertEquals(MenuResult.LONG, m.down(600, 1))
        assertNull(m.down(700, 2)); assertNull(m.up(800))
    }

    @Test fun systemLongFlagFiresImmediately() {
        val m = MenuPress()
        m.down(0, 0)
        assertEquals(MenuResult.LONG, m.down(10, 1, systemLong = true))
        assertNull(m.up(20))
    }

    @Test fun cursorAccelerates() {
        val c = CursorModel(1920, 1080)
        c.move(Direction.RIGHT, 0); assertEquals(980, c.x)
        c.move(Direction.RIGHT, 50); assertEquals(1060, c.x)
    }

    @Test fun cursorClampsThenScrolls() {
        val c = CursorModel(1920, 1080)
        c.moveTo(1915, 540)
        assertEquals(Scroll(0, 0), c.move(Direction.RIGHT, 0)); assertEquals(1919, c.x)
        assertEquals(Scroll(120, 0), c.move(Direction.RIGHT, 0))
        c.moveTo(5000, -5); assertEquals(1919, c.x); assertEquals(0, c.y)
        assertEquals(Scroll(0, -120), c.move(Direction.UP, 0))
    }

    @Test fun parsesScriptAnswers() {
        assertEquals(FocusResult.Tap(0.5f, 0.25f), parseFocusResult("\"tap:0.5:0.25\""))
        assertEquals(FocusResult.Iframe(0.1f, 0.9f), parseFocusResult("\"iframe:0.1:0.9\""))
        assertEquals(FocusResult.Moved, parseFocusResult("\"moved\""))
    }

    @Test fun garbageIsNone() {
        listOf(null, "null", "", "\"none\"", "\"tap:abc:1\"", "\"tap:0.5\"")
            .forEach { assertEquals("$it", FocusResult.None, parseFocusResult(it)) }
    }
}
