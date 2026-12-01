package com.example.stopovers

import android.content.Intent
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.util.TypedValue
import android.widget.Button
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

class VenueDetailActivity : AppCompatActivity() {
    override fun onSupportNavigateUp(): Boolean { finish(); return true }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        Data.ensure(this)
        val id = intent.getStringExtra("id") ?: ""
        val v = Data.all.firstOrNull { it.optString("id") == id }
        if (v == null) { finish(); return }
        title = v.optString("name")

        val d = resources.displayMetrics.density
        fun px(n: Int) = (n * d).toInt()
        fun open(i: Intent) {
            try { startActivity(i) } catch (e: Exception) { Toast.makeText(this, "No app found to open this", Toast.LENGTH_SHORT).show() }
        }
        fun tv(t: String, sp: Float = 16f, bold: Boolean = false, link: (() -> Unit)? = null) = TextView(this).apply {
            text = t; setTextSize(TypedValue.COMPLEX_UNIT_SP, sp); setPadding(0, px(6), 0, px(6))
            if (bold) setTypeface(null, Typeface.BOLD)
            if (link != null) {
                setTextColor(0xFF1A5FB4.toInt()); paintFlags = paintFlags or Paint.UNDERLINE_TEXT_FLAG
                setOnClickListener { link() }
            }
        }
        val phone = v.optString("phone")
        val site = v.optString("website")
        val lat = v.optDouble("lat"); val lng = v.optDouble("lng")
        val fac = v.optJSONArray("facilities")?.let { a -> (0 until a.length()).joinToString(", ") { a.getString(it) } } ?: ""

        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(px(16), px(12), px(16), px(16)) }

        // Photo strip: swipe sideways through up to 5 pictures
        val paths = v.optJSONArray("images")?.let { a -> (0 until a.length()).map { a.getString(it) } }
            ?.takeIf { it.isNotEmpty() } ?: listOfNotNull(v.optString("thumb").takeIf { it.isNotEmpty() })
        if (paths.isNotEmpty()) {
            val strip = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            for (p in paths) {
                val iv = ImageView(this).apply { scaleType = ImageView.ScaleType.FIT_CENTER; setBackgroundColor(0xFFEEEEEE.toInt()) }
                Data.thumb(this, p, iv)
                strip.addView(iv, LinearLayout.LayoutParams(px(300), px(225)).apply { rightMargin = px(8) })
            }
            col.addView(HorizontalScrollView(this).apply { addView(strip) })
        }

        val closed = if (v.optString("status") == "closed") "  [CLOSED]" else ""
        col.addView(tv(v.optString("name") + closed, 22f, true))
        col.addView(tv("${v.optString("county")} · ${v.optString("type")}", 14f))
        col.addView(tv("${v.optString("address")}\n${v.optString("postcode")}"))
        if (phone.isNotEmpty()) col.addView(tv("Phone: $phone") { open(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + phone.replace(" ", "")))) })
        if (site.isNotEmpty()) col.addView(tv("Website: $site") { open(Intent(Intent.ACTION_VIEW, Uri.parse(site))) })
        col.addView(tv("Cost: ${v.optString("cost")}\nVans: ${v.optInt("vans")}\nFacilities: $fac"))
        if (v.optString("notes").isNotEmpty()) col.addView(tv(v.optString("notes")))
        col.addView(tv("Last verified: ${v.optString("last_verified")}", 13f))

        col.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(Button(context).apply {
                text = "Navigate"
                setOnClickListener { open(Intent(Intent.ACTION_VIEW, Uri.parse("geo:$lat,$lng?q=$lat,$lng"))) }
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            if (phone.isNotEmpty()) addView(Button(context).apply {
                text = "Call"
                setOnClickListener { open(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + phone.replace(" ", "")))) }
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        })
        setContentView(ScrollView(this).apply { fitsSystemWindows = true; addView(col) })
    }
}
