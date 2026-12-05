package com.example.stopovers

import android.Manifest
import android.app.DatePickerDialog
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.media.ExifInterface
import android.net.Uri
import android.os.Bundle
import android.os.Looper
import android.text.InputType
import android.widget.*
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class AddStayActivity : AppCompatActivity() {
    private val kinds = listOf("campsite", "lay-by", "pub", "farm", "hotel", "B&B", "other")
    private val shares = listOf("private", "candidate")
    private val picked = mutableListOf<Uri>()
    private lateinit var photoLabel: TextView
    private lateinit var name: EditText; private lateinit var arrival: EditText; private lateinit var nights: EditText
    private lateinit var address: EditText; private lateinit var website: EditText; private lateinit var cost: EditText
    private lateinit var notes: EditText; private lateinit var lat: EditText; private lateinit var lng: EditText
    private lateinit var kind: Spinner; private lateinit var share: Spinner

    private val pick = registerForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(5)) { uris ->
        picked.clear(); picked.addAll(uris.take(5)); photoLabel.text = "${picked.size} photo(s) chosen (max 5)"
    }
    private val askLocation = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) findLocation() else toast("Location permission was not given")
    }

    override fun onSupportNavigateUp(): Boolean { finish(); return true }
    private fun toast(t: String) = Toast.makeText(this, t, Toast.LENGTH_SHORT).show()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = "Add stay"
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        val d = resources.displayMetrics.density
        val pad = (16 * d).toInt()
        fun field(hint: String, type: Int = InputType.TYPE_CLASS_TEXT, lines: Int = 1) = EditText(this).apply {
            this.hint = hint; inputType = type or (if (lines > 1) InputType.TYPE_TEXT_FLAG_MULTI_LINE else 0)
            if (lines > 1) minLines = lines
        }
        fun spinner(items: List<String>) = Spinner(this).apply {
            adapter = ArrayAdapter(this@AddStayActivity, android.R.layout.simple_spinner_dropdown_item, items)
        }
        name = field("Name of place"); kind = spinner(kinds)
        arrival = field("Arrival date").apply {
            isFocusable = false
            setText(SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()))
            setOnClickListener {
                val c = Calendar.getInstance()
                DatePickerDialog(this@AddStayActivity, { _, y, m, day ->
                    setText(String.format(Locale.US, "%04d-%02d-%02d", y, m + 1, day))
                }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show()
            }
        }
        nights = field("Nights", InputType.TYPE_CLASS_NUMBER).apply { setText("1") }
        address = field("Address / road / nearest town"); website = field("Website (optional)", InputType.TYPE_TEXT_VARIATION_URI)
        cost = field("Cost paid (optional)"); notes = field("Your private notes", lines = 3)
        val num = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL or InputType.TYPE_NUMBER_FLAG_SIGNED
        lat = field("Latitude", num); lng = field("Longitude", num)
        share = spinner(listOf("Private (just for me)", "Candidate (suggest for the public list)"))
        photoLabel = TextView(this).apply { text = "No photos chosen" }

        fun button(t: String, f: () -> Unit) = Button(this).apply { text = t; setOnClickListener { f() } }
        setContentView(ScrollView(this).apply {
            fitsSystemWindows = true
            addView(LinearLayout(this@AddStayActivity).apply {
                orientation = LinearLayout.VERTICAL; setPadding(pad, pad, pad, pad)
                listOf(name, kind, arrival, nights, address, website, cost, notes, lat, lng).forEach { addView(it) }
                addView(button("Use my current location") { useLocation() })
                addView(button("Choose photos (max 5)") {
                    pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                })
                addView(photoLabel); addView(share)
                addView(button("Save stay") { save() })
            })
        })
    }

    private fun useLocation() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED)
            findLocation() else askLocation.launch(Manifest.permission.ACCESS_FINE_LOCATION)
    }

    private fun setLoc(l: Location) {
        lat.setText(String.format(Locale.US, "%.5f", l.latitude)); lng.setText(String.format(Locale.US, "%.5f", l.longitude))
    }

    @Suppress("MissingPermission", "DEPRECATION")
    private fun findLocation() {
        val lm = getSystemService(LOCATION_SERVICE) as LocationManager
        val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
        val last = providers.mapNotNull { try { lm.getLastKnownLocation(it) } catch (e: Exception) { null } }.maxByOrNull { it.time }
        if (last != null) { setLoc(last); return }
        val p = providers.firstOrNull { try { lm.isProviderEnabled(it) } catch (e: Exception) { false } }
        if (p == null) { toast("Please turn on location in your phone settings"); return }
        toast("Finding your position...")
        lm.requestSingleUpdate(p, object : LocationListener {
            override fun onLocationChanged(l: Location) { setLoc(l) }
            override fun onStatusChanged(p: String?, s: Int, e: Bundle?) {}
            override fun onProviderEnabled(p: String) {}
            override fun onProviderDisabled(p: String) {}
        }, Looper.getMainLooper())
    }

    private fun savePhoto(uri: Uri, out: File): Boolean {
        return try {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) }
        var s = 1; while (o.outWidth / s > 2000) s *= 2
        var b = contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = s })
        } ?: return false
        val rot = contentResolver.openInputStream(uri)?.use {
            when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)) { 6 -> 90f; 3 -> 180f; 8 -> 270f; else -> 0f }
        } ?: 0f
        if (rot != 0f) b = Bitmap.createBitmap(b, 0, 0, b.width, b.height, Matrix().apply { postRotate(rot) }, true)
        out.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 82, it) }   // re-saving drops hidden GPS data
        true
        } catch (e: Exception) { false }
    }

    private fun save() {
        if (name.text.isBlank()) { toast("Please enter a name"); return }
        val id = "S" + SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        val dir = File(Stays.root(this), id).apply { mkdirs() }
        val files = JSONArray()
        picked.forEachIndexed { i, u -> if (savePhoto(u, File(dir, "p${i + 1}.jpg"))) files.put("p${i + 1}.jpg") }
        val j = JSONObject()
            .put("id", id).put("name", name.text.toString().trim()).put("kind", kinds[kind.selectedItemPosition])
            .put("arrival", arrival.text.toString()).put("nights", nights.text.toString().toIntOrNull() ?: 1)
            .put("address", address.text.toString().trim()).put("website", website.text.toString().trim())
            .put("cost", cost.text.toString().trim()).put("notes", notes.text.toString().trim())
            .put("lat", lat.text.toString().toDoubleOrNull() ?: JSONObject.NULL)
            .put("lng", lng.text.toString().toDoubleOrNull() ?: JSONObject.NULL)
            .put("share", shares[share.selectedItemPosition]).put("photos", files)
        File(dir, "stay.json").writeText(j.toString(1))
        toast("Stay saved"); finish()
    }
}
