package com.stickerbook.app.work

import android.content.Context
import com.stickerbook.app.data.SafeFile
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** The worked time, shared by the widget and the Work app, kept in one small file. */
object WorkStore {
    private val lock = Any()
    private fun file(c: Context) = File(c.filesDir, "work.json")

    fun load(c: Context): Work = synchronized(lock) { SafeFile.read(file(c), ::parse) ?: Work() }

    /** Changes what is on the phone right now (the widget may have started or stopped since the app last looked). */
    fun update(c: Context, change: (Work) -> Work): Work = synchronized(lock) { change(load(c)).also { write(c, it) } }

    /** Throws if the text is damaged. */
    private fun parse(text: String): Work {
        val o = JSONObject(text); val a = o.getJSONArray("sittings")
        return Work(List(a.length()) { a.getJSONObject(it).let { s -> Sitting(s.getString("id"), s.getLong("start"), if (s.has("end")) s.getLong("end") else null) } },
            o.getInt("goal"), if (o.has("asked")) o.getString("asked") else null)
    }

    private fun write(c: Context, w: Work) {
        val a = JSONArray(); w.sittings.forEach { a.put(JSONObject().put("id", it.id).put("start", it.start).putOpt("end", it.end)) }
        SafeFile.write(file(c), JSONObject().put("sittings", a).put("goal", w.goal).putOpt("asked", w.asked).toString())
    }
}
