package com.example.stopovers

import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.Spinner
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import org.json.JSONObject
import java.io.File
import java.net.URL

const val DATA_URL = "https://mustava26.github.io/stopovers/venues.json"

class MainActivity : AppCompatActivity() {

    private val all = mutableListOf<JSONObject>()
    private val venues = mutableListOf<JSONObject>()
    private val names = mutableListOf<String>()
    private lateinit var adapter: ArrayAdapter<String>
    private lateinit var status: TextView
    private lateinit var search: EditText
    private lateinit var spinner: Spinner
    private val countyKeys = mutableListOf("")          // "" = all counties
    private val countyLabels = mutableListOf("All counties")
    private lateinit var countyAdapter: ArrayAdapter<String>
    private var dataVersion = 0
    private val cache by lazy { File(filesDir, "venues.json") }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        countyAdapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, countyLabels)
        spinner = Spinner(this).apply {
            adapter = countyAdapter
            setPadding(32, 16, 32, 0)
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) { applyFilter() }
                override fun onNothingSelected(p: AdapterView<*>?) {}
            }
        }
        search = EditText(this).apply {
            hint = "Search name, town, county, postcode"
            setSingleLine()
            setPadding(32, 24, 32, 24)
            addTextChangedListener(object : TextWatcher {
                override fun afterTextChanged(s: Editable?) { applyFilter() }
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            })
        }
        status = TextView(this).apply { setPadding(32, 8, 32, 16); text = "Loading..." }
        adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, names)
        val list = ListView(this).apply {
            adapter = this@MainActivity.adapter
            setOnItemClickListener { _, _, i, _ -> showDetails(venues[i]) }
        }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            fitsSystemWindows = true
            addView(spinner)
            addView(search)
            addView(status)
            addView(list)
        })

        if (cache.exists()) show(cache.readText())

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

            @Suppress("DEPRECATION")
            val myVersion = packageManager.getPackageInfo(packageName, 0).versionCode.toLong()
            if (root.optLong("min_app_version", 1) > myVersion) {
                AlertDialog.Builder(this).setTitle("Update required")
                    .setMessage("Please update the app to continue.")
                    .setCancelable(false).show()
                return false
            }

            val arr = root.getJSONArray("venues")
            all.clear()
            for (i in 0 until arr.length()) all.add(arr.getJSONObject(i))
            // Sort by county, then name, whatever order the file is in
            all.sortWith(compareBy<JSONObject>(
                { it.optString("county").lowercase() },
                { it.optString("name").lowercase() }
            ))
            dataVersion = root.getInt("data_version")

            // Rebuild the county dropdown, keeping the current choice if it still exists
            val previous = selectedCounty()
            val counts = all.groupingBy { it.optString("county") }.eachCount()
                .filterKeys { it.isNotEmpty() }.toSortedMap(compareBy<String> { it.lowercase() })
            countyKeys.clear(); countyLabels.clear()
            countyKeys.add(""); countyLabels.add("All counties")
            for ((k, n) in counts) { countyKeys.add(k); countyLabels.add("$k ($n)") }
            countyAdapter.notifyDataSetChanged()
            spinner.setSelection(countyKeys.indexOf(previous).coerceAtLeast(0))
            applyFilter()
            true
        } catch (e: Exception) {
            false
        }
    }

    private fun selectedCounty(): String =
        countyKeys.getOrElse(spinner.selectedItemPosition) { "" }

    private fun applyFilter() {
        val county = selectedCounty()
        val words = search.text.toString().trim().lowercase().split(" ").filter { it.isNotEmpty() }
        venues.clear(); names.clear()
        for (v in all) {
            if (county.isNotEmpty() && v.optString("county") != county) continue
            val hay = listOf("name", "address", "county", "postcode", "type")
                .joinToString(" ") { v.optString(it) }.lowercase()
            if (words.all { hay.contains(it) }) {
                venues.add(v)
                val closed = if (v.optString("status") == "closed") "  [CLOSED]" else ""
                names.add("${v.optString("name")}$closed\n${v.optString("county")} · ${v.optString("type")} · ${v.optString("postcode")}")
            }
        }
        adapter.notifyDataSetChanged()
        status.text = "Data version $dataVersion · showing ${venues.size} of ${all.size}"
    }

    private fun showDetails(v: JSONObject) {
        val facilities = v.getJSONArray("facilities").let { a -> (0 until a.length()).joinToString(", ") { a.getString(it) } }
        val msg = "${v.getString("address")}\n${v.optString("county")}\n${v.getString("postcode")}\n\n" +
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
