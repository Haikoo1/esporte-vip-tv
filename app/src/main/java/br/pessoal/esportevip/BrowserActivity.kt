package br.pessoal.esportevip

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.net.ConnectivityManager
import android.net.Network
import android.os.Bundle
import android.os.SystemClock
import android.speech.RecognizerIntent
import android.util.Log
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.LinearLayout
import android.widget.Toast
import org.json.JSONObject
import org.json.JSONTokener
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class BrowserActivity : Activity(), WebHost {

    private lateinit var store: Store
    private lateinit var root: FrameLayout
    private lateinit var webContainer: FrameLayout
    private lateinit var webView: WebView
    private lateinit var errorView: LinearLayout
    private lateinit var retryButton: View
    private lateinit var cursorView: CursorView

    private val cursor = CursorModel(0, 0)
    private var cursorOn = false
    private val menuPress = MenuPress()
    private val backEscape = BackEscape()
    private var backPressed = false
    private var fullscreenView: View? = null
    private var fullscreenCallback: WebChromeClient.CustomViewCallback? = null
    private var lastUrl = ""
    private var pendingAction: String? = null
    private var splash: View? = null
    private var pseudoFullscreen = false
    private var pageIcon: Bitmap? = null
    private var pageIconHost: String? = null
    @Volatile private var currentRules = Rules()
    private var blockDialog: TvDialog? = null
    private val logged = HashSet<String>()

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            runOnUiThread { if (errorView.visibility == View.VISIBLE) retry() }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        store = Store.from(this)
        // Só em builds de teste: permite inspecionar a página pelo PC.
        if (applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0) {
            WebView.setWebContentsDebuggingEnabled(true)
        }

        root = FrameLayout(this)
        webContainer = FrameLayout(this)
        errorView = buildErrorView()
        cursorView = CursorView(this).apply { visibility = View.GONE }
        root.addView(webContainer, MATCH_PARENT, MATCH_PARENT)
        // Canal aberto da lista/favorito: tela escura até o vídeo estar em tela cheia, sem mostrar o site.
        intent.getStringExtra(EXTRA_ACTION)?.let { action ->
            val name = runCatching { JSONObject(action).getString("title") }.getOrDefault("")
            splash = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setBackgroundColor(Color.parseColor(Palette.BG))
                Catalog.logo(context, name)?.let { logo ->
                    addView(android.widget.ImageView(context).apply { setImageBitmap(logo) }, LinearLayout.LayoutParams(dp(210), dp(144)))
                }
                addView(TextView(context).apply { text = name; textSize = 26f; setTextColor(Color.WHITE); gravity = Gravity.CENTER })
                addView(android.widget.ProgressBar(context).apply {
                    isIndeterminate = true
                    indeterminateTintList = android.content.res.ColorStateList.valueOf(Color.parseColor(Palette.ACCENT))
                }, LinearLayout.LayoutParams(dp(44), dp(44)).apply { topMargin = dp(22) })
                addView(TextView(context).apply {
                    text = "Carregando…"; textSize = 15f; setTextColor(Color.parseColor(Palette.TEXT_DIM)); gravity = Gravity.CENTER
                    setPadding(0, dp(8), 0, 0)
                })
            }
            root.addView(splash, MATCH_PARENT, MATCH_PARENT)
        }
        root.addView(errorView, MATCH_PARENT, MATCH_PARENT)
        root.addView(cursorView, MATCH_PARENT, MATCH_PARENT)
        setContentView(root)

        root.addOnLayoutChangeListener { _, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom ->
            if (right - left != oldRight - oldLeft || bottom - top != oldBottom - oldTop) {
                cursor.width = right - left
                cursor.height = bottom - top
                cursor.moveTo(cursor.width / 2, cursor.height / 2)
                root.post { applyZoom() }
            }
        }

        lastUrl = savedInstanceState?.getString(EXTRA_URL)
            ?: intent.getStringExtra(EXTRA_URL) ?: store.homeUrl
        currentRules = store.rules()
        pendingAction = intent.getStringExtra(EXTRA_ACTION)
        createWebView()
        getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(networkCallback)
    }

    private fun createWebView() {
        webView = WebViewFactory.create(this, this)
        webContainer.addView(webView, 0, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        applyZoom()
        webView.requestFocus()
        webView.loadUrl(lastUrl)
    }

    // Zoom: a página é desenhada numa área menor (ou maior) e escalada até a tela.
    // Funciona mesmo em páginas que proíbem zoom.
    private fun applyZoom() {
        if (root.width == 0) return
        val scale = store.zoom / 100f
        webView.layoutParams = FrameLayout.LayoutParams((root.width / scale).toInt(), (root.height / scale).toInt())
        webView.pivotX = 0f
        webView.pivotY = 0f
        webView.scaleX = scale
        webView.scaleY = scale
    }

    private fun buildErrorView() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        setBackgroundColor(Color.parseColor("#0E1116"))
        visibility = View.GONE
        addView(tvTitle("Não foi possível abrir a página"), WRAP_CONTENT, WRAP_CONTENT)
        retryButton = tvButton("Tentar de novo") { retry() }
        addView(retryButton, dp(260), WRAP_CONTENT)
        addView(tvButton("Central") { finish() }, LinearLayout.LayoutParams(dp(260), WRAP_CONTENT).apply { topMargin = dp(12) })
    }

    private fun retry() {
        hideError()
        webView.reload()
    }

    private fun hideError() {
        errorView.visibility = View.GONE
        webView.visibility = View.VISIBLE
        webView.requestFocus()
    }

    // --- WebHost ---

    override fun onMainFrameError() {
        hideFullscreen()
        setCursor(false)
        webView.visibility = View.INVISIBLE
        errorView.visibility = View.VISIBLE
        retryButton.requestFocus()
    }

    override fun onPageReady() {
        val url = webView.url ?: return
        if (!NavigationPolicy.isAllowed(url)) return
        pseudoFullscreen = false
        pendingAction?.let {
            pendingAction = null
            replay(it, 0)
        }
        lastUrl = url
        if (errorView.visibility != View.VISIBLE) store.addHistory(Page(url, webView.title.orEmpty()))
    }

    override fun showFullscreen(view: View, callback: WebChromeClient.CustomViewCallback) {
        hideFullscreen()
        fullscreenView = view
        fullscreenCallback = callback
        setCursor(false)
        view.setBackgroundColor(Color.BLACK)
        webContainer.addView(view, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        view.requestFocus()
    }

    override fun hideFullscreen() {
        val view = fullscreenView ?: return
        fullscreenView = null
        webContainer.removeView(view)
        fullscreenCallback?.onCustomViewHidden()
        fullscreenCallback = null
        webView.requestFocus()
    }

    // Falta de memória pode matar o processo da página: cria outra WebView.
    override fun onRendererGone() {
        hideFullscreen()
        webContainer.removeView(webView)
        webView.destroy()
        createWebView()
    }

    // --- Proteção de navegação ---

    override fun rules() = currentRules
    override fun maxQuality() = store.maxQuality

    override fun onNewWindow(url: String) {
        val reason = Guard.check(Nav(url, webView.url, newWindow = true), currentRules)
        if (reason == null) webView.loadUrl(url) else onBlocked(reason, url, true)
    }

    override fun onBlocked(reason: BlockReason, url: String, mainFrame: Boolean) {
        record(reason, url)
        // Só o certificado mostra a tela de erro. Qualquer outra tentativa (janelas, redirecionamentos,
        // anúncios) é recusada em silêncio e fica só no registro: nada interrompe quem está assistindo.
    }

    /** Registra uma vez por motivo e site. Guarda só o nome do site, nunca o endereço completo. */
    private fun record(reason: BlockReason, url: String) {
        val site = Guard.host(url) ?: url.substringBefore(':').take(40)
        if (!logged.add("${reason.name} $site")) return
        Log.w("Protecao", "${reason.name} $site")
        val time = SimpleDateFormat("dd/MM HH:mm", Locale.US).format(Date())
        store.addEvent("$time  ${reason.message} $site")
    }

    // --- Controle remoto ---

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val down = event.action == KeyEvent.ACTION_DOWN
        when (event.keyCode) {
            KeyEvent.KEYCODE_BACK -> {
                if (down) {
                    if (event.repeatCount == 0) backPressed = true
                } else if (backPressed) {
                    backPressed = false
                    handleBack()
                }
                return true
            }
            KeyEvent.KEYCODE_MENU -> {
                val result = if (down) menuPress.down(event.eventTime, event.repeatCount, event.isLongPress) else menuPress.up(event.eventTime)
                if (result == MenuResult.SHORT) startActivity(Intent(this, SettingsActivity::class.java))
                if (result == MenuResult.LONG) openMenu()
                return true
            }
        }
        if (errorView.visibility == View.VISIBLE) return super.dispatchKeyEvent(event)

        if (event.keyCode == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) {
            if (down && event.repeatCount == 0) {
                webView.evaluateJavascript("window.__tvNav ? __tvNav.playPause() : 'none'") { raw ->
                    // Player inalcançável pelo script (outro domínio): deixa o sistema tentar.
                    if (parseFocusResult(raw) == FocusResult.None) super.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, event.keyCode))
                        .also { super.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, event.keyCode)) }
                }
            }
            return true
        }

        if (event.keyCode == KeyEvent.KEYCODE_MEDIA_FAST_FORWARD && fullscreenView == null) {
            if (down && event.repeatCount == 0) toggleFullscreen()
            return true
        }

        val direction = when (event.keyCode) {
            KeyEvent.KEYCODE_DPAD_UP -> Direction.UP
            KeyEvent.KEYCODE_DPAD_DOWN -> Direction.DOWN
            KeyEvent.KEYCODE_DPAD_LEFT -> Direction.LEFT
            KeyEvent.KEYCODE_DPAD_RIGHT -> Direction.RIGHT
            else -> null
        }
        val ok = event.keyCode == KeyEvent.KEYCODE_DPAD_CENTER || event.keyCode == KeyEvent.KEYCODE_ENTER
        if (direction == null && !ok) return super.dispatchKeyEvent(event)
        // Tela cheia do atalho: OK pausa ou retoma, as setas não fazem nada.
        if (pseudoFullscreen && !cursorOn) {
            if (down && ok && event.repeatCount == 0) {
                webView.evaluateJavascript("window.__tvNav ? __tvNav.playPause() : 'none'", null)
            }
            return true
        }
        // Vídeo em tela cheia sem cursor: as teclas vão para o player.
        if (fullscreenView != null && !cursorOn) return super.dispatchKeyEvent(event)
        if (!down) return true

        if (cursorOn) {
            if (direction != null) {
                val scroll = cursor.move(direction, event.repeatCount)
                cursorView.setPosition(cursor.x, cursor.y)
                if (scroll.dx != 0 || scroll.dy != 0) scrollPage(scroll.dx, scroll.dy)
            } else if (event.repeatCount == 0) {
                tap(cursor.x.toFloat(), cursor.y.toFloat())
            }
        } else if (direction != null) {
            moveFocus(direction)
        } else if (event.repeatCount == 0) {
            activateFocus()
        }
        return true
    }

    private fun moveFocus(direction: Direction) {
        val name = direction.name.lowercase()
        webView.evaluateJavascript("window.__tvNav ? __tvNav.move('$name') : 'none'") { raw ->
            if (parseFocusResult(raw) != FocusResult.Moved) {
                when (direction) {
                    Direction.UP -> scrollPage(0, -250)
                    Direction.DOWN -> scrollPage(0, 250)
                    Direction.LEFT -> scrollPage(-250, 0)
                    Direction.RIGHT -> scrollPage(250, 0)
                }
            }
        }
    }

    private fun activateFocus() {
        webView.evaluateJavascript("window.__tvNav ? __tvNav.activate() : 'none'") { raw ->
            when (val result = parseFocusResult(raw)) {
                is FocusResult.Tap -> tap(result.fx * root.width, result.fy * root.height)
                is FocusResult.Iframe -> {
                    cursor.moveTo((result.fx * root.width).toInt(), (result.fy * root.height).toInt())
                    setCursor(true)
                }
                else -> Unit
            }
        }
    }

    private fun scrollPage(dx: Int, dy: Int) {
        webView.evaluateJavascript("window.scrollBy($dx, $dy)", null)
    }

    /** Toque real, que alcança iframes de qualquer domínio e o vídeo em tela cheia. */
    private fun tap(x: Float, y: Float) {
        val time = SystemClock.uptimeMillis()
        val press = MotionEvent.obtain(time, time, MotionEvent.ACTION_DOWN, x, y, 0)
        val release = MotionEvent.obtain(time, time + 60, MotionEvent.ACTION_UP, x, y, 0)
        webContainer.dispatchTouchEvent(press)
        webContainer.dispatchTouchEvent(release)
        press.recycle()
        release.recycle()
    }

    private fun setCursor(on: Boolean) {
        cursorOn = on
        cursorView.visibility = if (on) View.VISIBLE else View.GONE
        if (on) cursorView.setPosition(cursor.x, cursor.y)
    }

    private fun handleBack() {
        if (backEscape.register(SystemClock.uptimeMillis())) {
            finishAffinity()
            return
        }
        val failed = errorView.visibility == View.VISIBLE
        val state = BackState(
            fullscreen = fullscreenView != null || pseudoFullscreen,
            cursorOn = cursorOn,
            canGoBack = webView.canGoBack(),
            atHome = false,
        )
        when (decideBack(state)) {
            BackAction.EXIT_FULLSCREEN -> if (pseudoFullscreen) toggleFullscreen() else hideFullscreen()
            BackAction.DISABLE_CURSOR -> setCursor(false)
            BackAction.GO_BACK -> {
                if (failed) hideError()
                webView.goBack()
            }
            // A central fica por baixo desta tela. O menu é um diálogo e trata o próprio Voltar.
            BackAction.GO_HOME, BackAction.EXIT_APP, BackAction.CLOSE_MENU -> finish()
        }
    }

    // --- Menu ---

    private fun openMenu() = withLastAction { showMenu(it) }

    private fun showMenu(action: String?) {
        val url = webView.url ?: lastUrl
        val saved = store.favoriteFor(UrlCheck.analyze(url).clean, action)
        val items = mutableListOf<Pair<String, () -> Unit>>(
            (if (saved != null) "Remover dos favoritos" else "Adicionar aos favoritos") to {
                if (saved != null) removeFavorite(saved) else saveFavorite(action)
            },
            "Tela cheia do vídeo (atalho: botão avançar)" to { toggleFullscreen() },
            "Recarregar" to { retry() },
            "Ligar/desligar cursor" to { setCursor(!cursorOn) },
            "Central" to { finish() },
            "Aumentar zoom" to { store.zoomIn(); showZoom() },
            "Diminuir zoom" to { store.zoomOut(); showZoom() },
            "Zoom padrão" to { store.resetZoom(); showZoom() },
            "Confiar neste site" to {
                store.trust(url)
                currentRules = store.rules()
                toast("Site marcado como confiável")
            },
            "Bloquear este site" to {
                store.block(url)
                toast("Site bloqueado")
                finish()
            },
            "Configurações" to { startActivity(Intent(this, SettingsActivity::class.java)) },
        )
        if (Voice.available(this)) {
            items.add(0, "Ditar no campo selecionado" to { startActivityForResult(Voice.intent(), REQUEST_VOICE) })
        }
        TvDialog.Builder(this)
            .setTitle("Menu")
            .setItems(items.map { it.first }.toTypedArray()) { _, which -> items[which].second() }
            .show()
    }

    // --- Favoritos ---

    override fun onIcon(icon: Bitmap) {
        pageIcon = icon
        pageIconHost = Guard.host(webView.url ?: "")
        // Favorito salvo antes de o ícone chegar ganha o ícone agora.
        val saved = webView.url?.let { store.favoriteFor(it) }
        if (saved != null && saved.icon == null) {
            store.setFavoriteIcon(saved.id, FavoriteIcons.save(this, saved.id, icon))
        }
    }

    /** Último item que a pessoa escolheu na página (ex.: o canal), ou null. */
    private fun withLastAction(block: (String?) -> Unit) {
        webView.evaluateJavascript("window.__tvNav ? __tvNav.lastAction() : 'none'") { raw ->
            block((JSONTokener(raw ?: "null").nextValue() as? String)?.takeIf { it != "none" })
        }
    }

    private fun itemName(action: String?) = action?.let {
        try { JSONObject(it).optString("title").trim() } catch (e: Exception) { "" }
    }?.takeIf { it.isNotEmpty() }

    // Sites que montam tudo na mesma página não têm endereço por canal: o favorito guarda
    // o item escolhido e o reabre depois que a página carrega.
    private fun replay(action: String, attempt: Int) {
        val steps = try {
            JSONObject(action).getJSONArray("steps").let { array -> (0 until array.length()).map { array.getJSONObject(it).toString() } }
        } catch (e: Exception) {
            return
        }
        replayStep(steps, 0, 0)
    }

    // Cada passo espera o item aparecer (listas carregam depois) e dá um tempo para o próximo.
    private fun replayStep(steps: List<String>, index: Int, attempt: Int) {
        if (isFinishing) return
        if (attempt > 30) { hideSplash(0); return }
        if (index >= steps.size) {
            autoFullscreen(0)
            return
        }
        webView.evaluateJavascript("window.__tvNav ? __tvNav.replay(${JSONObject.quote(steps[index])}) : 'none'") { raw ->
            val next = { webView.postDelayed({ replayStep(steps, index + 1, 0) }, 900) }
            when (val result = parseFocusResult(raw)) {
                is FocusResult.Tap -> { tap(result.fx * root.width, result.fy * root.height); next() }
                FocusResult.Moved -> next()
                else -> webView.postDelayed({ replayStep(steps, index, attempt + 1) }, 700)
            }
        }
    }

    // Favorito de canal abre direto em tela cheia: espera o player aparecer na página.
    private fun autoFullscreen(attempt: Int) {
        if (isFinishing || pseudoFullscreen) return
        if (attempt > 15) { hideSplash(0); return }
        webView.evaluateJavascript("window.__tvNav ? __tvNav.fullscreen() : 'none'") { raw ->
            when (raw?.trim('"')) {
                "on" -> { pseudoFullscreen = true; setCursor(false); hideSplash(2500) }
                "off" -> webView.evaluateJavascript("__tvNav.fullscreen()", null)
                else -> webView.postDelayed({ autoFullscreen(attempt + 1) }, 800)
            }
        }
    }

    /** Tira a tela escura de carregamento (com um tempo para o vídeo começar a aparecer). */
    private fun hideSplash(delayMs: Long) {
        val view = splash ?: return
        splash = null
        view.postDelayed({ root.removeView(view) }, delayMs)
    }

    private fun toggleFullscreen() {
        webView.evaluateJavascript("window.__tvNav ? __tvNav.fullscreen() : 'none'") { raw ->
            when (raw?.trim('"')) {
                "on" -> { pseudoFullscreen = true; setCursor(false) }
                "off" -> pseudoFullscreen = false
                else -> toast("Não achei um vídeo na página")
            }
        }
    }

    private fun saveFavorite(action: String?) {
        val url = webView.url ?: lastUrl
        if (!NavigationPolicy.isAllowed(url)) {
            toast("Esta página não pode ser salva")
            return
        }
        val analysis = UrlCheck.analyze(url)
        if (analysis.warning == null) {
            storeFavorite(analysis.clean, webView.title, action)
            return
        }
        // Endereço com chave, assinatura ou arquivo de vídeo costuma expirar.
        val dialog = TvDialog.Builder(this)
            .setTitle("Endereço temporário")
            .setMessage("Este endereço parece valer só por um tempo e pode parar de funcionar. O mais seguro é salvar a página inicial do site.")
            .setNeutralButton("Salvar mesmo assim") { _, _ -> storeFavorite(analysis.clean, webView.title, action) }
            .setNegativeButton("Cancelar", null)
        UrlCheck.siteRoot(url)?.let { root ->
            dialog.setPositiveButton("Salvar a página inicial") { _, _ -> storeFavorite(root, null, null) }
        }
        dialog.show()
    }

    private fun storeFavorite(url: String, pageTitle: String?, action: String?) {
        val title = (itemName(action) ?: pageTitle.orEmpty()).trim().take(40).ifEmpty { Guard.host(url) ?: url }
        val favorite = store.addFavorite(url, title, null, action)
        if (favorite == null) {
            toast("Esta página já está nos favoritos")
            return
        }
        val icon = pageIcon?.takeIf { pageIconHost != null && pageIconHost == Guard.host(url) }
        if (icon != null) store.setFavoriteIcon(favorite.id, FavoriteIcons.save(this, favorite.id, icon))
        currentRules = store.rules()
        toast("Salvo nos favoritos: ${favorite.title}")
    }

    private fun removeFavorite(favorite: Favorite) {
        store.removeFavorite(favorite.id)?.let { FavoriteIcons.delete(this, it.icon) }
        currentRules = store.rules()
        toast("Removido dos favoritos")
    }

    private fun showZoom() {
        applyZoom()
        toast("Zoom ${store.zoom}%")
    }

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQUEST_VOICE || resultCode != RESULT_OK) return
        val text = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull() ?: return
        webView.evaluateJavascript("window.__tvNav ? __tvNav.type(${JSONObject.quote(text)}) : 'none'") { raw ->
            if (parseFocusResult(raw) == FocusResult.None) toast("Selecione um campo de texto antes de ditar")
        }
    }

    // --- Ciclo de vida ---

    override fun onResume() {
        super.onResume()
        currentRules = store.rules()
        webView.onResume()
        applyFullscreen(store.fullscreen)
        applyZoom()
        // Voltando de outra tela em tela cheia, a camada de vídeo do Fire TV fica deslocada: rolar e voltar a reposiciona.
        if (pseudoFullscreen) webView.postDelayed({
            webView.evaluateJavascript("(function(){var y=scrollY;scrollTo(0,y>20?y-20:y+20);setTimeout(function(){scrollTo(0,y)},300)})()", null)
        }, 800)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) applyFullscreen(store.fullscreen)
    }

    override fun onPause() {
        webView.onPause() // para o áudio ao sair do app
        super.onPause()
    }

    override fun onStop() {
        CookieManager.getInstance().flush()
        super.onStop()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(EXTRA_URL, lastUrl)
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_RUNNING_LOW) Catalog.trimMemory()
    }

    override fun onDestroy() {
        getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(networkCallback)
        webContainer.removeView(webView)
        webView.destroy()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_URL = "url"
        const val EXTRA_ACTION = "action"
        private const val REQUEST_VOICE = 1
    }
}
