package com.stickerbook.app.listen

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.speech.ModelDownloadListener
import android.speech.RecognitionListener
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.google.mlkit.genai.common.DownloadStatus
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.common.audio.AudioSource
import com.google.mlkit.genai.speechrecognition.SpeechRecognition
import com.google.mlkit.genai.speechrecognition.SpeechRecognizerOptions
import com.google.mlkit.genai.speechrecognition.SpeechRecognizerResponse
import com.google.mlkit.genai.speechrecognition.speechRecognizerOptions
import com.google.mlkit.genai.speechrecognition.speechRecognizerRequest
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.OutputStream
import java.util.Locale
import java.util.concurrent.LinkedBlockingQueue
import kotlin.concurrent.thread
import kotlin.math.sqrt

/** What a listener has understood so far: the finished pieces, and the one it is still working on. */
class Heard {
    private val done = ArrayList<String>(); private var now = ""
    @Synchronized fun partial(s: String?) { if (s != null) now = s.trim() }
    @Synchronized fun piece(s: String?) { val t = s?.trim().orEmpty().ifEmpty { now }; if (t.isNotEmpty() && done.lastOrNull() != t) done += t; now = "" }
    @get:Synchronized val text get() = (done + now).filter { it.isNotEmpty() }.joinToString(" ")
}

/** [trouble]: why it stopped, if it didn't end by itself. */
data class Result(val text: String, val trouble: String, val ms: Long)

enum class State { CHECKING, READY, MISSING, COMING, NO }

const val RATE = 16_000

/** Records what is said into [file] (16 kHz, one channel) and hands every bit on to [also], which may be slow or gone. */
class Recorder(private val file: File, also: OutputStream?, private val level: (Float) -> Unit) {
    @Volatile private var on = true
    private val queue = LinkedBlockingQueue<ByteArray>(); private val end = ByteArray(0)
    @SuppressLint("MissingPermission")
    private val mic = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT), RATE))
    val works = mic.state == AudioRecord.STATE_INITIALIZED
    private val pass = also?.let { o -> thread { runCatching { o.use { while (true) { val b = queue.take(); if (b === end) break; it.write(b) } } } } }
    private val take = thread(start = works) {
        runCatching {
            mic.startRecording(); val b = ByteArray(RATE / 5)
            file.outputStream().use { f ->
                while (on) {
                    val n = mic.read(b, 0, b.size); if (n <= 0) break
                    f.write(b, 0, n); if (pass != null) queue.put(b.copyOf(n)); level(loud(b, n))
                }
            }
        }
        queue.put(end); runCatching { mic.stop() }; mic.release()
    }
    fun stop() { on = false; take.join(1500) }

    companion object {
        fun loud(b: ByteArray, n: Int): Float {
            var s = 0.0; var i = 0
            while (i + 1 < n) { val v = ((b[i + 1].toInt() shl 8) or (b[i].toInt() and 0xff)) / 32768.0; s += v * v; i += 2 }
            return if (n < 2) 0f else (sqrt(s / (n / 2)) * 8).toFloat().coerceIn(0f, 1f)
        }
    }
}

/** Plays [file] into a pipe, twice as fast as it was said: a listener isn't made for a whole recording at once. */
private fun pour(file: File): ParcelFileDescriptor {
    val (read, write) = ParcelFileDescriptor.createPipe()
    thread {
        runCatching {
            ParcelFileDescriptor.AutoCloseOutputStream(write).use { o ->
                val b = ByteArray(RATE / 5)
                file.inputStream().use { while (true) { val n = it.read(b); if (n <= 0) break; o.write(b, 0, n); Thread.sleep(50) } }
                b.fill(0); repeat(12) { o.write(b); Thread.sleep(50) }
            }
        }
    }
    return read
}

/** The speech part built into Android. [lang] null: English and Hindi mixed. [online]: Google's, over the internet. */
object PhoneEar {
    private fun intent(lang: String?) = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang ?: "en-IN"); putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        putExtra(RecognizerIntent.EXTRA_ENABLE_FORMATTING, RecognizerIntent.FORMATTING_OPTIMIZE_QUALITY)
        if (lang == null) {
            val both = arrayListOf("en-IN", "hi-IN")
            putExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_DETECTION, true); putStringArrayListExtra(RecognizerIntent.EXTRA_LANGUAGE_DETECTION_ALLOWED_LANGUAGES, both)
            putExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_SWITCH, RecognizerIntent.LANGUAGE_SWITCH_BALANCED); putStringArrayListExtra(RecognizerIntent.EXTRA_LANGUAGE_SWITCH_ALLOWED_LANGUAGES, both)
        }
    }

    suspend fun state(c: Context, lang: String): State = withContext(Dispatchers.Main) {
        if (!SpeechRecognizer.isOnDeviceRecognitionAvailable(c)) return@withContext State.NO
        val got = CompletableDeferred<State>(); val r = SpeechRecognizer.createOnDeviceSpeechRecognizer(c)
        try {
            r.checkRecognitionSupport(intent(lang), c.mainExecutor, object : RecognitionSupportCallback {
                override fun onSupportResult(s: RecognitionSupport) { got.complete(when (lang) { in s.installedOnDeviceLanguages -> State.READY; in s.pendingOnDeviceLanguages -> State.COMING; in s.supportedOnDeviceLanguages -> State.MISSING; else -> State.NO }) }
                override fun onError(error: Int) { got.complete(State.NO) }
            })
            withTimeoutOrNull(8000) { got.await() } ?: State.NO
        } finally { r.destroy() }
    }

    suspend fun fetch(c: Context, lang: String, part: (Int) -> Unit): Boolean = withContext(Dispatchers.Main) {
        val got = CompletableDeferred<Boolean>(); val r = SpeechRecognizer.createOnDeviceSpeechRecognizer(c)
        try {
            r.triggerModelDownload(intent(lang), c.mainExecutor, object : ModelDownloadListener {
                override fun onProgress(completedPercent: Int) = part(completedPercent)
                override fun onSuccess() { got.complete(true) }
                override fun onScheduled() { got.complete(false) }
                override fun onError(error: Int) { got.complete(false) }
            })
            withTimeoutOrNull(600_000) { got.await() } == true
        } finally { r.destroy() }
    }

    fun why(e: Int) = when (e) {
        SpeechRecognizer.ERROR_NO_MATCH -> "understood nothing"; SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "heard no speech"; SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED -> "doesn't know this language"
        SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> "language not downloaded"; SpeechRecognizer.ERROR_AUDIO -> "couldn't use the recording"; SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "not allowed"
        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "no internet"; SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "busy"; SpeechRecognizer.ERROR_TOO_MANY_REQUESTS -> "asked too often"; else -> "stopped"
    } + " ($e)"

    /** Listens to [sound] until it ends, at most [limit] ms. */
    suspend fun hear(c: Context, sound: ParcelFileDescriptor, lang: String?, online: Boolean, limit: Long, so: (String) -> Unit = {}): Result = withContext(Dispatchers.Main) {
        val t0 = System.currentTimeMillis(); val h = Heard(); val end = CompletableDeferred<String>()
        fun Bundle?.words() = this?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
        val r = if (online) SpeechRecognizer.createSpeechRecognizer(c) else SpeechRecognizer.createOnDeviceSpeechRecognizer(c)
        try {
            r.setRecognitionListener(object : RecognitionListener {
                override fun onPartialResults(b: Bundle?) { h.partial(b.words()); so(h.text) }
                override fun onSegmentResults(b: Bundle) { h.piece(b.words()); so(h.text) }
                override fun onEndOfSegmentedSession() { end.complete("") }
                override fun onResults(b: Bundle?) { h.piece(b.words()); so(h.text); end.complete("") }
                override fun onError(error: Int) { end.complete(why(error)) }
                override fun onReadyForSpeech(b: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(v: Float) {}
                override fun onBufferReceived(b: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onEvent(t: Int, b: Bundle?) {}
            })
            r.startListening(intent(lang).apply {
                putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, sound); putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
                putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, RATE); putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1)
                putExtra(RecognizerIntent.EXTRA_SEGMENTED_SESSION, RecognizerIntent.EXTRA_AUDIO_SOURCE)
            })
            val why = withTimeoutOrNull(limit) { end.await() } ?: "no end after ${limit / 1000} s"
            Result(h.text, why, System.currentTimeMillis() - t0)
        } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { Result(h.text, e.toString().take(120), System.currentTimeMillis() - t0) } finally { r.destroy(); runCatching { sound.close() } }
    }
    suspend fun hear(c: Context, f: File, lang: String?, online: Boolean) = hear(c, pour(f), lang, online, limit(f))
    fun limit(f: File) = f.length() * 1000 / (RATE * 2) + 30_000
}

/** Google's newer listener, which some phones have. */
object NewEar {
    private fun client(lang: String) = SpeechRecognition.getClient(speechRecognizerOptions { locale = Locale.forLanguageTag(lang); preferredMode = SpeechRecognizerOptions.Mode.MODE_ADVANCED })
    fun of(status: Int) = when (status) { FeatureStatus.AVAILABLE -> State.READY; FeatureStatus.DOWNLOADABLE -> State.MISSING; FeatureStatus.DOWNLOADING -> State.COMING; else -> State.NO }
    suspend fun state(lang: String): State = try { client(lang).use { r -> withTimeoutOrNull(8000) { of(r.checkStatus()) } ?: State.NO } } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { State.NO }

    suspend fun fetch(lang: String, part: (Long) -> Unit): Boolean = try {
        client(lang).use { r -> var ok = false; withTimeoutOrNull(900_000) { r.download().collect { when (it) { is DownloadStatus.DownloadProgress -> part(it.totalBytesDownloaded); is DownloadStatus.DownloadCompleted -> ok = true; else -> {} } } }; ok }
    } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { false }

    suspend fun hear(f: File, lang: String): Result {
        val t0 = System.currentTimeMillis(); val h = Heard(); var why = ""; val sound = pour(f)
        try {
            val form = AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_IN_MONO).build()
            client(lang).use { r ->
                withTimeoutOrNull(PhoneEar.limit(f)) {
                    r.startRecognition(speechRecognizerRequest { audioSource = AudioSource.fromPfd(sound, AudioSource.Mode.STREAMING, form) }).collect {
                        when (it) { is SpeechRecognizerResponse.PartialTextResponse -> h.partial(it.text); is SpeechRecognizerResponse.FinalTextResponse -> h.piece(it.text); is SpeechRecognizerResponse.ErrorResponse -> why = "stopped (${it.e.errorCode}) ${it.e.message.orEmpty().take(90)}"; else -> {} }
                    }
                } ?: run { why = "no end" }
            }
        } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { why = e.toString().take(120) } finally { runCatching { sound.close() } }
        return Result(h.text, why, System.currentTimeMillis() - t0)
    }
}
