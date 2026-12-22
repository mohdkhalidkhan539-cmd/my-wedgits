package com.stickerbook.app.ui

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay
import org.json.JSONArray

/**
 * For pages that won't describe themselves to a plain download (many shops, social sites):
 * open the page in a hidden browser, read its title, and photograph the top of it as the cover.
 * One page at a time, off screen.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun LinkSnapper(vm: BoardViewModel) {
    val job = vm.snaps.firstOrNull() ?: return
    key(job.id) {
        val state = remember { arrayOfNulls<Any>(1) } // [WebView]
        val done = remember { booleanArrayOf(false) }
        fun finish(w: WebView?, title: String?, desc: String?, poster: String? = null, loaded: Boolean = true) {
            if (done[0]) return
            done[0] = true
            var shot: Bitmap? = null
            if (loaded && w != null && job.needCover && w.width > 0 && w.height > 0) {
                shot = runCatching {
                    Bitmap.createBitmap(w.width, w.height, Bitmap.Config.ARGB_8888).also { w.draw(Canvas(it)) }
                }.getOrNull()
            }
            vm.snapDone(job, title, desc, shot, poster)
            runCatching { w?.stopLoading(); w?.destroy() }
        }
        fun read(w: WebView) {
            if (done[0]) return
            // the page's own title and description, once it has run its scripts; for films also the poster
            // (from its structured data, else its share image)
            w.evaluateJavascript(
                """(function(){var m=function(k){var e=document.querySelector('meta[property="'+k+'"],meta[name="'+k+'"]');return e?e.content:''};
                   var poster='';
                   var find=function(x){if(!x)return null;if(Array.isArray(x)){for(var i=0;i<x.length;i++){var r=find(x[i]);if(r)return r}return null}
                     if(typeof x!=='object')return null;var t=[].concat(x['@type']||'').join(',');if(/Movie|TVSeries|TVSeason|CreativeWorkSeries/.test(t))return x;
                     return find(x['@graph'])||find(x.mainEntity)};
                   document.querySelectorAll('script[type="application/ld+json"]').forEach(function(s){if(poster)return;
                     try{var f=find(JSON.parse(s.textContent.replace('/* <![CDATA[ */','').replace('/* ]]> */','')));
                       if(f){var i=f.image;if(Array.isArray(i))i=i[0];if(i&&typeof i==='object')i=i.url||i.contentUrl;if(i)poster=new URL(i,location.href).href}}catch(e){}});
                   if(!poster){var o=m('og:image')||m('twitter:image');if(o)poster=new URL(o,location.href).href}
                   return JSON.stringify([m('og:title')||document.title||'', m('og:description')||m('description')||'', poster]);})()""",
            ) { res ->
                val arr = runCatching { JSONArray(JSONArray("[$res]").getString(0)) }.getOrNull()
                finish(w, arr?.optString(0)?.trim()?.ifEmpty { null }, arr?.optString(1)?.trim()?.ifEmpty { null }, arr?.optString(2)?.trim()?.ifEmpty { null })
            }
        }
        LaunchedEffect(Unit) { delay(15_000); (state[0] as? WebView)?.let { read(it) } ?: finish(null, null, null) } // give up after 15 s
        AndroidView(
            factory = { ctx ->
                WebView(ctx).apply {
                    state[0] = this
                    setLayerType(View.LAYER_TYPE_SOFTWARE, null) // so it can be drawn into a picture
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.loadWithOverviewMode = true
                    settings.useWideViewPort = true
                    settings.mediaPlaybackRequiresUserGesture = true
                    webViewClient = object : WebViewClient() {
                        // no internet, or the page won't open: don't take the browser's error page for the real one
                        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                            if (request.isForMainFrame) view.post { finish(view, null, null, loaded = false) }
                        }
                        // the page crashed its own process: drop it, or Android closes the whole app
                        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                            view.post { finish(view, null, null, loaded = false) }
                            return true
                        }
                        override fun onPageFinished(view: WebView, url: String?) {
                            view.postDelayed({ read(view) }, 2200) // let late images and banners settle
                        }
                    }
                    loadUrl(job.url)
                }
            },
            modifier = Modifier.offset { IntOffset(-20000, 0) }.requiredSize(400.dp, 300.dp),
        )
    }
}
