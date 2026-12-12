package br.pessoal.esportevip

enum class BackAction { CLOSE_MENU, EXIT_FULLSCREEN, DISABLE_CURSOR, GO_BACK, GO_HOME, EXIT_APP }

data class BackState(
    val menuOpen: Boolean = false,
    val fullscreen: Boolean = false,
    val cursorOn: Boolean = false,
    val canGoBack: Boolean = false,
    val atHome: Boolean = true,
)

fun decideBack(state: BackState): BackAction = when {
    state.menuOpen -> BackAction.CLOSE_MENU
    state.fullscreen -> BackAction.EXIT_FULLSCREEN
    state.cursorOn -> BackAction.DISABLE_CURSOR
    state.canGoBack -> BackAction.GO_BACK
    !state.atHome -> BackAction.GO_HOME
    else -> BackAction.EXIT_APP
}

/** Saída de emergência: três toques em Voltar dentro da janela, para páginas que prendem o usuário. */
class BackEscape(private val windowMs: Long = 1500) {
    private val presses = ArrayDeque<Long>()

    fun register(nowMs: Long): Boolean {
        presses.addLast(nowMs)
        while (nowMs - presses.first() > windowMs) presses.removeFirst()
        if (presses.size < 3) return false
        presses.clear()
        return true
    }
}
