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
import androidx.compose.ui.platform.LocalContext
import com.stickerbook.app.R
import com.stickerbook.app.links.LinkMeta
import com.stickerbook.app.links.Shop
import org.json.JSONArray
import org.json.JSONObject

/** What the hidden browser saw on a page. [name] is a product's own, without the shop's words around it. */
class Seen(val title: String?, val desc: String?, val poster: String?, val product: Boolean, val name: String?, val price: String?, val photo: String?, val page: String)

/**
 * For pages that won't describe themselves to a plain download (many shops, social sites):
 * open the page in a hidden browser, read its title, and photograph the top of it as the cover.
 * One page at a time, off screen.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun LinkSnapper(vm: BoardViewModel) {
    val job = vm.snaps.firstOrNull() ?: return
    val ctx = LocalContext.current
    val reader = remember { ctx.resources.openRawResource(R.raw.read_page).bufferedReader().use { it.readText() } }
    key(job.id) {
        val state = remember { arrayOfNulls<Any>(1) } // [WebView]
        val done = remember { booleanArrayOf(false) }
        val tries = remember { intArrayOf(0) }
        val late = remember { booleanArrayOf(false) }
        fun finish(w: WebView?, seen: Seen?, loaded: Boolean = true) {
            if (done[0]) return
            done[0] = true
            var shot: Bitmap? = null
            if (loaded && w != null && job.needCover && w.width > 0 && w.height > 0) {
                shot = runCatching {
                    Bitmap.createBitmap(w.width, w.height, Bitmap.Config.ARGB_8888).also { w.draw(Canvas(it)) }
                }.getOrNull()
            }
            vm.snapDone(job, seen, shot)
            runCatching { w?.stopLoading(); w?.destroy() }
        }
        fun read(w: WebView) {
            if (done[0]) return
            // the page's own title and description, once it has run its scripts; for films also the poster, for products the price and photo
            w.evaluateJavascript(reader) { res ->
                val o = runCatching { JSONObject(JSONArray("[$res]").getString(0)) }.getOrNull()
                fun say(k: String) = o?.optString(k)?.trim()?.ifEmpty { null }
                val page = w.url ?: job.url
                val price = Shop.price(say("price"), say("currency"), page)
                val seen = Seen(LinkMeta.usableTitle(say("title")), say("desc"), say("poster"), o?.optBoolean("product") == true, LinkMeta.usableTitle(say("name"))?.let(Shop::cleanTitle), price, say("photo"), page)
                // film sites first show a "checking your browser" page, or fill the page in late: look again
                val missing = (job.needPoster && seen.poster == null) || (job.needTitle && seen.title == null) ||
                    (job.product && ((job.needPhoto && seen.photo == null) || (job.needPrice && price == null)))
                if (missing && !late[0] && tries[0]++ < 6) w.postDelayed({ read(w) }, 1500)
                else finish(w, seen)
            }
        }
        // give up after 15 s; and if even that last look never answers, move on so the next link isn't stuck behind this one
        LaunchedEffect(Unit) {
            delay(15_000); late[0] = true; (state[0] as? WebView)?.let { read(it) } ?: finish(null, null)
            delay(3_000); finish(state[0] as? WebView, null, loaded = false)
        }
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
                        // a page trying to jump into its own app (intent://, imdb://): stay on the web page
                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                            request.url.scheme?.lowercase() !in listOf("http", "https")
                        // no internet, or the page won't open: don't take the browser's error page for the real one
                        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                            if (request.isForMainFrame) view.post { finish(view, null, loaded = false) }
                        }
                        // the page crashed its own process: drop it, or Android closes the whole app
                        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                            view.post { finish(view, null, loaded = false) }
                            return true
                        }
                        override fun onPageFinished(view: WebView, url: String?) {
                            view.postDelayed({ read(view) }, 2200) // let late images and banners settle
                        }
                    }
                    loadUrl(job.url)
                }
            },
            modifier = Modifier.offset { IntOffset(-20000, 0) }.requiredSize(400.dp, if (job.product) 800.dp else 300.dp),
        )
    }
}
