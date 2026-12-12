package br.pessoal.esportevip

import android.annotation.SuppressLint
import android.app.Activity
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import org.json.JSONArray

/**
 * Busca "o que está passando" no próprio site: carrega a página do site numa WebView escondida
 * (que sabe assinar os pedidos de programação) e consulta cada guia, poucas por vez.
 * A WebView é destruída ao terminar para poupar memória.
 */
class EpgFetcher(private val activity: Activity) {
    private val main = Handler(Looper.getMainLooper())
    private var web: WebView? = null
    private var pending = 0
    private var onResult: ((guide: String, title: String, hours: String) -> Unit)? = null

    @SuppressLint("SetJavaScriptEnabled")
    fun start(url: String, guides: List<String>, onResult: (String, String, String) -> Unit) {
        if (guides.isEmpty()) return
        this.onResult = onResult
        pending = guides.size
        val view = WebView(activity)
        web = view
        view.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            blockNetworkImage = true
            mediaPlaybackRequiresUserGesture = true
        }
        CookieManager.getInstance().setAcceptCookie(true)
        view.addJavascriptInterface(Bridge(), "AndroidEpg")
        view.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(v: WebView, request: WebResourceRequest): WebResourceResponse? {
                if (request.isForMainFrame) return null
                val blocked = AdFilter.shouldBlock(request.url.toString(), request.requestHeaders["Referer"], request.requestHeaders["Accept"])
                return if (blocked) WebResourceResponse("text/plain", "utf-8", 204, "No Content", emptyMap(), "".byteInputStream()) else null
            }

            override fun onPageFinished(v: WebView, u: String) {
                v.evaluateJavascript(script(guides), null)
            }

            // Nenhuma navegação para fora do site.
            override fun shouldOverrideUrlLoading(v: WebView, request: WebResourceRequest) = request.url.host != android.net.Uri.parse(url).host
        }
        view.loadUrl(url)
    }

    fun stop() {
        web?.let { it.stopLoading(); it.removeJavascriptInterface("AndroidEpg"); it.destroy() }
        web = null
        onResult = null
    }

    private fun script(guides: List<String>) = """
        (function(){
          var list=${JSONArray(guides)}, tries=0;
          function tipo(file){
            return file.length==36?'prime':/da\d+/g.test(file)||/db\d+/g.test(file)?'dgo':parseInt(file)>1000000?'gsat':parseInt(file)>10000?'izzi':parseInt(file)<10000?'vivo':/c\d+/g.test(file)?'ctv':/m\d+/g.test(file)?'mil':/n\d+/g.test(file)?'nos':/s\d+/g.test(file)?'sling':file==file.toUpperCase()?'meo':file=='fpf'?'c11':'mi';
          }
          function run(){
            var i=0, active=0;
            function next(){
              while(active<3 && i<list.length){
                (function(file){
                  active++;
                  var u='api?epg='+tipo(file)+'&id='+file;
                  ${'$'}.post({url:u,dataType:'json',timeout:timer,xhrFields:{withCredentials:true},data:{t:sts(u)},
                    success:function(d){AndroidEpg.result(file,String(d.nome1||''),String(d.hora1||''))},
                    error:function(){AndroidEpg.result(file,'','')},
                    complete:function(){active--;next()}});
                })(list[i++]);
              }
            }
            next();
          }
          (function wait(){
            if(typeof sts==='function' && typeof ${'$'}!=='undefined' && typeof timer!=='undefined') run();
            else if(tries++<40) setTimeout(wait,500);
            else AndroidEpg.fail();
          })();
        })();
    """.trimIndent()

    private inner class Bridge {
        @JavascriptInterface
        fun result(guide: String, title: String, hours: String) {
            main.post {
                onResult?.invoke(guide, title, hours)
                if (--pending <= 0) stop()
            }
        }

        @JavascriptInterface
        fun fail() {
            main.post { stop() }
        }
    }
}
