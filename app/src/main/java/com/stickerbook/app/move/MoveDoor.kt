package com.stickerbook.app.move

import android.content.ContentProvider
import android.content.ContentValues
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import kotlin.concurrent.thread

/** Hands everything the owner saved to One Collection, the app that grows out of this one. For that app alone, signed with the same key. It only reads. */
class MoveDoor : ContentProvider() {
    override fun onCreate() = true

    private fun ask() {
        val c = context ?: throw SecurityException("Closed")
        if (callingPackage != Crate.TO || c.packageManager.checkSignatures(c.packageName, Crate.TO) != PackageManager.SIGNATURE_MATCH) throw SecurityException("Only for One Collection")
    }

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? { ask(); return if (method == "size") Bundle().apply { putLong("bytes", Crate.size(context!!)) } else null }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor? {
        ask()
        if (mode != "r") throw SecurityException("Only to read")
        val c = context!!.applicationContext; val (read, write) = ParcelFileDescriptor.createReliablePipe()
        thread(name = "moving") {
            try { ParcelFileDescriptor.AutoCloseOutputStream(write).use { Crate.pack(c, it) } } catch (e: Exception) { runCatching { write.closeWithError("$e") } } // the other app went away
        }
        return read
    }

    override fun query(uri: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?) = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, v: ContentValues?): Uri? = null
    override fun delete(uri: Uri, s: String?, a: Array<out String>?) = 0
    override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<out String>?) = 0
}
