package com.zemachat

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ZemaMemoriesActivity : Activity() {
    companion object {
        private const val REQ_PICK = 9102
        private const val REQ_PERM = 9103
    }

    private lateinit var contentBox: LinearLayout
    private var pendingNote: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        render()
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun render() {
        val root = ScrollView(this).apply { setBackgroundColor(Color.parseColor("#0D0D0D")) }
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(24), dp(16), dp(24))
        }

        body.addView(TextView(this).apply {
            text = "Zema Memories"
            setTextColor(Color.parseColor("#D4AF37"))
            textSize = 22f
            setTypeface(null, Typeface.BOLD)
        })
        body.addView(TextView(this).apply {
            text = "የዛሬ ዓመት ትውስታዎች እና የግል ማስታወሻ"
            setTextColor(Color.parseColor("#BBBBBB"))
            textSize = 13f
            setPadding(0, dp(4), 0, dp(14))
        })

        // Auto-save toggle row
        val autoRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.parseColor("#1E1E1E"))
            setPadding(dp(14), dp(12), dp(14), dp(12))
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.bottomMargin = dp(10)
            layoutParams = lp
        }
        val autoCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        autoCol.addView(TextView(this).apply {
            text = "Auto-save Sent Photos"
            setTextColor(Color.parseColor("#D4AF37"))
            textSize = 15f
        })
        autoCol.addView(TextView(this).apply {
            text = "በ Zema Chat የሚላኩ ፎቶዎችን ራሱ ይመዘግባል"
            setTextColor(Color.parseColor("#BBBBBB"))
            textSize = 12f
        })
        val sw = Switch(this).apply {
            isChecked = ZemaMemoriesHelper.isAutoSave(this@ZemaMemoriesActivity)
            setOnCheckedChangeListener { _, isCh -> ZemaMemoriesHelper.setAutoSave(this@ZemaMemoriesActivity, isCh) }
        }
        autoRow.addView(autoCol)
        autoRow.addView(sw)
        body.addView(autoRow)

        if (!ZemaMemoriesHelper.hasMediaPermission(this)) {
            body.addView(Button(this).apply {
                text = "Allow Gallery Access (የዛሬ ዓመት ፎቶዎችን ለማየት)"
                setBackgroundColor(Color.parseColor("#2A2412"))
                setTextColor(Color.parseColor("#D4AF37"))
                val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                lp.bottomMargin = dp(10)
                layoutParams = lp
                setOnClickListener {
                    val perm = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_IMAGES else Manifest.permission.READ_EXTERNAL_STORAGE
                    requestPermissions(arrayOf(perm), REQ_PERM)
                }
            })
        }

        body.addView(Button(this).apply {
            text = "+ Add Photo & Note"
            setBackgroundColor(Color.parseColor("#D4AF37"))
            setTextColor(Color.BLACK)
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.bottomMargin = dp(16)
            layoutParams = lp
            setOnClickListener { promptAddMemory() }
        })

        contentBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(contentBox)
        root.addView(body)
        setContentView(root)
        ZemaInsetsHelper.applySystemBarPadding(this)
        refreshMemories()
    }

    private fun refreshMemories() {
        contentBox.removeAllViews()
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val mmdd = today.substring(5)

        val galleryOnThisDay = ZemaMemoriesHelper.findGalleryOnThisDay(this)
        val arr = ZemaMemoriesHelper.loadSaved(this)
        val savedOnThisDay = mutableListOf<JSONObject>()
        val allSaved = mutableListOf<Pair<Int, JSONObject>>()

        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            allSaved.add(i to obj)
            val d = obj.optString("date", "")
            if (d.length >= 10 && d != today && d.substring(5) == mmdd) {
                savedOnThisDay.add(obj)
            }
        }

        contentBox.addView(sectionTitle("On This Day (የዛሬ ዓመት በዚህ ቀን)"))
        if (galleryOnThisDay.isEmpty() && savedOnThisDay.isEmpty()) {
            contentBox.addView(TextView(this).apply {
                text = "ዛሬ ላይ የቆየ ትውስታ አልተገኘም። ከአሁን ጀምሮ የሚልኳቸው ፎቶዎች ራሳቸው እየተመዘገቡ በዓመቱ ያስታውስዎታል!"
                setTextColor(Color.parseColor("#888888"))
                textSize = 13f
                setPadding(0, 0, 0, dp(14))
            })
        } else {
            for (g in galleryOnThisDay) {
                addMemoryCard(
                    title = "${g.yearsAgo} year(s) ago • ${g.dateStr}",
                    note = "From Phone Gallery",
                    imageUri = g.uri,
                    imagePath = null,
                    deleteIdx = -1
                )
            }
            for (obj in savedOnThisDay) {
                addMemoryCard(
                    title = "Memory • ${obj.optString("date")}",
                    note = obj.optString("note"),
                    imageUri = null,
                    imagePath = obj.optString("path"),
                    deleteIdx = -1
                )
            }
        }

        contentBox.addView(sectionTitle("All Saved Memories (${allSaved.size})"))
        if (allSaved.isEmpty()) {
            contentBox.addView(TextView(this).apply {
                text = "ገና የተመዘገበ ትውስታ የለም።"
                setTextColor(Color.parseColor("#888888"))
                textSize = 13f
            })
        } else {
            for ((idx, obj) in allSaved) {
                addMemoryCard(
                    title = obj.optString("date"),
                    note = obj.optString("note"),
                    imageUri = null,
                    imagePath = obj.optString("path"),
                    deleteIdx = idx
                )
            }
        }
    }

    private fun sectionTitle(label: String): TextView = TextView(this).apply {
        text = label
        setTextColor(Color.parseColor("#D4AF37"))
        textSize = 16f
        setTypeface(null, Typeface.BOLD)
        setPadding(0, dp(8), 0, dp(8))
    }

    private fun decodeThumb(path: String?, uriStr: String?): Bitmap? {
        return try {
            val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
            when {
                !path.isNullOrEmpty() && File(path).exists() -> BitmapFactory.decodeFile(path, opts)
                !uriStr.isNullOrEmpty() -> contentResolver.openInputStream(Uri.parse(uriStr))?.use {
                    BitmapFactory.decodeStream(it, null, opts)
                }
                else -> null
            }
        } catch (_: Throwable) { null }
    }

    private fun addMemoryCard(title: String, note: String, imageUri: String?, imagePath: String?, deleteIdx: Int) {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#1E1E1E"))
            setPadding(dp(12), dp(12), dp(12), dp(12))
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.bottomMargin = dp(10)
            layoutParams = lp
        }
        card.addView(TextView(this).apply {
            text = title
            setTextColor(Color.parseColor("#D4AF37"))
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
        })
        if (note.isNotEmpty()) {
            card.addView(TextView(this).apply {
                text = note
                setTextColor(Color.WHITE)
                textSize = 14f
                setPadding(0, dp(4), 0, dp(6))
            })
        }
        val bmp = decodeThumb(imagePath, imageUri)
        if (bmp != null) {
            card.addView(ImageView(this).apply {
                setImageBitmap(bmp)
                scaleType = ImageView.ScaleType.CENTER_CROP
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(180))
            })
        }
        if (deleteIdx >= 0) {
            card.addView(TextView(this).apply {
                text = "Delete"
                setTextColor(Color.parseColor("#FF6B6B"))
                textSize = 12f
                setPadding(0, dp(8), 0, 0)
                setOnClickListener {
                    val arr = ZemaMemoriesHelper.loadSaved(this@ZemaMemoriesActivity)
                    val next = JSONArray()
                    for (i in 0 until arr.length()) if (i != deleteIdx) next.put(arr.get(i))
                    ZemaMemoriesHelper.saveList(this@ZemaMemoriesActivity, next)
                    refreshMemories()
                }
            })
        }
        contentBox.addView(card)
    }

    private fun promptAddMemory() {
        val input = EditText(this).apply { hint = "Write a note for this memory..." }
        AlertDialog.Builder(this)
            .setTitle("New Memory")
            .setView(input)
            .setPositiveButton("Pick Photo") { _, _ ->
                pendingNote = input.text.toString().trim()
                val pick = Intent(Intent.ACTION_GET_CONTENT).apply { type = "image/*" }
                startActivityForResult(Intent.createChooser(pick, "Select Photo"), REQ_PICK)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_PERM && grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            render()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_PICK && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            try {
                val dir = File(filesDir, "zema_memories").apply { mkdirs() }
                val out = File(dir, "mem_${System.currentTimeMillis()}.jpg")
                contentResolver.openInputStream(uri)?.use { inp ->
                    FileOutputStream(out).use { fos -> inp.copyTo(fos) }
                }
                val dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                val arr = ZemaMemoriesHelper.loadSaved(this)
                val obj = JSONObject().apply {
                    put("id", System.currentTimeMillis().toString())
                    put("date", dateStr)
                    put("note", if (pendingNote.isEmpty()) "Saved Memory" else pendingNote)
                    put("path", out.absolutePath)
                }
                val next = JSONArray()
                next.put(obj)
                for (i in 0 until arr.length()) next.put(arr.get(i))
                ZemaMemoriesHelper.saveList(this, next)
                refreshMemories()
                Toast.makeText(this, "Memory saved!", Toast.LENGTH_SHORT).show()
            } catch (_: Throwable) {
                Toast.makeText(this, "Could not save photo", Toast.LENGTH_SHORT).show()
            }
        }
    }
}
