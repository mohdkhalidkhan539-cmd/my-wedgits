package com.stickerbook.app.voice

import com.google.mlkit.genai.common.DownloadStatus
import com.google.mlkit.genai.prompt.Generation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDateTime

/** Google's small language model on the phone itself. Android lets it work only for the app that is on the screen. */
object Model {
    suspend fun state(): State = try { val m = Generation.getClient(); try { withTimeoutOrNull(8000) { NewEar.of(m.checkStatus()) } ?: State.NO } finally { m.close() } } catch (e: CancellationException) { throw e } catch (e: Exception) { State.NO }

    suspend fun fetch(): Boolean = try {
        val m = Generation.getClient(); var ok = false
        try { withTimeoutOrNull(1_800_000) { m.download().collect { if (it is DownloadStatus.DownloadCompleted) ok = true } } } finally { m.close() }
        ok
    } catch (e: CancellationException) { throw e } catch (e: Exception) { false }

    suspend fun make(words: String, at: LocalDateTime): Result {
        val t0 = System.currentTimeMillis(); fun ms() = System.currentTimeMillis() - t0
        return try {
            val m = Generation.getClient()
            try { val a = withTimeoutOrNull(90_000) { m.generateContent(Sum.ask(words, at)).candidates.firstOrNull()?.text }; Result(a.orEmpty().trim(), if (a == null) "no answer" else "", ms()) } finally { m.close() }
        } catch (e: CancellationException) { throw e } catch (e: Exception) { Result("", e.toString().take(160), ms()) }
    }
}
