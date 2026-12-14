package live.zerolag.match.calltest.ui.services

import android.annotation.SuppressLint
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.TextView
import live.zerolag.match.calltest.R
import live.zerolag.match.calltest.hotspot.WifiNetwork
import live.zerolag.match.calltest.secure.SecureSession
import live.zerolag.match.calltest.ui.RtlActivity

class ServiceWebActivity : RtlActivity() {
    private lateinit var web: WebView
    private lateinit var chrome: View
    private lateinit var titleBar: View
    private lateinit var fullscreen: FrameLayout
    private var customView: View? = null
    private var customCallback: WebChromeClient.CustomViewCallback? = null
    private var pageFullscreen = false

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_service_web)
        if (SecureSession.connected) WifiNetwork.unbindProcess(this)
        else WifiNetwork.bindProcess(this)

        val title = intent.getStringExtra(EXTRA_TITLE).orEmpty()
        val url = intent.getStringExtra(EXTRA_URL).orEmpty()
        findViewById<TextView>(R.id.serviceTitle).text = title.ifBlank { "خدمة" }
        findViewById<ImageButton>(R.id.btnServiceClose).setOnClickListener { finish() }

        chrome = findViewById(R.id.serviceChrome)
        titleBar = findViewById(R.id.serviceTitleBar)
        fullscreen = findViewById(R.id.webFullscreen)
        web = findViewById(R.id.serviceWeb)
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        @Suppress("DEPRECATION")
        web.settings.databaseEnabled = true
        web.settings.loadsImagesAutomatically = true
        web.settings.blockNetworkImage = false
        web.settings.mediaPlaybackRequiresUserGesture = false
        web.settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
        web.settings.useWideViewPort = true
        web.settings.loadWithOverviewMode = true
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, true)
        web.addJavascriptInterface(MatchWebBridge(), "MatchWeb")
        web.webChromeClient = object : WebChromeClient() {
            override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                if (customView != null) {
                    callback?.onCustomViewHidden()
                    return
                }
                customView = view
                customCallback = callback
                hideSystemBars(true)
                chrome.visibility = View.GONE
                fullscreen.visibility = View.VISIBLE
                fullscreen.addView(
                    view,
                    FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    ),
                )
            }

            override fun onHideCustomView() {
                fullscreen.removeAllViews()
                fullscreen.visibility = View.GONE
                chrome.visibility = View.VISIBLE
                hideSystemBars(false)
                customCallback?.onCustomViewHidden()
                customView = null
                customCallback = null
            }
        }
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                view.loadUrl(request.url.toString())
                return true
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                view?.evaluateJavascript(FULLSCREEN_POLYFILL, null)
            }
        }
        if (url.isBlank()) finish() else web.loadUrl(url)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (customView != null) {
            web.webChromeClient?.onHideCustomView()
            return
        }
        if (pageFullscreen) {
            applyPageFullscreen(false)
            web.evaluateJavascript(
                "document.exitFullscreen&&document.exitFullscreen()",
                null,
            )
            return
        }
        if (this::web.isInitialized && web.canGoBack()) web.goBack() else super.onBackPressed()
    }

    override fun onDestroy() {
        if (this::web.isInitialized) web.destroy()
        super.onDestroy()
    }

    private fun applyPageFullscreen(on: Boolean) {
        pageFullscreen = on
        titleBar.visibility = if (on) View.GONE else View.VISIBLE
        hideSystemBars(on)
    }

    private fun hideSystemBars(on: Boolean) {
        if (on) {
            window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
            window.decorView.systemUiVisibility =
                View.SYSTEM_UI_FLAG_FULLSCREEN or
                    View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_VISIBLE
        }
    }

    inner class MatchWebBridge {
        @JavascriptInterface
        fun enterFullscreen() {
            runOnUiThread { applyPageFullscreen(true) }
        }

        @JavascriptInterface
        fun exitFullscreen() {
            runOnUiThread { applyPageFullscreen(false) }
        }
    }

    companion object {
        const val EXTRA_URL = "url"
        const val EXTRA_TITLE = "title"

        private const val FULLSCREEN_POLYFILL = """
(function(){
  if (window.__matchFsPoly) return;
  window.__matchFsPoly = true;
  var orig = Element.prototype.requestFullscreen || Element.prototype.webkitRequestFullscreen;
  function fill(el){
    el.setAttribute('data-match-fs','1');
    el.style.setProperty('position','fixed','important');
    el.style.setProperty('inset','0','important');
    el.style.setProperty('width','100%','important');
    el.style.setProperty('height','100%','important');
    el.style.setProperty('z-index','2147483647','important');
    el.style.setProperty('background','#000','important');
  }
  function unfill(el){
    el.removeAttribute('data-match-fs');
    el.style.removeProperty('position');
    el.style.removeProperty('inset');
    el.style.removeProperty('width');
    el.style.removeProperty('height');
    el.style.removeProperty('z-index');
    el.style.removeProperty('background');
  }
  Element.prototype.requestFullscreen = function(){
    var el = this;
    try {
      if (orig) {
        var r = orig.call(el);
        if (r && typeof r.then === 'function') {
          return r.catch(function(){ fill(el); MatchWeb.enterFullscreen(); });
        }
      }
    } catch (e) {}
    setTimeout(function(){
      if (!document.fullscreenElement && !document.webkitFullscreenElement) {
        fill(el);
        MatchWeb.enterFullscreen();
      }
    }, 250);
    return Promise.resolve();
  };
  Element.prototype.webkitRequestFullscreen = Element.prototype.requestFullscreen;
  var dexit = Document.prototype.exitFullscreen || Document.prototype.webkitExitFullscreen;
  Document.prototype.exitFullscreen = function(){
    document.querySelectorAll('[data-match-fs]').forEach(unfill);
    MatchWeb.exitFullscreen();
    try { if (dexit) return dexit.call(this); } catch (e) {}
    return Promise.resolve();
  };
  Document.prototype.webkitExitFullscreen = Document.prototype.exitFullscreen;
})();
"""
    }
}
