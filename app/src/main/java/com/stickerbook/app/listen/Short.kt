package com.stickerbook.app.listen

import com.google.mlkit.genai.common.DownloadStatus
import com.google.mlkit.genai.prompt.Generation
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Makes a title, a summary and tasks of what was said, with Google's small language model on the phone itself. */
object Short {
    fun ask(words: String, today: LocalDate) = """
        Below is what a person said out loud, written down by a phone. It may mix Hindi and English and may hold mistakes.
        Today is ${today.format(DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.ENGLISH))}.
        Answer in simple English, in exactly this form and nothing else:
        TITLE: what it is about, at most six words
        SUMMARY: one or two short sentences, only with what was said
        TASK: one thing this person still has to do | the day and time, only if it was said
        Write one TASK line for each thing to do, and none if there is nothing to do. Never make anything up.

        WORDS:
    """.trimIndent() + "\n" + words

    suspend fun state(): State = try { Generation.getClient().let { m -> try { withTimeoutOrNull(8000) { NewEar.of(m.checkStatus()) } ?: State.NO } finally { m.close() } } } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { State.NO }

    suspend fun fetch(part: (Long) -> Unit): Boolean = try {
        val m = Generation.getClient(); var ok = false
        try { withTimeoutOrNull(1_800_000) { m.download().collect { when (it) { is DownloadStatus.DownloadProgress -> part(it.totalBytesDownloaded); is DownloadStatus.DownloadCompleted -> ok = true; else -> {} } } } } finally { m.close() }
        ok
    } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { false }

    suspend fun make(words: String): Result {
        val t0 = System.currentTimeMillis()
        return try {
            val m = Generation.getClient()
            try { val a = withTimeoutOrNull(90_000) { m.generateContent(ask(words, LocalDate.now())).candidates.firstOrNull()?.text }; Result(a.orEmpty().trim(), if (a == null) "no answer" else "", System.currentTimeMillis() - t0) } finally { m.close() }
        } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { Result("", e.toString().take(160), System.currentTimeMillis() - t0) }
    }
}
