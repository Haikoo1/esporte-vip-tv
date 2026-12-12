package br.pessoal.esportevip

enum class Direction { UP, DOWN, LEFT, RIGHT }

data class Scroll(val dx: Int, val dy: Int)

class CursorModel(var width: Int, var height: Int) {
    var x = width / 2
    var y = height / 2

    fun moveTo(x: Int, y: Int) {
        this.x = x.coerceIn(0, maxOf(width - 1, 0))
        this.y = y.coerceIn(0, maxOf(height - 1, 0))
    }

    /** Move o ponteiro. Já encostado na borda, devolve quanto a página deve rolar. */
    fun move(dir: Direction, repeatCount: Int): Scroll {
        val step = 20 + minOf(repeatCount, 10) * 6
        val (dx, dy) = when (dir) {
            Direction.UP -> 0 to -1
            Direction.DOWN -> 0 to 1
            Direction.LEFT -> -1 to 0
            Direction.RIGHT -> 1 to 0
        }
        val oldX = x
        val oldY = y
        moveTo(x + dx * step, y + dy * step)
        return if (x == oldX && y == oldY) Scroll(dx * 120, dy * 120) else Scroll(0, 0)
    }
}
