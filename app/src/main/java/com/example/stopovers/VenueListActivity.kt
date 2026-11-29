package com.example.stopovers

import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import org.json.JSONObject

class VenueListActivity : AppCompatActivity() {
    override fun onSupportNavigateUp(): Boolean { finish(); return true }
    private val shown = mutableListOf<JSONObject>()
    private val countyKeys = mutableListOf("")
    private val countyLabels = mutableListOf("All counties")
    private lateinit var spinner: Spinner
    private lateinit var search: EditText
    private lateinit var status: TextView
    private lateinit var countyAdapter: ArrayAdapter<String>
    private lateinit var adapter: ArrayAdapter<JSONObject>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = "Search venues"
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        val d = resources.displayMetrics.density
        fun px(n: Int) = (n * d).toInt()

        countyAdapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, countyLabels)
        spinner = Spinner(this).apply {
            adapter = countyAdapter; setPadding(px(16), px(8), px(16), 0)
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) { applyFilter() }
                override fun onNothingSelected(p: AdapterView<*>?) {}
            }
        }
        search = EditText(this).apply {
            hint = "Search name, town, county, postcode"; setSingleLine(); setPadding(px(16), px(12), px(16), px(12))
            addTextChangedListener(object : TextWatcher {
                override fun afterTextChanged(s: Editable?) { applyFilter() }
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            })
        }
        status = TextView(this).apply { setPadding(px(16), px(4), px(16), px(8)) }

        adapter = object : ArrayAdapter<JSONObject>(this, 0, shown) {
            override fun getView(pos: Int, cv: View?, parent: ViewGroup): View {
                val v = getItem(pos)!!
                val row = (cv as? LinearLayout) ?: LinearLayout(context).apply {
                    setPadding(px(16), px(8), px(16), px(8)); gravity = Gravity.CENTER_VERTICAL
                    addView(ImageView(context).apply {
                        scaleType = ImageView.ScaleType.CENTER_CROP; setBackgroundColor(0xFFDDDDDD.toInt())
                    }, LinearLayout.LayoutParams(px(72), px(72)))
                    addView(TextView(context).apply { setPadding(px(16), 0, 0, 0) })
                }
                val iv = row.getChildAt(0) as ImageView
                val closed = if (v.optString("status") == "closed") "  [CLOSED]" else ""
                (row.getChildAt(1) as TextView).text =
                    "${v.optString("name")}$closed\n${v.optString("county")} · ${v.optString("type")} · ${v.optString("postcode")}"
                val t = v.optString("thumb")
                if (t.isNotEmpty()) Data.thumb(context, t, iv) else { iv.tag = null; iv.setImageDrawable(null) }
                return row
            }
        }
        val list = ListView(this).apply {
            adapter = this@VenueListActivity.adapter
            setOnItemClickListener { _, _, i, _ -> showDetails(shown[i]) }
        }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; fitsSystemWindows = true
            addView(spinner); addView(search); addView(status); addView(list)
        })
    }

    override fun onResume() { super.onResume(); rebuildCounties(); applyFilter() }

    private fun rebuildCounties() {
        val previous = countyKeys.getOrElse(spinner.selectedItemPosition) { "" }
        val counts = Data.all.filter { Data.passes(this, it) }.groupingBy { it.optString("county") }.eachCount()
            .filterKeys { it.isNotEmpty() }.toSortedMap(compareBy<String> { it.lowercase() })
        countyKeys.clear(); countyLabels.clear(); countyKeys.add(""); countyLabels.add("All counties")
        for ((k, n) in counts) { countyKeys.add(k); countyLabels.add("$k ($n)") }
        countyAdapter.notifyDataSetChanged()
        spinner.setSelection(countyKeys.indexOf(previous).coerceAtLeast(0))
    }

    private fun applyFilter() {
        val county = countyKeys.getOrElse(spinner.selectedItemPosition) { "" }
        val words = search.text.toString().trim().lowercase().split(" ").filter { it.isNotEmpty() }
        shown.clear()
        for (v in Data.all) {
            if (!Data.passes(this, v)) continue
            if (county.isNotEmpty() && v.optString("county") != county) continue
            val hay = listOf("name", "address", "county", "postcode", "type").joinToString(" ") { v.optString(it) }.lowercase()
            if (words.all { hay.contains(it) }) shown.add(v)
        }
        adapter.notifyDataSetChanged()
        status.text = "Showing ${shown.size} venues (filters set in Settings)"
    }

    private fun showDetails(v: JSONObject) {
        val fac = v.optJSONArray("facilities")?.let { a -> (0 until a.length()).joinToString(", ") { a.getString(it) } } ?: ""
        val msg = "${v.optString("address")}\n${v.optString("county")}\n${v.optString("postcode")}\n\n" +
            "Phone: ${v.optString("phone")}\nCost: ${v.optString("cost")}\nVans: ${v.optInt("vans")}\nFacilities: $fac\n\n" +
            "${v.optString("notes")}\n\nLast verified: ${v.optString("last_verified")}"
        AlertDialog.Builder(this).setTitle(v.optString("name")).setMessage(msg)
            .setPositiveButton("Navigate") { _, _ ->
                val ll = "${v.getDouble("lat")},${v.getDouble("lng")}"
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:$ll?q=$ll")))
            }
            .setNeutralButton("Call") { _, _ ->
                startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + v.optString("phone").replace(" ", ""))))
            }
            .setNegativeButton("Close", null).show()
    }
}
