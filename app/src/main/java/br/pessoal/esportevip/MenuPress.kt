package br.pessoal.esportevip

enum class MenuResult { SHORT, LONG }

class MenuPress(private val longMs: Long = 500) {
    private var downAt: Long? = null

    /** systemLong: o Android já marcou a tecla como segurada (KeyEvent.isLongPress). */
    fun down(timeMs: Long, repeatCount: Int, systemLong: Boolean = false): MenuResult? {
        if (repeatCount == 0) {
            downAt = timeMs
            return null
        }
        val start = downAt ?: return null
        if (!systemLong && timeMs - start < longMs) return null
        downAt = null
        return MenuResult.LONG
    }

    fun up(timeMs: Long): MenuResult? {
        val start = downAt ?: return null
        downAt = null
        return if (timeMs - start >= longMs) MenuResult.LONG else MenuResult.SHORT
    }
}
