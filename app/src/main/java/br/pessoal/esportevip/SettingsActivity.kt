package br.pessoal.esportevip

import android.app.Activity
import android.os.Bundle
import android.text.InputType
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebView
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Toast

class SettingsActivity : Activity() {

    private lateinit var store: Store

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = Store.from(this)
        render(0)
    }

    override fun onResume() {
        super.onResume()
        applyFullscreen(store.fullscreen)
    }

    /** Redesenha a lista mantendo o foco no item que acabou de mudar. */
    private fun render(focusIndex: Int) {
        val rows = listOf<Pair<String, (Int) -> Unit>>(
            "Endereço principal: ${store.homeUrl}" to { i -> editUrl(i) },
            "Ao iniciar: ${if (store.openDirect) "abrir a página principal" else "abrir a central"}" to { i ->
                store.openDirect = !store.openDirect; render(i)
            },
            "Tela cheia: ${onOff(store.fullscreen)}" to { i ->
                store.fullscreen = !store.fullscreen; applyFullscreen(store.fullscreen); render(i)
            },
            // O botão percorre os passos: 75% até 200% e volta ao início.
            "Zoom das páginas: ${store.zoom}%" to { i ->
                if (store.zoom == Store.ZOOM_STEPS.last()) repeat(Store.ZOOM_STEPS.size) { store.zoomOut() }
                else store.zoomIn()
                render(i)
            },
            "Sempre qualidade máxima: ${onOff(store.maxQuality)} (desligue se travar)" to { i ->
                store.maxQuality = !store.maxQuality; render(i)
            },
            "Histórico: ${onOff(store.historyEnabled)}" to { i ->
                store.historyEnabled = !store.historyEnabled; render(i)
            },
            "Limpar histórico" to { _ -> store.clearHistory(); toast("Histórico apagado") },
            "Limpar cookies e dados de navegação" to { _ -> confirmClear() },
            "Bloquear redirecionamentos suspeitos: ${onOff(store.blockRedirects)}" to { i ->
                store.blockRedirects = !store.blockRedirects; render(i)
            },
            "Bloquear endereços com letras imitadas: ${onOff(store.blockLookalikes)}" to { i ->
                store.blockLookalikes = !store.blockLookalikes; render(i)
            },
            "Abrir somente sites confiáveis: ${onOff(store.trustedOnly)}" to { i ->
                store.trustedOnly = !store.trustedOnly; render(i)
            },
            "Sites confiáveis (${store.trustedSites().size})" to { i ->
                showSites("Sites confiáveis", store.trustedSites(), i) { store.untrust(it) }
            },
            "Sites bloqueados (${store.blockedSites().size})" to { i ->
                showSites("Sites bloqueados", store.blockedSites(), i) { store.unblock(it) }
            },
            "Registro de bloqueios (${store.events().size})" to { i -> showEvents(i) },
            "Ditado por voz neste aparelho: ${if (Voice.available(this)) "disponível" else "indisponível"}" to { _ ->
                toast(
                    if (Voice.available(this)) "Selecione um campo na página, segure Menu e escolha Ditar."
                    else "O sistema não oferece ditado a este app. Use o teclado da tela.",
                )
            },
        )
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(48), dp(27), dp(48), dp(27))
        }
        column.addView(tvTitle("Configurações", 30f))
        val buttons = rows.mapIndexed { i, (label, action) -> tvButton(label) { action(i) } }
        buttons.forEach {
            column.addView(it, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(8) })
        }
        column.addView(tvTitle(
            "Sempre ativos: bloqueio de downloads, de tipos perigosos de endereço, de endereços " +
                "enganosos, de certificados inválidos e de câmera, microfone e localização.", 15f))
        setContentView(ScrollView(this).apply { addView(column) })
        buttons[focusIndex].requestFocus()
    }

    private fun onOff(value: Boolean) = if (value) "ligado" else "desligado"

    private fun editUrl(index: Int) {
        val input = EditText(this).apply {
            setText(store.homeUrl)
            setSingleLine()
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        }
        TvDialog.Builder(this)
            .setTitle("Endereço principal")
            .setView(input)
            .setPositiveButton("Salvar") { _, _ ->
                if (store.setHomeUrl(input.text.toString())) render(index)
                else toast("Endereço inválido. Use http ou https.")
            }
            .setNeutralButton("Restaurar padrão") { _, _ ->
                store.setHomeUrl(AppConfig.DEFAULT_URL)
                render(index)
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun showSites(title: String, sites: Set<String>, index: Int, remove: (String) -> Unit) {
        if (sites.isEmpty()) {
            toast("Lista vazia. Use o menu enquanto navega para adicionar.")
            return
        }
        val list = sites.sorted()
        TvDialog.Builder(this)
            .setTitle("$title (OK para remover)")
            .setItems(list.toTypedArray()) { _, which -> remove(list[which]); render(index) }
            .setNegativeButton("Fechar", null)
            .show()
    }

    private fun showEvents(index: Int) {
        val events = store.events()
        if (events.isEmpty()) {
            toast("Nenhum bloqueio registrado")
            return
        }
        TvDialog.Builder(this)
            .setTitle("Registro de bloqueios")
            .setItems(events.toTypedArray(), null)
            .setPositiveButton("Fechar", null)
            .setNeutralButton("Limpar") { _, _ -> store.clearEvents(); render(index) }
            .show()
    }

    private fun confirmClear() {
        TvDialog.Builder(this)
            .setTitle("Limpar cookies e dados?")
            .setMessage("Você sairá das contas em que entrou.")
            .setPositiveButton("Limpar") { _, _ ->
                CookieManager.getInstance().removeAllCookies(null)
                CookieManager.getInstance().flush()
                WebStorage.getInstance().deleteAllData()
                WebView(this).apply { clearCache(true); destroy() }
                toast("Dados apagados")
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()
}
