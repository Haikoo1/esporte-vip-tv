package br.pessoal.esportevip

import android.app.Dialog
import android.content.Context
import android.content.DialogInterface
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * Caixa de diálogo própria, no mesmo estilo da central. O AlertDialog do Fire OS ocupa a altura toda
 * e ignora o tema, então esta classe desenha o conteúdo e deixa a janela transparente.
 */
class TvDialog private constructor(context: Context, private val spec: Builder) : Dialog(context, R.style.AppDialog) {
    private val buttons = mutableMapOf<Int, Button>()

    fun getButton(which: Int): Button? = buttons[which]

    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        super.onCreate(savedInstanceState)
        val ctx = context
        val panel = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(ctx.dp(28), ctx.dp(24), ctx.dp(28), ctx.dp(20))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#161D2A"))
                setStroke(ctx.dp(1), Color.parseColor("#2A3447"))
                cornerRadius = ctx.dp(22).toFloat()
            }
        }
        spec.title?.let { title ->
            panel.addView(TextView(ctx).apply {
                text = title
                textSize = 24f
                setTextColor(Color.WHITE)
                typeface = Typeface.DEFAULT_BOLD
                setPadding(ctx.dp(4), 0, ctx.dp(4), ctx.dp(12))
            })
        }
        spec.message?.let { message ->
            panel.addView(TextView(ctx).apply {
                text = message
                textSize = 18f
                setTextColor(Color.parseColor("#B7C1D6"))
                setPadding(ctx.dp(4), 0, ctx.dp(4), ctx.dp(12))
            })
        }
        spec.view?.let { panel.addView(it, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)) }
        spec.items?.let { items ->
            val list = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
            items.forEachIndexed { index, label -> list.addView(row(ctx, label, index)) }
            panel.addView(ScrollView(ctx).apply { addView(list) },
                LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        }
        val actions = listOf(
            DialogInterface.BUTTON_NEUTRAL to spec.neutral,
            DialogInterface.BUTTON_NEGATIVE to spec.negative,
            DialogInterface.BUTTON_POSITIVE to spec.positive,
        ).filter { it.second != null }
        if (actions.isNotEmpty()) {
            val bar = LinearLayout(ctx).apply {
                gravity = Gravity.END
                setPadding(0, ctx.dp(12), 0, 0)
            }
            actions.forEach { (which, action) ->
                val button = pill(ctx, action!!.first, which == DialogInterface.BUTTON_POSITIVE) {
                    dismiss()
                    action.second?.onClick(this, which)
                }
                buttons[which] = button
                bar.addView(button, LinearLayout.LayoutParams(WRAP_CONTENT, ctx.dp(52)).apply { leftMargin = ctx.dp(10) })
            }
            panel.addView(bar)
        }
        setContentView(panel)
        val metrics = ctx.resources.displayMetrics
        window?.apply {
            setLayout((metrics.widthPixels * 0.55f).toInt(), WRAP_CONTENT)
            setBackgroundDrawableResource(android.R.color.transparent)
            setDimAmount(0.7f)
            attributes = attributes.apply { height = WindowManager.LayoutParams.WRAP_CONTENT }
        }
        // O diálogo cresce até o limite e a lista rola.
        panel.post {
            val max = (metrics.heightPixels * 0.88f).toInt()
            if (panel.height > max) window?.setLayout((metrics.widthPixels * 0.55f).toInt(), max)
            (panel.findFocus() ?: firstFocusable(panel))?.requestFocus()
        }
    }

    private fun firstFocusable(root: View): View? {
        val found = ArrayList<View>()
        root.addFocusables(found, View.FOCUS_DOWN)
        return found.firstOrNull()
    }

    private fun row(ctx: Context, label: String, index: Int) = TextView(ctx).apply {
        text = label
        textSize = 20f
        setTextColor(Color.WHITE)
        gravity = Gravity.CENTER_VERTICAL
        setPadding(ctx.dp(20), ctx.dp(14), ctx.dp(20), ctx.dp(14))
        isFocusable = true
        isClickable = true
        background = focusBackground(ctx, 14)
        layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { setMargins(0, ctx.dp(3), 0, ctx.dp(3)) }
        setOnClickListener {
            dismiss()
            spec.onItem?.onClick(this@TvDialog, index)
        }
    }

    class Builder(private val context: Context) {
        internal var title: CharSequence? = null
        internal var message: CharSequence? = null
        internal var view: View? = null
        internal var items: Array<String>? = null
        internal var onItem: DialogInterface.OnClickListener? = null
        internal var positive: Pair<String, DialogInterface.OnClickListener?>? = null
        internal var negative: Pair<String, DialogInterface.OnClickListener?>? = null
        internal var neutral: Pair<String, DialogInterface.OnClickListener?>? = null

        fun setTitle(value: CharSequence) = apply { title = value }
        fun setMessage(value: CharSequence) = apply { message = value }
        fun setView(value: View) = apply { view = value }
        fun setItems(value: Array<String>, listener: DialogInterface.OnClickListener?) = apply {
            items = value
            onItem = listener
        }
        fun setPositiveButton(label: String, listener: DialogInterface.OnClickListener?) = apply { positive = label to listener }
        fun setNegativeButton(label: String, listener: DialogInterface.OnClickListener?) = apply { negative = label to listener }
        fun setNeutralButton(label: String, listener: DialogInterface.OnClickListener?) = apply { neutral = label to listener }
        fun show(): TvDialog = TvDialog(context, this).also { it.show() }
    }
}
