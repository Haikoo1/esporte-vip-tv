package br.pessoal.esportevip

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.os.Bundle
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextUtils
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.ScrollView

/** Lista os canais de um grupo; OK abre o canal em tela cheia, já tocando. Mostra o que está passando. */
class ChannelsActivity : Activity() {
    private lateinit var store: Store
    private var epg: EpgFetcher? = null
    private val byGuide = HashMap<String, MutableList<Pair<Button, Channel>>>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = Store.from(this)
        val group = Catalog.groups(this).getOrNull(intent.getIntExtra(EXTRA_GROUP, -1))
        if (group == null) {
            finish()
            return
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(48), dp(27), dp(48), dp(27))
        }
        content.addView(tvTitle(group.title, 30f))
        content.addView(sectionTitle((group.subtitle.ifEmpty { "Canais" }) + " · ${group.channels.size} canais"))
        val width = (resources.displayMetrics.widthPixels - dp(96)) / COLUMNS - dp(12)
        val grid = GridLayout(this).apply { columnCount = COLUMNS }
        var first: View? = null
        group.channels.forEach { channel ->
            val button = tvButton(channel.name) {
                startActivity(
                    Intent(this, BrowserActivity::class.java)
                        .putExtra(BrowserActivity.EXTRA_URL, AppConfig.DEFAULT_URL)
                        .putExtra(BrowserActivity.EXTRA_ACTION, Catalog.action(channel)),
                )
            }.apply {
                maxLines = 3
                ellipsize = TextUtils.TruncateAt.END
                gravity = Gravity.CENTER_VERTICAL or Gravity.START
                Catalog.logo(context, channel.name)?.let {
                    val logo = BitmapDrawable(resources, it).apply { setBounds(0, 0, dp(70), dp(48)) }
                    setCompoundDrawables(logo, null, null, null)
                    compoundDrawablePadding = dp(14)
                }
            }
            Catalog.guide(channel)?.let { byGuide.getOrPut(it) { mutableListOf() }.add(button to channel) }
            if (first == null) first = button
            grid.addView(button, GridLayout.LayoutParams().apply {
                this.width = width
                height = dp(84)
                setGravity(Gravity.FILL)
                setMargins(dp(6), dp(6), dp(6), dp(6))
            })
        }
        content.addView(grid)
        setContentView(ScrollView(this).apply { addView(content) })
        first?.post { first?.requestFocus() }
        epg = EpgFetcher(this).also { fetcher ->
            fetcher.start(AppConfig.DEFAULT_URL, byGuide.keys.toList()) { guide, title, hours -> showProgram(guide, title, hours) }
        }
    }

    /** Põe "agora" embaixo do nome, menor e mais apagado. */
    private fun showProgram(guide: String, title: String, hours: String) {
        if (title.isBlank() || title.contains("Nenhum programa", ignoreCase = true)) return
        byGuide[guide]?.forEach { (button, channel) ->
            val text = SpannableStringBuilder(channel.name)
            val start = text.length
            text.append("\n")
            val begin = hours.substringBefore("-").trim()
            if (begin.isNotBlank()) text.append(begin).append("  ·  ")
            text.append(title)
            text.setSpan(RelativeSizeSpan(0.78f), start, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            text.setSpan(ForegroundColorSpan(Color.parseColor(Palette.TEXT_DIM)), start, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            text.setSpan(StyleSpan(Typeface.NORMAL), start, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            button.text = text
            button.maxLines = 2
        }
    }

    override fun onResume() {
        super.onResume()
        applyFullscreen(store.fullscreen)
    }

    override fun onDestroy() {
        epg?.stop()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_GROUP = "group"
        private const val COLUMNS = 3
    }

    override fun onKeyUp(keyCode: Int, event: android.view.KeyEvent): Boolean {
        if (keyCode != android.view.KeyEvent.KEYCODE_MENU) return super.onKeyUp(keyCode, event)
        startActivity(android.content.Intent(this, SettingsActivity::class.java))
        return true
    }
}
