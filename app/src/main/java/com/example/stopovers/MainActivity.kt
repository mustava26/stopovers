package com.example.stopovers   // <-- keep the package line Android Studio gave YOUR file

import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import org.json.JSONObject
import java.io.File
import java.net.URL

// CHANGE YOURNAME to your GitHub username
const val DATA_URL = "https://mustava26.github.io/stopovers/venues.json"

class MainActivity : AppCompatActivity() {

    private val venues = mutableListOf<JSONObject>()
    private val names = mutableListOf<String>()
    private lateinit var adapter: ArrayAdapter<String>
    private lateinit var status: TextView
    private val cache by lazy { File(filesDir, "venues.json") }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        status = TextView(this).apply { setPadding(32, 24, 32, 24); text = "Loading..." }
        adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, names)
        val list = ListView(this).apply {
            adapter = this@MainActivity.adapter
            setOnItemClickListener { _, _, i, _ -> showDetails(venues[i]) }
        }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            fitsSystemWindows = true
            addView(status)
            addView(list)
        })

        // 1. Show the saved copy straight away (works offline)
        if (cache.exists()) show(cache.readText())

        // 2. Then try to fetch the latest edition from the website
        Thread {
            try {
                val text = URL(DATA_URL).readText()
                runOnUiThread { if (show(text)) cache.writeText(text) }
            } catch (e: Exception) {
                runOnUiThread { status.text = status.text.toString() + "  (offline)" }
            }
        }.start()
    }

    private fun show(text: String): Boolean {
        return try {
            val root = JSONObject(text)

            // Forced-update check
            @Suppress("DEPRECATION")
            val myVersion = packageManager.getPackageInfo(packageName, 0).versionCode.toLong()
            if (root.optLong("min_app_version", 1) > myVersion) {
                AlertDialog.Builder(this).setTitle("Update required")
                    .setMessage("Please update the app to continue.")
                    .setCancelable(false).show()
                return false
            }

            val arr = root.getJSONArray("venues")
            venues.clear(); names.clear()
            for (i in 0 until arr.length()) {
                val v = arr.getJSONObject(i)
                venues.add(v)
                val closed = if (v.getString("status") == "closed") "  [CLOSED]" else ""
                names.add("${v.getString("name")}$closed\n${v.getString("type")} · ${v.getString("postcode")}")
            }
            adapter.notifyDataSetChanged()
            status.text = "Data version ${root.getInt("data_version")} · ${venues.size} venues"
            true
        } catch (e: Exception) {
            false
        }
    }

    private fun showDetails(v: JSONObject) {
        val facilities = v.getJSONArray("facilities").let { a -> (0 until a.length()).joinToString(", ") { a.getString(it) } }
        val msg = "${v.getString("address")}\n${v.getString("postcode")}\n\n" +
            "Phone: ${v.getString("phone")}\nCost: ${v.getString("cost")}\n" +
            "Vans: ${v.getInt("vans")}\nFacilities: $facilities\n\n" +
            "${v.getString("notes")}\n\nLast verified: ${v.getString("last_verified")}"
        AlertDialog.Builder(this)
            .setTitle(v.getString("name"))
            .setMessage(msg)
            .setPositiveButton("Navigate") { _, _ ->
                val geo = "geo:${v.getDouble("lat")},${v.getDouble("lng")}?q=${v.getDouble("lat")},${v.getDouble("lng")}"
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(geo)))
            }
            .setNeutralButton("Call") { _, _ ->
                startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + v.getString("phone").replace(" ", ""))))
            }
            .setNegativeButton("Close", null)
            .show()
    }
}
