package com.example.stopovers

import android.app.AlertDialog
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {
    private lateinit var info: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val d = resources.displayMetrics.density
        fun px(n: Int) = (n * d).toInt()
        fun text(t: String, sp: Float, bold: Boolean = false) = TextView(this).apply {
            this.text = t; gravity = Gravity.CENTER; setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
            if (bold) setTypeface(null, Typeface.BOLD); setPadding(0, px(8), 0, px(8))
        }
        fun button(t: String, target: Class<*>) = Button(this).apply {
            text = t; setOnClickListener { startActivity(Intent(this@MainActivity, target)) }
        }
        info = text("", 13f)

        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
            fitsSystemWindows = true; setPadding(px(24), px(24), px(24), px(24))
            addView(ImageView(this@MainActivity).apply { setImageResource(R.drawable.home_van) }, LinearLayout.LayoutParams(px(220), px(220)))
            addView(text("Stopovers", 30f, true))
            // CHANGE THIS TAGLINE to whatever you like
            addView(text("Pubs, farms and clubs that welcome campervans and motorhomes for the night.", 16f))
            addView(button("Search venues", VenueListActivity::class.java))
            addView(button("Settings", SettingsActivity::class.java))
            addView(button("My stays", StaysActivity::class.java))
            addView(info)
        })
        showInfo(null)
        Data.refresh(this) { online ->
            showInfo(online)
            if (Data.updateRequired) AlertDialog.Builder(this).setTitle("Update required")
                .setMessage("Please update the app to continue.").setCancelable(false).show()
        }
    }

    private fun showInfo(online: Boolean?) {
        val net = if (online == false) " · offline" else ""
        info.text = "App v${Data.appName(this)} · Data v${Data.version} · ${Data.all.size} venues$net"
    }
}
