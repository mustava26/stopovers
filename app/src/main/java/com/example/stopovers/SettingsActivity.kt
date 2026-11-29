package com.example.stopovers

import android.os.Bundle
import android.view.View
import android.widget.*
import androidx.appcompat.app.AppCompatActivity

class SettingsActivity : AppCompatActivity() {
    override fun onSupportNavigateUp(): Boolean { finish(); return true }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = "Settings"
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        val p = Data.prefs(this)
        val pad = (16 * resources.displayMetrics.density).toInt()

        val types = listOf("") + Data.all.map { it.optString("type") }.filter { it.isNotEmpty() }.distinct().sorted()
        val labels = types.map { if (it.isEmpty()) "Any type" else it.replaceFirstChar { c -> c.uppercase() } }
        val spin = Spinner(this).apply {
            adapter = ArrayAdapter(this@SettingsActivity, android.R.layout.simple_spinner_dropdown_item, labels)
            setSelection(types.indexOf(p.getString("type", "")).coerceAtLeast(0))
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(a: AdapterView<*>?, v: View?, i: Int, id: Long) { p.edit().putString("type", types[i]).apply() }
                override fun onNothingSelected(a: AdapterView<*>?) {}
            }
        }
        fun heading(t: String) = TextView(this).apply { text = t; textSize = 16f; setPadding(0, pad, 0, 0) }
        fun check(label: String, key: String, def: Boolean) = CheckBox(this).apply {
            text = label; isChecked = p.getBoolean(key, def)
            setOnCheckedChangeListener { _, c -> p.edit().putBoolean(key, c).apply() }
        }
        setContentView(ScrollView(this).apply {
            fitsSystemWindows = true
            addView(LinearLayout(this@SettingsActivity).apply {
                orientation = LinearLayout.VERTICAL; setPadding(pad, pad, pad, pad)
                addView(TextView(context).apply { text = "These narrow the venues shown in Search."; })
                addView(heading("Venue type")); addView(spin)
                addView(heading("Must have")); addView(check("Water", "need_water", false))
                addView(check("Electric hook-up", "need_electric", false)); addView(check("Toilets", "need_toilets", false))
                addView(heading("Closed venues")); addView(check("Hide closed venues", "hideClosed", true))
            })
        })
    }
}
