package br.pessoal.esportevip

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.Bitmap
import android.net.http.SslError
import android.os.Message
import android.util.Log
import android.view.View
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.SafeBrowsingResponse
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient

interface WebHost {
    fun onMainFrameError()
    fun onPageReady()
    fun showFullscreen(view: View, callback: WebChromeClient.CustomViewCallback)
    fun hideFullscreen()
    fun onRendererGone()
    /** Regras atuais. Chamado também fora da thread principal. */
    fun rules(): Rules
    fun maxQuality(): Boolean
    /** url vazia quando a página não informou o destino. */
    fun onBlocked(reason: BlockReason, url: String, mainFrame: Boolean)
    fun onNewWindow(url: String)
    fun onIcon(icon: Bitmap)
}

object WebViewFactory {

    @SuppressLint("SetJavaScriptEnabled")
    fun create(context: Context, host: WebHost): WebView {
        val script = context.assets.open("spatialnav.js").bufferedReader().use { it.readText() }
        val web = WebView(context)
        web.setBackgroundColor(Color.BLACK)
        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            mediaPlaybackRequiresUserGesture = false
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            useWideViewPort = true
            loadWithOverviewMode = true
            // true faz todo pedido de janela passar por onCreateWindow, que recusa.
            // Com false, um pop-up de anúncio substituiria a página atual.
            setSupportMultipleWindows(true)
            javaScriptCanOpenWindowsAutomatically = false
            safeBrowsingEnabled = true
        }
        web.setDownloadListener { url, _, _, _, _ -> host.onBlocked(BlockReason.DOWNLOAD, url, true) }
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, true)

        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val url = request.url.toString()
                val nav = Nav(url, view.url, request.isForMainFrame, request.hasGesture(), request.isRedirect)
                val reason = Guard.check(nav, host.rules()) ?: return false
                host.onBlocked(reason, url, request.isForMainFrame)
                return true
            }

            // Sites bloqueados também não carregam anúncios, scripts ou quadros dentro de outras páginas.
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                if (request.isForMainFrame) return null
                val url = request.url.toString()
                if (AdFilter.shouldBlock(url, request.requestHeaders["Referer"], request.requestHeaders["Accept"])) {
                    Log.i("Anuncios", "bloqueado " + (Guard.host(url) ?: url.take(40)))
                    return WebResourceResponse("text/plain", "utf-8", 204, "No Content", emptyMap(), "".byteInputStream())
                }
                val site = Guard.host(url) ?: return null
                if (!Guard.matches(site, host.rules().blocked)) return if (host.maxQuality()) QualityFilter.intercept(request) else null
                view.post { host.onBlocked(BlockReason.BLOCKED_SITE, url, false) }
                return WebResourceResponse("text/plain", "utf-8", "".byteInputStream())
            }

            // Redirecionamentos do servidor e carregamentos do próprio app passam por aqui.
            override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                if (!url.startsWith("http", ignoreCase = true)) return
                val reason = Guard.check(Nav(url, null), host.rules()) ?: return
                if (reason.canOverride) return
                view.stopLoading()
                host.onBlocked(reason, url, true)
            }

            override fun onSafeBrowsingHit(view: WebView, request: WebResourceRequest, threatType: Int, callback: SafeBrowsingResponse) {
                callback.backToSafety(false)
                host.onBlocked(BlockReason.MALWARE, request.url.toString(), request.isForMainFrame)
            }

            // Páginas com anúncios podem demorar a "terminar": o foco já vale assim que aparecem.
            override fun onPageCommitVisible(view: WebView, url: String) {
                view.evaluateJavascript(script, null)
            }

            override fun onPageFinished(view: WebView, url: String) {
                view.evaluateJavascript(script, null)
                host.onPageReady()
            }

            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                // Falha de anúncio ou imagem não derruba a página.
                if (request.isForMainFrame) host.onMainFrameError()
            }

            @SuppressLint("WebViewClientOnReceivedSslError")
            override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
                handler.cancel()
                host.onBlocked(BlockReason.CERTIFICATE, error.url, false)
                if (error.url == view.url) host.onMainFrameError()
            }

            override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                host.onRendererGone()
                return true
            }
        }

        web.webChromeClient = object : WebChromeClient() {
            // Nunca cria outra janela nem outra WebView. Se foi um link tocado, o endereço
            // é lido da própria página, validado e aberto na tela principal.
            override fun onCreateWindow(view: WebView, isDialog: Boolean, isUserGesture: Boolean, resultMsg: Message): Boolean {
                val hit = view.hitTestResult
                val link = hit.extra.takeIf { isUserGesture && hit.type == WebView.HitTestResult.SRC_ANCHOR_TYPE }
                if (link != null) host.onNewWindow(link) else host.onBlocked(BlockReason.NEW_WINDOW, "", true)
                return false
            }

            override fun onPermissionRequest(request: PermissionRequest) {
                // Só DRM padrão. Câmera e microfone ficam negados.
                val drm = request.resources.filter { it == PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID }
                if (drm.size < request.resources.size) {
                    host.onBlocked(BlockReason.PERMISSION, request.origin.toString(), true)
                }
                if (drm.isEmpty()) request.deny() else request.grant(drm.toTypedArray())
            }

            override fun onGeolocationPermissionsShowPrompt(origin: String, callback: GeolocationPermissions.Callback) {
                callback.invoke(origin, false, false)
                host.onBlocked(BlockReason.PERMISSION, origin, true)
            }

            override fun onReceivedIcon(view: WebView, icon: Bitmap) = host.onIcon(icon)

            override fun onShowCustomView(view: View, callback: CustomViewCallback) = host.showFullscreen(view, callback)

            override fun onHideCustomView() = host.hideFullscreen()
        }
        return web
    }
}
