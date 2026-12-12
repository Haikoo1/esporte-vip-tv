package br.pessoal.esportevip

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Button
import android.widget.TextView

fun Context.dp(value: Int) = (value * resources.displayMetrics.density).toInt()

object Palette {
    const val BG = "#070B14"
    const val SURFACE = "#0E1523"
    const val SURFACE_FOCUS = "#18243D"
    const val LINE = "#1C2740"
    const val ACCENT = "#E6ECF8"
    const val TEXT_DIM = "#8190AB"
    const val MUTED = "#5F6E8A"
}

private fun Context.box(fill: String, stroke: Int, radius: Int = 16) = GradientDrawable().apply {
    setColor(Color.parseColor(fill))
    cornerRadius = dp(radius).toFloat()
    // Em repouso, fio fino azulado (visível, discreto); selecionado, contorno amarelo.
    if (stroke > 0) setStroke(dp(stroke), Color.parseColor(Palette.ACCENT)) else setStroke(dp(1), Color.parseColor(Palette.LINE))
}

private fun View.pulseOnFocus(scale: Float = 1.04f) {
    onFocusChangeListener = View.OnFocusChangeListener { v, focused ->
        v.animate().scaleX(if (focused) scale else 1f).scaleY(if (focused) scale else 1f).setDuration(140).start()
    }
}

/** Botão com destaque visível a distância. */
fun Context.tvButton(label: String, onClick: () -> Unit) = Button(this).apply {
    text = label
    isAllCaps = false
    textSize = 18f
    setTextColor(Color.WHITE)
    stateListAnimator = null
    setPadding(dp(20), dp(12), dp(20), dp(12))
    background = StateListDrawable().apply {
        addState(intArrayOf(android.R.attr.state_focused), box(Palette.SURFACE_FOCUS, 3))
        addState(intArrayOf(), box(Palette.SURFACE, 0))
    }
    pulseOnFocus(1.03f)
    setOnClickListener { onClick() }
}

/** Destaque principal da central: grande, minimalista, com título + endereço. */
fun Context.heroButton(title: String, subtitle: String, onClick: () -> Unit) = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    gravity = Gravity.CENTER_VERTICAL
    isFocusable = true
    isClickable = true
    setPadding(dp(32), dp(18), dp(32), dp(18))
    fun shape(stroke: Int) = GradientDrawable().apply {
        setColor(Color.parseColor(if (stroke > 0) Palette.SURFACE_FOCUS else Palette.SURFACE))
        cornerRadius = dp(22).toFloat()
        setStroke(dp(if (stroke > 0) stroke else 1), Color.parseColor(if (stroke > 0) Palette.ACCENT else Palette.LINE))
    }
    background = StateListDrawable().apply {
        addState(intArrayOf(android.R.attr.state_focused), shape(4))
        addState(intArrayOf(), shape(0))
    }
    addView(TextView(context).apply {
        text = "▶  $title"
        textSize = 26f
        setTextColor(Color.WHITE)
        typeface = android.graphics.Typeface.DEFAULT_BOLD
    })
    addView(TextView(context).apply {
        text = subtitle
        textSize = 15f
        setTextColor(Color.parseColor(Palette.TEXT_DIM))
        setPadding(0, dp(4), 0, 0)
    })
    pulseOnFocus(1.02f)
    setOnClickListener { onClick() }
}

/** Título de seção: barra de destaque e letras espaçadas. */
fun Context.sectionTitle(label: String) = TextView(this).apply {
    text = label.uppercase()
    textSize = 14f
    letterSpacing = 0.2f
    setTextColor(Color.parseColor(Palette.MUTED))
    typeface = android.graphics.Typeface.DEFAULT_BOLD
    setPadding(dp(6), dp(22), dp(6), dp(6))
}

fun Context.tvTitle(label: String, size: Float = 22f) = TextView(this).apply {
    text = label
    textSize = size
    setTextColor(if (size >= 22f) Color.WHITE else Color.parseColor(Palette.TEXT_DIM))
    if (size >= 22f) typeface = Typeface.DEFAULT_BOLD
    setPadding(dp(6), dp(16), dp(6), dp(8))
}

fun Activity.applyFullscreen(enabled: Boolean) {
    window.decorView.systemUiVisibility = if (!enabled) 0 else
        View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_FULLSCREEN or
            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
}

private val TILE_COLORS = listOf("#2E7D32", "#1565C0", "#6A1B9A", "#C62828", "#EF6C00", "#00838F")

/** Card de favorito: ícone ou letra, nome, e borda amarela com leve aumento quando selecionado. */
fun Context.favoriteCard(
    favorite: Favorite, moving: Boolean, onOpen: () -> Unit, onManage: () -> Unit,
): LinearLayout = LinearLayout(this).apply {
    tag = favorite.id
    orientation = LinearLayout.VERTICAL
    gravity = Gravity.CENTER
    isFocusable = true
    isClickable = true
    isLongClickable = true
    setPadding(dp(10), dp(10), dp(10), dp(10))
    background = StateListDrawable().apply {
        addState(intArrayOf(android.R.attr.state_focused), box(Palette.SURFACE_FOCUS, if (moving) 6 else 3, 20))
        addState(intArrayOf(), box(Palette.SURFACE, 0, 20))
    }
    val bitmap = FavoriteIcons.load(context, favorite.icon)
    val size = dp(56)
    val logo = Catalog.logo(context, favorite.title)
    if (logo != null) {
        addView(ImageView(context).apply { setImageBitmap(logo) }, LinearLayout.LayoutParams(dp(84), size))
    } else if (bitmap != null) {
        addView(ImageView(context).apply { setImageBitmap(bitmap) }, LinearLayout.LayoutParams(size, size))
    } else {
        val host = Guard.host(favorite.url) ?: favorite.title
        addView(TextView(context).apply {
            text = favorite.title.trim().firstOrNull()?.uppercase() ?: "?"
            textSize = 26f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor(TILE_COLORS[Math.abs(host.hashCode()) % TILE_COLORS.size]))
            }
        }, LinearLayout.LayoutParams(size, size))
    }
    addView(TextView(context).apply {
        text = if (moving) "↔ ${favorite.title}" else favorite.title
        textSize = 17f
        setTextColor(Color.WHITE)
        gravity = Gravity.CENTER
        maxLines = 2
        ellipsize = TextUtils.TruncateAt.END
        setPadding(0, dp(6), 0, 0)
    }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
    setOnClickListener { onOpen() }
    setOnLongClickListener { onManage(); true }
    pulseOnFocus(1.07f)
}


internal fun focusBackground(ctx: Context, radius: Int) = StateListDrawable().apply {
    addState(intArrayOf(android.R.attr.state_focused), GradientDrawable().apply {
        setColor(Color.parseColor(Palette.SURFACE_FOCUS))
        setStroke(ctx.dp(3), Color.parseColor(Palette.ACCENT))
        cornerRadius = ctx.dp(radius).toFloat()
    })
    addState(intArrayOf(), GradientDrawable().apply {
        setColor(Color.TRANSPARENT)
        cornerRadius = ctx.dp(radius).toFloat()
    })
}

/** Botão de ação das caixas: o principal é amarelo cheio. */
internal fun pill(ctx: Context, label: String, primary: Boolean, onClick: () -> Unit) = Button(ctx).apply {
    text = label
    isAllCaps = false
    textSize = 17f
    stateListAnimator = null
    typeface = Typeface.DEFAULT_BOLD
    setTextColor(if (primary) Color.parseColor("#1A1300") else Color.WHITE)
    setPadding(ctx.dp(22), 0, ctx.dp(22), 0)
    fun shape(fill: String, stroke: Boolean) = GradientDrawable().apply {
        setColor(Color.parseColor(fill))
        cornerRadius = ctx.dp(14).toFloat()
        if (stroke) setStroke(ctx.dp(3), Color.WHITE)
    }
    val base = if (primary) Palette.ACCENT else "#232C3D"
    background = StateListDrawable().apply {
        addState(intArrayOf(android.R.attr.state_focused), shape(base, true))
        addState(intArrayOf(), shape(base, false))
    }
    setOnClickListener { onClick() }
}

/** Cabeçalho da central: marca (play), nome e frase curta. */
fun Context.headerView(title: String, subtitle: String) = LinearLayout(this).apply {
    orientation = LinearLayout.HORIZONTAL
    gravity = Gravity.CENTER_VERTICAL
    setPadding(dp(6), dp(4), dp(6), dp(4))
    addView(ImageView(context).apply { setImageResource(R.drawable.ic_mark) }, LinearLayout.LayoutParams(dp(52), dp(52)))
    addView(LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), 0, 0, 0)
        addView(TextView(context).apply {
            text = title
            textSize = 30f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
        })
        addView(TextView(context).apply {
            text = subtitle
            textSize = 15f
            setTextColor(Color.parseColor(Palette.TEXT_DIM))
        })
    })
}

/** Anel decorativo (só um traço, quase nenhum custo de memória). */
fun Context.ring(sizeDp: Int) = View(this).apply {
    background = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setStroke(dp(1), Color.parseColor(Palette.LINE))
    }
    layoutParams = android.widget.FrameLayout.LayoutParams(dp(sizeDp), dp(sizeDp))
}

/** Cartão de grupo de canais: logo pequena, nome e quantidade. */
fun Context.groupTile(title: String, count: Int, logo: android.graphics.Bitmap?, onClick: () -> Unit) = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    isFocusable = true
    isClickable = true
    setPadding(dp(16), dp(12), dp(16), dp(12))
    background = StateListDrawable().apply {
        addState(intArrayOf(android.R.attr.state_focused), box(Palette.SURFACE_FOCUS, 2, 18))
        addState(intArrayOf(), box(Palette.SURFACE, 0, 18))
    }
    addView(ImageView(context).apply {
        if (logo != null) setImageBitmap(logo)
        scaleType = ImageView.ScaleType.FIT_START
    }, LinearLayout.LayoutParams(dp(70), dp(44)))
    addView(TextView(context).apply {
        text = title
        textSize = 15f
        setTextColor(Color.WHITE)
        typeface = Typeface.DEFAULT_BOLD
        maxLines = 2
        ellipsize = TextUtils.TruncateAt.END
        setPadding(0, dp(6), 0, 0)
    }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
    addView(TextView(context).apply {
        text = "$count canais"
        textSize = 13f
        setTextColor(Color.parseColor(Palette.MUTED))
    })
    pulseOnFocus(1.03f)
    setOnClickListener { onClick() }
}
