package com.example.stopovers

import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class StaysActivity : AppCompatActivity() {
    private val stays = mutableListOf<JSONObject>()
    private val rows = mutableListOf<String>()
    private lateinit var adapter: ArrayAdapter<String>
    private lateinit var empty: TextView

    override fun onSupportNavigateUp(): Boolean { finish(); return true }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = "My stays"
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        val pad = (16 * resources.displayMetrics.density).toInt()
        adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, rows)
        empty = TextView(this).apply { setPadding(pad, pad, pad, pad); text = "No stays yet. Tap Add stay." }
        val list = ListView(this).apply {
            adapter = this@StaysActivity.adapter
            setOnItemClickListener { _, _, i, _ -> details(stays[i]) }
        }
        val bar = LinearLayout(this).apply {
            addView(Button(context).apply { text = "Add stay"; setOnClickListener { startActivity(Intent(this@StaysActivity, AddStayActivity::class.java)) } },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(Button(context).apply { text = "Export backup"; setOnClickListener { export() } },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; fitsSystemWindows = true
            addView(bar); addView(empty); addView(list)
        })
    }

    override fun onResume() {
        super.onResume()
        stays.clear(); stays.addAll(Stays.all(this)); rows.clear()
        for (s in stays) {
            val tag = if (s.optString("share") == "candidate") "  [CANDIDATE]" else ""
            rows.add("${s.optString("name")}$tag\n${s.optString("arrival")} · ${s.optInt("nights", 1)} night(s) · ${s.optString("kind")}")
        }
        adapter.notifyDataSetChanged()
        empty.text = if (stays.isEmpty()) "No stays yet. Tap Add stay." else "${stays.size} stays (saved on this phone)"
    }

    private fun details(s: JSONObject) {
        val msg = "${s.optString("address")}\n\nCost: ${s.optString("cost")}\nWebsite: ${s.optString("website")}\n" +
            "Photos: ${s.optJSONArray("photos")?.length() ?: 0}\nVisibility: ${s.optString("share")}\n\n${s.optString("notes")}"
        val b = AlertDialog.Builder(this).setTitle(s.optString("name")).setMessage(msg)
            .setNegativeButton("Close", null)
            .setNeutralButton("Delete") { _, _ ->
                AlertDialog.Builder(this).setMessage("Delete this stay and its photos? This cannot be undone.")
                    .setPositiveButton("Delete") { _, _ -> Stays.delete(this, s.optString("id")); onResume() }
                    .setNegativeButton("Cancel", null).show()
            }
        if (!s.isNull("lat") && !s.isNull("lng")) b.setPositiveButton("Navigate") { _, _ ->
            val ll = "${s.getDouble("lat")},${s.getDouble("lng")}"
            try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:$ll?q=$ll"))) } catch (e: Exception) {}
        }
        b.show()
    }

    private fun export() {
        if (stays.isEmpty()) { Toast.makeText(this, "Nothing to export yet", Toast.LENGTH_SHORT).show(); return }
        val dir = File(cacheDir, "exports").apply { mkdirs() }
        val zip = File(dir, "stays-" + SimpleDateFormat("yyyyMMdd", Locale.US).format(Date()) + ".zip")
        val root = Stays.root(this)
        ZipOutputStream(zip.outputStream()).use { z ->
            root.walkTopDown().filter { it.isFile }.forEach { f ->
                z.putNextEntry(ZipEntry(f.relativeTo(root).path)); f.inputStream().use { it.copyTo(z) }; z.closeEntry()
            }
        }
        val uri = FileProvider.getUriForFile(this, "$packageName.files", zip)
        startActivity(Intent.createChooser(
            Intent(Intent.ACTION_SEND).setType("application/zip").putExtra(Intent.EXTRA_STREAM, uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Save or send your stays backup"))
    }
}
