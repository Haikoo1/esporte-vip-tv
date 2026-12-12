package br.pessoal.esportevip

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.text.TextUtils
import android.view.KeyEvent
import android.graphics.Color
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.Button
import android.widget.EditText
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.ScrollView

/** Central inicial: endereço principal, favoritos, histórico e configurações. */
class HomeActivity : Activity() {

    private lateinit var store: Store
    private lateinit var content: LinearLayout
    private var movingId: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = Store.from(this)
        if (savedInstanceState == null && store.openDirect) open(store.homeUrl)
    }

    override fun onResume() {
        super.onResume()
        applyFullscreen(store.fullscreen)
        render(null)
    }

    private fun render(focusId: String?) {
        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(48), dp(27), dp(48), dp(27))
        }
        content.addView(headerView("Esporte VIP TV", "Seus canais, direto na TV"))

        val main = heroButton("Abrir página principal", store.homeUrl) { open(store.homeUrl) }
        content.addView(main, LinearLayout.LayoutParams(MATCH_PARENT, dp(104)).apply { setMargins(dp(6), dp(18), dp(6), dp(4)) })

        val favorites = store.favorites()
        content.addView(sectionTitle("Favoritos"))
        when {
            movingId != null -> content.addView(hint("Movendo: use as setas para mudar de lugar e aperte OK para terminar."))
            favorites.isEmpty() -> content.addView(hint(
                "Nenhum favorito ainda. Abra uma página, segure o botão Menu e escolha Adicionar aos favoritos."))
            else -> content.addView(hint("Aperte OK para abrir. Segure OK para editar. O botão Menu abre as configurações."))
        }
        if (favorites.isNotEmpty()) {
            content.addView(grid(favorites.map { favorite ->
                favoriteCard(favorite, favorite.id == movingId, { open(favorite) }, { manage(favorite) })
            }))
        }
        content.addView(sectionTitle("Outros favoritos"))
        content.addView(hint("Aperte OK no grupo e depois no canal: abre em tela cheia, já tocando."))
        val groups = Catalog.groups(this)
        groups.withIndex().groupBy { it.value.region.substringBefore(" (") + " · " + it.value.category }.forEach { (label, items) ->
            content.addView(tvTitle(label, 14f).apply { setTextColor(Color.parseColor(Palette.TEXT_DIM)); setPadding(dp(6), dp(14), dp(6), dp(4)) })
            content.addView(tileGrid(items.map { (index, group) ->
                val logo = group.channels.firstNotNullOfOrNull { Catalog.logo(this, it.name) }
                groupTile(group.title, group.channels.size, logo) {
                    startActivity(Intent(this, ChannelsActivity::class.java).putExtra(ChannelsActivity.EXTRA_GROUP, index))
                }
            }))
        }
        if (store.historyEnabled && store.history().isNotEmpty()) {
            content.addView(sectionTitle("Histórico"))
            content.addView(grid(store.history().map { page ->
                tvButton(page.title) { open(page.url) }.apply {
                    maxLines = 2
                    ellipsize = TextUtils.TruncateAt.END
                }
            }))
        }
        content.addView(grid(listOf(tvButton("⚙  Configurações") {
            startActivity(Intent(this, SettingsActivity::class.java))
        })))

        setContentView(android.widget.FrameLayout(this).apply {
            addView(ring(300).apply { translationX = resources.displayMetrics.widthPixels - dp(300) * 0.55f; translationY = -dp(300) * 0.45f })
            addView(ring(190).apply { translationX = resources.displayMetrics.widthPixels - dp(190) * 0.7f; translationY = -dp(190) * 0.3f })
            addView(ScrollView(this@HomeActivity).apply { addView(content) })
        })
        val target = focusId?.let { content.findViewWithTag<View>(it) } ?: main
        // Sem o post, o ScrollView entrega o foco ao último item da tela.
        target.post { target.requestFocus() }
    }

    private fun hint(text: String) = tvTitle(text, 15f).apply { setPadding(dp(6), 0, dp(6), dp(8)) }

    private fun tileGrid(views: List<View>) = GridLayout(this).apply {
        columnCount = TILE_COLUMNS
        val width = (resources.displayMetrics.widthPixels - dp(96)) / TILE_COLUMNS - dp(12)
        views.forEach { view ->
            addView(view, GridLayout.LayoutParams().apply {
                this.width = width
                height = dp(132)
                setMargins(dp(6), dp(6), dp(6), dp(6))
            })
        }
    }

    private fun grid(views: List<View>) = GridLayout(this).apply {
        columnCount = COLUMNS
        val width = (resources.displayMetrics.widthPixels - dp(96)) / COLUMNS - dp(12)
        views.forEach { view ->
            addView(view, GridLayout.LayoutParams().apply {
                this.width = width
                height = dp(if (view is Button) 72 else 156)
                setMargins(dp(6), dp(6), dp(6), dp(6))
            })
        }
    }

    // Reordenar: com um card escolhido, as setas o movem e OK ou Voltar terminam.
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val moving = movingId
        if (moving != null) {
            val delta = when (event.keyCode) {
                KeyEvent.KEYCODE_DPAD_LEFT -> -1
                KeyEvent.KEYCODE_DPAD_RIGHT -> 1
                KeyEvent.KEYCODE_DPAD_UP -> -COLUMNS
                KeyEvent.KEYCODE_DPAD_DOWN -> COLUMNS
                else -> 0
            }
            val done = event.keyCode in listOf(KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_BACK)
            if (delta != 0 || done) {
                if (event.action == KeyEvent.ACTION_DOWN) {
                    if (done) movingId = null else store.moveFavorite(moving, delta)
                    render(moving)
                }
                return true
            }
        }
        if (event.keyCode == KeyEvent.KEYCODE_MENU) {
            if (event.action == KeyEvent.ACTION_UP) startActivity(Intent(this, SettingsActivity::class.java))
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    private fun manage(favorite: Favorite) {
        TvDialog.Builder(this)
            .setTitle(favorite.title)
            .setItems(arrayOf("Abrir", "Renomear", "Mover", "Excluir")) { _, which ->
                when (which) {
                    0 -> open(favorite)
                    1 -> rename(favorite)
                    2 -> {
                        movingId = favorite.id
                        render(favorite.id)
                    }
                    else -> confirmDelete(favorite)
                }
            }
            .show()
    }

    private fun rename(favorite: Favorite) {
        val input = EditText(this).apply { setText(favorite.title); setSingleLine(); selectAll() }
        TvDialog.Builder(this)
            .setTitle("Novo nome")
            .setView(input)
            .setPositiveButton("Salvar") { _, _ ->
                store.renameFavorite(favorite.id, input.text.toString())
                render(favorite.id)
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun confirmDelete(favorite: Favorite) {
        TvDialog.Builder(this)
            .setTitle("Excluir \"${favorite.title}\"?")
            .setPositiveButton("Excluir") { _, _ ->
                store.removeFavorite(favorite.id)?.let { FavoriteIcons.delete(this, it.icon) }
                render(null)
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun open(favorite: Favorite) {
        if (NavigationPolicy.isAllowed(favorite.url)) {
            open(favorite.url, favorite.action)
            return
        }
        TvDialog.Builder(this)
            .setTitle("Favorito com endereço inválido")
            .setMessage("\"${favorite.title}\" não pode ser aberto.")
            .setPositiveButton("Fechar", null)
            .setNegativeButton("Excluir") { _, _ -> confirmDelete(favorite) }
            .show()
    }

    private fun open(url: String, action: String? = null) {
        startActivity(
            Intent(this, BrowserActivity::class.java)
                .putExtra(BrowserActivity.EXTRA_URL, url)
                .putExtra(BrowserActivity.EXTRA_ACTION, action),
        )
    }

    companion object {
        private const val COLUMNS = 4
        private const val TILE_COLUMNS = 4
    }
}
