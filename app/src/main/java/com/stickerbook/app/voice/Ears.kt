package com.stickerbook.app.voice

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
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
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import java.util.concurrent.LinkedBlockingQueue
import kotlin.concurrent.thread
import kotlin.math.sqrt

/** What a listener has understood so far: the finished pieces, and the one it is still working on. */
class Pieces {
    private val done = ArrayList<String>(); private var now = ""
    @Synchronized fun partial(s: String?) { if (s != null) now = s.trim() }
    @Synchronized fun piece(s: String?) { val t = s?.trim().orEmpty().ifEmpty { now }; if (t.isNotEmpty() && done.lastOrNull() != t) done += t; now = "" }
    @get:Synchronized val text get() = (done + now).filter { it.isNotEmpty() }.joinToString(" ")
}

/** [trouble]: why it stopped, if it didn't end by itself. */
data class Result(val text: String, val trouble: String, val ms: Long)

enum class State { CHECKING, READY, MISSING, COMING, NO }

const val RATE = 16_000

/** Where the sound comes from; tests have one without a microphone. */
interface Mic { val works: Boolean; /** hands the sound from now on to [o] instead */ fun feed(o: OutputStream?); fun stop() }

/** Records what is said into [file] and hands it on to whoever listens, who may be slow or gone. */
class Recorder(private val file: File, private val level: (Float) -> Unit, private val ended: () -> Unit) : Mic {
    private class Feed(o: OutputStream) {
        private val queue = LinkedBlockingQueue<ByteArray>()
        /** nobody listens any more: nothing may pile up */
        @Volatile private var gone = false
        init { thread { runCatching { o.use { while (true) { val b = queue.take(); if (b.isEmpty()) break; it.write(b) } } }; gone = true; queue.clear() } }
        fun give(b: ByteArray) { if (!gone) queue.put(b) }
        fun end() { queue.put(ByteArray(0)) }
    }
    @Volatile private var on = true
    @Volatile private var feed: Feed? = null
    @SuppressLint("MissingPermission")
    private val mic = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT), RATE))
    override val works = mic.state == AudioRecord.STATE_INITIALIZED
    private val take = thread(start = works) {
        runCatching {
            mic.startRecording(); val b = ByteArray(RATE / 5)
            file.outputStream().use { f ->
                f.write(Wav.head(0))
                while (on) {
                    val n = mic.read(b, 0, b.size); if (n <= 0) break
                    f.write(b, 0, n); feed?.give(b.copyOf(n)); level(Wav.loud(b, n))
                }
            }
        }
        feed?.end(); runCatching { mic.stop() }; mic.release(); Wav.close(file)
        if (on) ended()
    }
    override fun feed(o: OutputStream?) { feed?.end(); feed = o?.let(::Feed); if (!on) feed?.end() }
    override fun stop() { on = false; take.join(1500) }
}

/** The recording as a plain sound file, so that it can be played whatever happens to the app: 44 bytes that describe it, then the sound. */
object Wav {
    const val HEAD = 44
    fun head(bytes: Int): ByteArray = ByteBuffer.allocate(HEAD).order(ByteOrder.LITTLE_ENDIAN).put("RIFF".toByteArray()).putInt(36 + bytes).put("WAVEfmt ".toByteArray()).putInt(16).putShort(1).putShort(1).putInt(RATE).putInt(RATE * 2).putShort(2).putShort(16).put("data".toByteArray()).putInt(bytes).array()
    /** Writes the length into it; also for one the app never came to close. */
    fun close(f: File) { runCatching { if (f.length() > HEAD) RandomAccessFile(f, "rw").use { val n = (it.length() - HEAD).toInt(); it.seek(0); it.write(head(n)) } } }
    fun ms(f: File) = (f.length() - HEAD).coerceAtLeast(0) * 1000 / (RATE * 2)

    fun loud(b: ByteArray, n: Int): Float {
        var s = 0.0; var i = 0
        while (i + 1 < n) { val v = ((b[i + 1].toInt() shl 8) or (b[i].toInt() and 0xff)) / 32768.0; s += v * v; i += 2 }
        return if (n < 2) 0f else (sqrt(s / (n / 2)) * 8).toFloat().coerceIn(0f, 1f)
    }

    /** Where the talking ends: the listener makes up words for the quiet after it. */
    fun end(f: File): Long {
        val each = RATE / 5; val levels = ArrayList<Float>()
        f.inputStream().use { it.skip(HEAD.toLong()); val b = ByteArray(each); while (true) { val n = it.read(b); if (n <= 0) break; levels += loud(b, n) } }
        val top = levels.sortedDescending().let { it.getOrElse(it.size / 50) { 0f } }
        val last = levels.indexOfLast { it > top * .12f }
        return if (last < 0) f.length() else minOf(f.length(), HEAD + (last + 1L + 4) * each)
    }

    /** The sound made small. False if this phone can't; then the plain file stays. */
    fun pack(from: File, to: File): Boolean = runCatching {
        val type = MediaFormat.MIMETYPE_AUDIO_AAC
        val codec = MediaCodec.createEncoderByType(type); val out = MediaMuxer(to.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        try {
            codec.configure(MediaFormat.createAudioFormat(type, RATE, 1).apply { setInteger(MediaFormat.KEY_BIT_RATE, 32_000); setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC) }, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start(); val info = MediaCodec.BufferInfo(); var track = -1; var fed = 0L; var over = false; var idle = 0
            from.inputStream().use { s ->
                s.skip(HEAD.toLong())
                while (true) {
                    if (!over) { val i = codec.dequeueInputBuffer(10_000); if (i >= 0) {
                        val buf = codec.getInputBuffer(i)!!; val b = ByteArray(minOf(buf.capacity(), 4096)); val n = s.read(b); val at = fed * 1_000_000L / (RATE * 2)
                        if (n <= 0) { codec.queueInputBuffer(i, 0, 0, at, MediaCodec.BUFFER_FLAG_END_OF_STREAM); over = true } else { buf.put(b, 0, n); codec.queueInputBuffer(i, 0, n, at, 0); fed += n }
                    } }
                    val o = codec.dequeueOutputBuffer(info, 10_000)
                    if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) { track = out.addTrack(codec.outputFormat); out.start() }
                    else if (o >= 0) {
                        idle = 0
                        if (info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) out.writeSampleData(track, codec.getOutputBuffer(o)!!, info)
                        codec.releaseOutputBuffer(o, false); if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                    } else if (over && ++idle > 300) error("stuck")
                }
            }
            out.stop()
        } finally { runCatching { codec.stop() }; codec.release(); runCatching { out.release() } }
        check(to.length() > 0)
    }.onFailure { to.delete() }.isSuccess
}

/** Plays [file] into a pipe, twice as fast as it was said: a listener isn't made for a whole recording at once. [after]: some quiet behind it. */
private fun pour(file: File, after: Boolean): ParcelFileDescriptor {
    val (read, write) = ParcelFileDescriptor.createPipe()
    thread {
        runCatching {
            ParcelFileDescriptor.AutoCloseOutputStream(write).use { o ->
                val b = ByteArray(RATE / 5); var left = Wav.end(file) - Wav.HEAD
                file.inputStream().use { it.skip(Wav.HEAD.toLong()); while (left > 0) { val n = it.read(b, 0, minOf(b.size.toLong(), left).toInt()); if (n <= 0) break; o.write(b, 0, n); left -= n; Thread.sleep(50) } }
                if (after) { b.fill(0); repeat(12) { o.write(b); Thread.sleep(50) } }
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
        val t0 = System.currentTimeMillis(); val h = Pieces(); val end = CompletableDeferred<String>()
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
    suspend fun hear(c: Context, f: File, lang: String?, online: Boolean) = hear(c, pour(f, true), lang, online, limit(f))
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

    /** Listens to [sound] until it ends, at most [limit] ms. */
    suspend fun hear(sound: ParcelFileDescriptor, lang: String, limit: Long, so: (String) -> Unit = {}): Result {
        val t0 = System.currentTimeMillis(); val h = Pieces(); var why = ""
        try {
            val form = AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_IN_MONO).build()
            client(lang).use { r ->
                withTimeoutOrNull(limit) {
                    r.startRecognition(speechRecognizerRequest { audioSource = AudioSource.fromPfd(sound, AudioSource.Mode.STREAMING, form) }).collect {
                        when (it) {
                            is SpeechRecognizerResponse.PartialTextResponse -> { h.partial(it.text); so(h.text) }
                            is SpeechRecognizerResponse.FinalTextResponse -> { h.piece(it.text); so(h.text) }
                            is SpeechRecognizerResponse.ErrorResponse -> why = "stopped (${it.e.errorCode}) ${it.e.message.orEmpty().take(90)}"
                            else -> {}
                        }
                    }
                } ?: run { why = "no end" }
            }
        } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { why = e.toString().take(120) } finally { runCatching { sound.close() } }
        return Result(h.text, why, System.currentTimeMillis() - t0)
    }
    suspend fun hear(f: File, lang: String) = hear(pour(f, false), lang, PhoneEar.limit(f))
}
