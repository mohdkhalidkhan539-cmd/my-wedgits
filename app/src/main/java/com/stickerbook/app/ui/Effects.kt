package com.stickerbook.app.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas as ACanvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Shader
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/** Short paper sounds, made on the fly (no sound files). */
object Sfx {
    private const val RATE = 44100

    private fun play(pcm: ShortArray) {
        Thread {
            runCatching {
                val t = AudioTrack.Builder()
                    .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                    .setAudioFormat(AudioFormat.Builder().setSampleRate(RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                    .setBufferSizeInBytes(pcm.size * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                t.write(pcm, 0, pcm.size)
                t.play()
                Thread.sleep(pcm.size * 1000L / RATE + 120)
                t.release()
            }
        }.start()
    }

    /** a soft crinkle that rises as the sticker lifts */
    private val peelPcm by lazy {
        val n = (RATE * 0.55).toInt(); val out = ShortArray(n)
        var x1 = 0.0; var x2 = 0.0; var y1 = 0.0; var y2 = 0.0
        var b0 = 0.0; var b2 = 0.0; var a1 = 0.0; var a2 = 0.0
        for (i in 0 until n) {
            val t = i.toDouble() / RATE
            if (i % 32 == 0) { // band-pass sweeping from 1.4 kHz to 5.2 kHz
                val f = 1400.0 * (5200.0 / 1400.0).pow(min(1.0, t / 0.5)); val q = 0.9
                val w = 2 * PI * f / RATE; val alpha = sin(w) / (2 * q); val a0 = 1 + alpha
                b0 = alpha / a0; b2 = -alpha / a0; a1 = -2 * cos(w) / a0; a2 = (1 - alpha) / a0
            }
            val x = Math.random() * 2 - 1
            val y = b0 * x + b2 * x2 - a1 * y1 - a2 * y2
            x2 = x1; x1 = x; y2 = y1; y1 = y
            val env = when { t < 0.08 -> t / 0.08; t < 0.32 -> 1.0; else -> exp(-(t - 0.32) * 30) }
            out[i] = (y * env * 0.55 * 32767).coerceIn(-32767.0, 32767.0).toInt().toShort()
        }
        out
    }

    /** a soft "thap" when a sticker lands */
    private val slapPcm by lazy {
        val n = (RATE * 0.17).toInt(); val out = ShortArray(n)
        var ph = 0.0; var lp = 0.0
        for (i in 0 until n) {
            val t = i.toDouble() / RATE
            val f = 190.0 * (70.0 / 190.0).pow(min(1.0, t / 0.12))
            ph += 2 * PI * f / RATE
            var v = sin(ph) * 0.75 * exp(-t * 32)
            if (t < 0.05) { lp += (Math.random() * 2 - 1 - lp) * 0.3; v += lp * 0.25 * exp(-t * 90) }
            out[i] = (v * 32767).coerceIn(-32767.0, 32767.0).toInt().toShort()
        }
        out
    }

    fun peel() = play(peelPcm)
    fun slap() = play(slapPcm)
}

private fun calm(c: Context): Boolean =
    runCatching { Settings.Global.getFloat(c.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }.getOrDefault(false)

/** Everything on the side of the fold line {x·n = p} (less: the stuck side). */
private fun half(n: FloatArray, p: Float, less: Boolean): Path {
    val b = 5000f; val px = n[0] * p; val py = n[1] * p; val tx = -n[1]; val ty = n[0]; val q = if (less) -1f else 1f
    return Path().apply {
        moveTo(px + tx * b, py + ty * b); lineTo(px - tx * b, py - ty * b)
        lineTo(px - tx * b + q * n[0] * b, py - ty * b + q * n[1] * b); lineTo(px + tx * b + q * n[0] * b, py + ty * b + q * n[1] * b); close()
    }
}

private fun reflect(n: FloatArray, p: Float) = Matrix().apply {
    val a = 1 - 2 * n[0] * n[0]; val b = -2 * n[0] * n[1]; val d = 1 - 2 * n[1] * n[1]
    setValues(floatArrayOf(a, b, 2 * p * n[0], b, d, 2 * p * n[1], 0f, 0f, 1f))
}

/** The sticker's back (plain paper in its shape) and a soft shadow of it. */
private class Sheets(src: Bitmap) {
    val back: Bitmap = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888).also { b ->
        ACanvas(b).apply {
            drawBitmap(src, 0f, 0f, null)
            val p = Paint().apply {
                xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
                shader = LinearGradient(0f, 0f, src.width.toFloat(), src.height.toFloat(), 0xFFFFFFFF.toInt(), 0xFFD9D6D0.toInt(), Shader.TileMode.CLAMP)
            }
            drawRect(0f, 0f, src.width.toFloat(), src.height.toFloat(), p)
        }
    }
    // shrunk and stretched back up = cheap blur
    val shadow: Bitmap = run {
        val k = 12
        val small = Bitmap.createBitmap(max(1, src.width / k + 4), max(1, src.height / k + 4), Bitmap.Config.ARGB_8888)
        ACanvas(small).apply {
            val p = Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = android.graphics.PorterDuffColorFilter(0xFF000000.toInt(), PorterDuff.Mode.SRC_IN) }
            drawBitmap(src, null, RectF(2f, 2f, small.width - 2f, small.height - 2f), p)
        }
        small
    }
}

private val BURST = intArrayOf(0xFFFF5A36.toInt(), 0xFFFFD23F.toInt(), 0xFFFFFFFF.toInt(), 0xFF38BDB2.toInt())

/**
 * Peel (delete) or paste (add) of a sticker at a screen position.
 * Peel: a corner lifts and folds back over the sticker, then it lifts away.
 * Paste: arrives held up with a corner curled, lowers, smooths flat and presses down.
 */
@Composable
fun CurlFx(img: ImageBitmap, center: Offset, w: Float, h: Float, rot: Float, paste: Boolean, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val density = LocalDensity.current.density
    val k = remember { Animatable(0f) }
    val started = remember { Animatable(0f) }
    val src = remember(img) { img.asAndroidBitmap() }
    val sheets = remember(img) { Sheets(src) }
    val sx = remember { if (Math.random() < 0.5) -1f else 1f }
    val sy = remember { if (Math.random() < (if (paste) 0.5 else 0.35)) -1f else 1f }
    val L = hypot(w, h)
    val s = (L * 1.9f).roundToInt() + (120 * density).roundToInt()
    val view = androidx.compose.ui.platform.LocalView.current
    LaunchedEffect(Unit) {
        if (calm(ctx)) { view.buzz(if (paste) Buzz.Thud else Buzz.Lift); onDone(); return@LaunchedEffect }
        if (paste) delay(420) // let the view settle on the new sticker first
        started.snapTo(1f)
        if (!paste) { Sfx.peel(); view.buzz(Buzz.Lift) }
        launch {
            // felt at the same moment it's heard: the sticker pressing flat
            if (paste) { delay((1150 * 0.62).toLong()); Sfx.slap(); view.buzz(Buzz.Thud) }
        }
        k.animateTo(1f, tween(if (paste) 1150 else 950, easing = LinearEasing))
        onDone()
    }
    Box(
        Modifier
            .offset { IntOffset((center.x - s / 2f).roundToInt(), (center.y - s / 2f).roundToInt()) }
            .size(with(LocalDensity.current) { s.toDp() })
    ) {
        Canvas(Modifier.size(with(LocalDensity.current) { s.toDp() })) {
            if (started.value < 1f) return@Canvas
            val t = k.value
            val n = floatArrayOf(sx * w / L, sy * h / L)
            val rect = RectF(-w / 2, -h / 2, w / 2, h / 2)
            val bmpPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
            val shPaint = Paint(Paint.FILTER_BITMAP_FLAG)
            drawIntoCanvas { cc ->
                val c = cc.nativeCanvas
                if (paste) {
                    val out = { x: Float -> 1 - (1 - x).pow(3) }
                    val inOut = { x: Float -> if (x < 0.5f) 2 * x * x else 1 - (-2 * x + 2).pow(2) / 2 }
                    val lift = 1 - out(min(1f, t / 0.62f))
                    val fold = 0.5f * (1 - inOut(min(1f, t / 0.8f)))
                    val p = L / 2 - fold * L * 1.02f
                    val press = if (t > 0.8f) sin((t - 0.8f) / 0.2f * PI.toFloat()) else 0f
                    val alpha = (min(1f, t * 5) * 255).roundToInt()
                    // confetti when it touches down
                    if (t >= 0.62f) {
                        val b = (t - 0.62f) / 0.5f
                        if (b < 1f) for (i in 0 until 16) {
                            val a = i / 16f * 2 * PI.toFloat(); val r = (90 + (i * 37 % 80)) * density * (1 - (1 - b).pow(2))
                            val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = BURST[i % 4]; this.alpha = ((1 - b) * 255).roundToInt() }
                            c.drawCircle(size.width / 2 + cos(a) * r, size.height / 2 + sin(a) * r, 5 * density * (1 - 0.8f * b), dot)
                        }
                    }
                    c.save()
                    c.translate(size.width / 2, size.height / 2 - 46 * density * lift)
                    c.rotate(rot - 9 * sx * lift)
                    val sc = (1 + 0.14f * lift) * (1 - 0.035f * press); c.scale(sc, sc)
                    // the part already down, with a shadow that tightens as it lands
                    c.save(); c.clipPath(half(n, p, true))
                    shPaint.alpha = ((0.28f + 0.17f * lift) * alpha).roundToInt()
                    val off = (3 + 34 * lift) * density; val grow = (6 + 20 * lift) * density
                    c.drawBitmap(sheets.shadow, null, RectF(rect.left - grow, rect.top - grow + off, rect.right + grow, rect.bottom + grow + off), shPaint)
                    bmpPaint.alpha = alpha; c.drawBitmap(src, null, rect, bmpPaint)
                    c.restore()
                    // the curled corner, showing the paper back
                    if (fold > 0.002f) {
                        c.save(); c.concat(reflect(n, p)); c.clipPath(half(n, p, false))
                        shPaint.alpha = (0.3f * alpha).roundToInt()
                        val g = 10 * density
                        c.drawBitmap(sheets.shadow, null, RectF(rect.left - g, rect.top - g, rect.right + g, rect.bottom + g), shPaint)
                        c.drawBitmap(sheets.back, null, rect, bmpPaint)
                        c.restore()
                    }
                    c.restore()
                } else {
                    val ease = { x: Float -> if (x < 0.5f) 2 * x * x else 1 - (-2 * x + 2).pow(2) / 2 }
                    val e = ease(min(1f, t / 0.72f)); val p = L / 2 - e * L * 1.02f; val q = max(0f, (t - 0.72f) / 0.28f)
                    val alpha = ((1 - q) * 255).roundToInt()
                    c.save()
                    c.translate(size.width / 2, size.height / 2 - q * q * 90 * density)
                    c.rotate(rot + q * 25 * sx)
                    c.scale(1 - 0.15f * q, 1 - 0.15f * q)
                    // still stuck down
                    c.save(); c.clipPath(half(n, p, true)); bmpPaint.alpha = alpha; c.drawBitmap(src, null, rect, bmpPaint); c.restore()
                    // the lifted flap, folded back over the fold line
                    c.save(); c.concat(reflect(n, p)); c.clipPath(half(n, p, false))
                    shPaint.alpha = (0.38f * alpha).roundToInt()
                    val g = (14 + 10 * e) * density; val off = (6 + 6 * e) * density
                    c.drawBitmap(sheets.shadow, null, RectF(rect.left - g, rect.top - g + off, rect.right + g, rect.bottom + g + off), shPaint)
                    c.drawBitmap(sheets.back, null, rect, bmpPaint)
                    c.restore()
                    c.restore()
                }
            }
        }
    }
}
