package br.pessoal.esportevip

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.view.View

/** Ponteiro desenhado por cima da página. Não recebe toques nem foco. */
class CursorView(context: Context) : View(context) {
    private var px = 0f
    private var py = 0f
    private val size = context.dp(28).toFloat()
    private val arrow = Path().apply {
        moveTo(0f, 0f)
        lineTo(0f, size)
        lineTo(size * 0.28f, size * 0.74f)
        lineTo(size * 0.48f, size * 1.12f)
        lineTo(size * 0.66f, size * 1.02f)
        lineTo(size * 0.46f, size * 0.66f)
        lineTo(size * 0.78f, size * 0.66f)
        close()
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        style = Paint.Style.STROKE
        strokeWidth = context.dp(2).toFloat()
    }

    fun setPosition(x: Int, y: Int) {
        px = x.toFloat()
        py = y.toFloat()
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        canvas.translate(px, py)
        canvas.drawPath(arrow, fill)
        canvas.drawPath(arrow, border)
    }
}
