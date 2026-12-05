package com.example.stopovers

import android.content.Context
import org.json.JSONObject
import java.io.File

/** Your private stays: one folder per stay (stay.json + photos), kept on the phone. */
object Stays {
    fun root(c: Context) = File(c.filesDir, "stays").apply { mkdirs() }

    fun all(c: Context): List<JSONObject> = (root(c).listFiles() ?: emptyArray())
        .map { File(it, "stay.json") }.filter { it.exists() }
        .mapNotNull { try { JSONObject(it.readText()) } catch (e: Exception) { null } }
        .sortedByDescending { it.optString("arrival") + it.optString("id") }

    fun delete(c: Context, id: String) { File(root(c), id).deleteRecursively() }
}
