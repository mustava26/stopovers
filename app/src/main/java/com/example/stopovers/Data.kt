package com.example.stopovers

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.widget.ImageView
import org.json.JSONObject
import java.io.File
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

object Data {
    const val BASE = "https://mustava26.github.io/stopovers/"
    val all = mutableListOf<JSONObject>()
    var version = 0
    var updateRequired = false
    private val mem = ConcurrentHashMap<String, Bitmap>()

    @Suppress("DEPRECATION")
    fun appCode(c: Context) = c.packageManager.getPackageInfo(c.packageName, 0).versionCode.toLong()
    fun appName(c: Context) = c.packageManager.getPackageInfo(c.packageName, 0).versionName ?: ""

    fun parse(c: Context, text: String): Boolean = try {
        val root = JSONObject(text)
        updateRequired = root.optLong("min_app_version", 1) > appCode(c)
        if (updateRequired) false else {
            val arr = root.getJSONArray("venues")
            val list = (0 until arr.length()).map { arr.getJSONObject(it) }.sortedWith(
                compareBy<JSONObject>({ it.optString("county").lowercase() }, { it.optString("name").lowercase() }))
            all.clear(); all.addAll(list)
            version = root.getInt("data_version")
            true
        }
    } catch (e: Exception) { false }

    /** Loads the saved copy if nothing is in memory yet (used by screens opened directly). */
    fun ensure(c: Context) {
        val f = File(c.filesDir, "venues.json")
        if (all.isEmpty() && f.exists()) parse(c, f.readText())
    }

    /** Shows the saved copy at once, then fetches the latest. done(true) = fetched online. */
    fun refresh(c: Context, done: (Boolean) -> Unit) {
        val cache = File(c.filesDir, "venues.json")
        if (all.isEmpty() && cache.exists()) parse(c, cache.readText())
        Thread {
            var text: String? = null
            try { text = URL(BASE + "venues.json").readText() } catch (e: Exception) {}
            Handler(Looper.getMainLooper()).post {
                if (text != null && parse(c, text)) cache.writeText(text)
                done(text != null)
            }
        }.start()
    }

    fun prefs(c: Context) = c.getSharedPreferences("filters", 0)

    /** Applies the Settings-page filters. */
    fun passes(c: Context, v: JSONObject): Boolean {
        val p = prefs(c)
        if (p.getBoolean("hideClosed", true) && v.optString("status") == "closed") return false
        val type = p.getString("type", "") ?: ""
        if (type.isNotEmpty() && v.optString("type") != type) return false
        val fac = v.optJSONArray("facilities")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList()
        for (f in listOf("water", "electric", "toilets")) if (p.getBoolean("need_$f", false) && f !in fac) return false
        return true
    }

    /** Loads a thumbnail (cached in memory and on disk, so it works offline once seen). */
    fun thumb(c: Context, name: String, iv: ImageView) {
        iv.tag = name; iv.setImageDrawable(null)
        mem[name]?.let { iv.setImageBitmap(it); return }
        Thread {
            val f = File(c.cacheDir, name.replace('/', '_'))
            try {
                if (!f.exists()) URL(BASE + name).openStream().use { i -> f.outputStream().use { o -> i.copyTo(o) } }
                val bmp = BitmapFactory.decodeFile(f.path) ?: run { f.delete(); return@Thread }
                mem[name] = bmp
                iv.post { if (iv.tag == name) iv.setImageBitmap(bmp) }
            } catch (e: Exception) { f.delete() }
        }.start()
    }
}
