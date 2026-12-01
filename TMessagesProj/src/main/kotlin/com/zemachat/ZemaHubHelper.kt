package com.zemachat

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class ZemaMemoriesActivity : Activity() {

    companion object {
        private const val PREFS = "zema_memories_prefs"
        private const val KEY_LIST = "memories_json"
        private const val REQ_PICK_PHOTO = 5021
    }

    private lateinit var listContainer: LinearLayout
    private lateinit var onThisDayBox: LinearLayout
    private var pendingPhotoPath: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#121212"))
            setPadding(dp(16), dp(42), dp(16), dp(24))
        }

        val title = TextView(this).apply {
            text = "Zema Memories / የትዝታ ማህደር"
            setTextColor(Color.parseColor("#D4AF37"))
            textSize = 20f
            setTypeface(Typeface.DEFAULT_BOLD)
            setPadding(0, 0, 0, dp(4))
        }
        val sub = TextView(this).apply {
            text = "Save your favourite photos & notes privately by date"
            setTextColor(Color.parseColor("#AAAAAA"))
            textSize = 12f
            setPadding(0, 0, 0, dp(14))
        }
        root.addView(title)
        root.addView(sub)

        val addBtn = Button(this).apply {
            text = "+ Add Memory / ትዝታ ጨምር"
            setBackgroundColor(Color.parseColor("#D4AF37"))
            setTextColor(Color.parseColor("#121212"))
            setTypeface(Typeface.DEFAULT_BOLD)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(14) }
            setOnClickListener { openAddDialog("") }
        }
        root.addView(addBtn)

        onThisDayBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        root.addView(onThisDayBox)

        listContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        root.addView(listContainer)

        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#121212"))
            addView(root)
        }
        setContentView(scroll)
        renderMemories()
    }

    private fun openAddDialog(photoPath: String) {
        pendingPhotoPath = photoPath
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#121212"))
            setPadding(dp(16), dp(12), dp(16), dp(12))
        }
        val noteInput = EditText(this).apply {
            hint = "Write memory note / ስለ ትዝታው ጻፍ..."
            setHintTextColor(Color.GRAY)
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#222222"))
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }
        val photoLabel = TextView(this).apply {
            text = if (pendingPhotoPath.isNotEmpty()) "Photo attached ✓" else "No photo attached yet"
            setTextColor(Color.parseColor("#D4AF37"))
            textSize = 12f
            setPadding(0, dp(10), 0, dp(6))
        }
        val pickBtn = Button(this).apply {
            text = "Choose Photo / ፎቶ ምረጥ"
            setBackgroundColor(Color.parseColor("#2A2A2A"))
            setTextColor(Color.WHITE)
            setOnClickListener {
                val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "image/*"
                }
                @Suppress("DEPRECATION")
                startActivityForResult(intent, REQ_PICK_PHOTO)
            }
        }
        box.addView(noteInput)
        box.addView(photoLabel)
        box.addView(pickBtn)

        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("New Memory")
            .setView(box)
            .setPositiveButton("Save / አስቀምጥ") { _, _ ->
                val note = noteInput.text.toString().trim()
                if (note.isEmpty() && pendingPhotoPath.isEmpty()) {
                    Toast.makeText(this, "Add a note or photo first", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                saveMemory(note, pendingPhotoPath)
                pendingPhotoPath = ""
                renderMemories()
                Toast.makeText(this, "Memory saved ✓", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancel") { _, _ ->
                pendingPhotoPath = ""
            }
            .show()
    }

    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_PICK_PHOTO && resultCode == RESULT_OK) {
            val uri: Uri = data?.data ?: return
            try {
                val dir = File(filesDir, "zema_memories")
                if (!dir.exists()) dir.mkdirs()
                val outFile = File(dir, "mem_${System.currentTimeMillis()}.jpg")
                contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(outFile).use { output ->
                        input.copyTo(output)
                    }
                }
                pendingPhotoPath = outFile.absolutePath
                Toast.makeText(this, "Photo attached ✓", Toast.LENGTH_SHORT).show()
            } catch (_: Exception) {
                Toast.makeText(this, "Could not load photo", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun loadArray(): JSONArray {
        val raw = getSharedPreferences(PREFS, MODE_PRIVATE).getString(KEY_LIST, "[]") ?: "[]"
        return try { JSONArray(raw) } catch (_: Exception) { JSONArray() }
    }

    private fun saveArray(arr: JSONArray) {
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString(KEY_LIST, arr.toString()).apply()
    }

    private fun saveMemory(note: String, photoPath: String) {
        val arr = loadArray()
        val obj = JSONObject().apply {
            put("id", System.currentTimeMillis())
            put("note", note)
            put("photo", photoPath)
            put("ts", System.currentTimeMillis())
        }
        val next = JSONArray()
        next.put(obj)
        for (i in 0 until arr.length()) next.put(arr.get(i))
        saveArray(next)
    }

    private fun deleteMemory(id: Long, photoPath: String) {
        val arr = loadArray()
        val next = JSONArray()
        for (i in 0 until arr.length()) {
            val item = arr.getJSONObject(i)
            if (item.optLong("id") != id) next.put(item)
        }
        saveArray(next)
        if (photoPath.isNotEmpty()) {
            try { File(photoPath).delete() } catch (_: Exception) {}
        }
        renderMemories()
    }

    private fun renderMemories() {
        onThisDayBox.removeAllViews()
        listContainer.removeAllViews()

        val arr = loadArray()
        if (arr.length() == 0) {
            listContainer.addView(TextView(this).apply {
                text = "No memories yet. Tap '+ Add Memory' to save your first photo or note!"
                setTextColor(Color.parseColor("#888888"))
                textSize = 14f
                setPadding(0, dp(20), 0, 0)
                gravity = Gravity.CENTER
            })
            return
        }

        val nowCal = Calendar.getInstance()
        val todayM = nowCal.get(Calendar.MONTH)
        val todayD = nowCal.get(Calendar.DAY_OF_MONTH)
        val todayY = nowCal.get(Calendar.YEAR)
        val fmt = SimpleDateFormat("dd MMM yyyy · hh:mm a", Locale.getDefault())

        var hasOnThisDay = false
        for (i in 0 until arr.length()) {
            val item = arr.getJSONObject(i)
            val ts = item.optLong("ts")
            val c = Calendar.getInstance().apply { timeInMillis = ts }
            if (c.get(Calendar.MONTH) == todayM && c.get(Calendar.DAY_OF_MONTH) == todayD && c.get(Calendar.YEAR) < todayY) {
                if (!hasOnThisDay) {
                    hasOnThisDay = true
                    onThisDayBox.addView(TextView(this).apply {
                        text = "On This Day / ዛሬ በዚህ ቀን"
                        setTextColor(Color.parseColor("#D4AF37"))
                        textSize = 15f
                        setTypeface(Typeface.DEFAULT_BOLD)
                        setPadding(0, 0, 0, dp(8))
                    })
                }
                onThisDayBox.addView(buildCard(item, fmt, highlight = true))
            }
        }

        listContainer.addView(TextView(this).apply {
            text = "All Memories (${arr.length()})"
            setTextColor(Color.parseColor("#D4AF37"))
            textSize = 15f
            setTypeface(Typeface.DEFAULT_BOLD)
            setPadding(0, dp(8), 0, dp(8))
        })

        for (i in 0 until arr.length()) {
            listContainer.addView(buildCard(arr.getJSONObject(i), fmt, highlight = false))
        }
    }

    private fun buildCard(item: JSONObject, fmt: SimpleDateFormat, highlight: Boolean): LinearLayout {
        val id = item.optLong("id")
        val note = item.optString("note", "")
        val photoPath = item.optString("photo", "")
        val ts = item.optLong("ts")

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor(if (highlight) "#241E0E" else "#1E1E1E"))
            setPadding(dp(12), dp(12), dp(12), dp(12))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
        }

        card.addView(TextView(this).apply {
            text = fmt.format(Date(ts))
            setTextColor(Color.parseColor("#D4AF37"))
            textSize = 12f
            setTypeface(Typeface.DEFAULT_BOLD)
            setPadding(0, 0, 0, dp(6))
        })

        if (photoPath.isNotEmpty() && File(photoPath).exists()) {
            val bmp = BitmapFactory.decodeFile(photoPath)
            if (bmp != null) {
                val img = ImageView(this).apply {
                    setImageBitmap(bmp)
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        dp(200)
                    ).apply { bottomMargin = dp(8) }
                }
                card.addView(img)
            }
        }

        if (note.isNotEmpty()) {
            card.addView(TextView(this).apply {
                text = note
                setTextColor(Color.WHITE)
                textSize = 14f
                setPadding(0, 0, 0, dp(8))
            })
        }

        val delBtn = Button(this).apply {
            text = "Delete / አጥፋ"
            setBackgroundColor(Color.parseColor("#331818"))
            setTextColor(Color.parseColor("#FF8888"))
            textSize = 12f
            setOnClickListener { deleteMemory(id, photoPath) }
        }
        card.addView(delBtn)
        return card
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
}
