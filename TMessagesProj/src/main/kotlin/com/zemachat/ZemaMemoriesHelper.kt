package com.zemachat

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import android.provider.MediaStore
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object ZemaMemoriesHelper {
    const val PREFS = "zema_memories_prefs"
    const val KEY_LIST = "memories_json"
    private const val KEY_AUTO_SAVE = "auto_save_sent"
    private const val KEY_LAST_NOTIFY = "last_notified_day"
    @Volatile
    private var lastAutoSaveMs: Long = 0L

    data class GalleryMemory(val uri: String, val dateStr: String, val yearsAgo: Int)

    @JvmStatic
    fun isAutoSave(ctx: Context): Boolean =
        ctx.getSharedPreferences((PREFS).toString() + "_acc" + org.telegram.messenger.UserConfig.selectedAccount, Context.MODE_PRIVATE).getBoolean(KEY_AUTO_SAVE, true)

    @JvmStatic
    fun setAutoSave(ctx: Context, enabled: Boolean) {
        ctx.getSharedPreferences((PREFS).toString() + "_acc" + org.telegram.messenger.UserConfig.selectedAccount, Context.MODE_PRIVATE).edit().putBoolean(KEY_AUTO_SAVE, enabled).apply()
    }

    fun hasMediaPermission(ctx: Context): Boolean {
        val perm = if (Build.VERSION.SDK_INT >= 33) {
            Manifest.permission.READ_MEDIA_IMAGES
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        return ctx.checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED
    }

    fun loadSaved(ctx: Context): JSONArray {
        val raw = ctx.getSharedPreferences((PREFS).toString() + "_acc" + org.telegram.messenger.UserConfig.selectedAccount, Context.MODE_PRIVATE).getString(KEY_LIST, "[]") ?: "[]"
        return try { JSONArray(raw) } catch (_: Throwable) { JSONArray() }
    }

    fun saveList(ctx: Context, arr: JSONArray) {
        ctx.getSharedPreferences((PREFS).toString() + "_acc" + org.telegram.messenger.UserConfig.selectedAccount, Context.MODE_PRIVATE).edit().putString(KEY_LIST, arr.toString()).apply()
    }

    @JvmStatic
    fun recordBitmapIfEnabled(ctx: Context?, bmp: Bitmap?) {
        if (ctx == null || bmp == null || bmp.isRecycled) return
        if (!isAutoSave(ctx)) return
        val now = System.currentTimeMillis()
        if (now - lastAutoSaveMs < 3500L) return
        lastAutoSaveMs = now
        try {
            val dir = File(ctx.filesDir, "zema_memories").apply { mkdirs() }
            val out = File(dir, "auto_$now.jpg")
            FileOutputStream(out).use { fos ->
                bmp.compress(Bitmap.CompressFormat.JPEG, 80, fos)
            }
            val dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(now))
            val arr = loadSaved(ctx)
            val obj = JSONObject().apply {
                put("id", now.toString())
                put("date", dateStr)
                put("note", "Sent in Zema Chat")
                put("path", out.absolutePath)
                put("auto", true)
            }
            val updated = JSONArray()
            updated.put(obj)
            val limit = minOf(arr.length(), 499)
            for (i in 0 until limit) updated.put(arr.get(i))
            saveList(ctx, updated)
        } catch (_: Throwable) {
        }
    }

    fun findGalleryOnThisDay(ctx: Context): List<GalleryMemory> {
        if (!hasMediaPermission(ctx)) return emptyList()
        val results = mutableListOf<GalleryMemory>()
        val calNow = Calendar.getInstance()
        val curYear = calNow.get(Calendar.YEAR)
        val curMonth = calNow.get(Calendar.MONTH)
        val curDay = calNow.get(Calendar.DAY_OF_MONTH)
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val proj = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DATE_TAKEN,
            MediaStore.Images.Media.DATE_ADDED
        )
        try {
            ctx.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                proj,
                null,
                null,
                "${MediaStore.Images.Media.DATE_ADDED} DESC"
            )?.use { c ->
                val idIdx = c.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                val takenIdx = c.getColumnIndex(MediaStore.Images.Media.DATE_TAKEN)
                val addedIdx = c.getColumnIndex(MediaStore.Images.Media.DATE_ADDED)
                val cal = Calendar.getInstance()
                while (c.moveToNext() && results.size < 24) {
                    var ts = if (takenIdx >= 0) c.getLong(takenIdx) else 0L
                    if (ts <= 0L && addedIdx >= 0) ts = c.getLong(addedIdx) * 1000L
                    if (ts <= 0L) continue
                    cal.timeInMillis = ts
                    val y = cal.get(Calendar.YEAR)
                    if (y < curYear && cal.get(Calendar.MONTH) == curMonth && cal.get(Calendar.DAY_OF_MONTH) == curDay) {
                        val id = c.getLong(idIdx)
                        val uri = android.content.ContentUris.withAppendedId(
                            MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id
                        ).toString()
                        results.add(GalleryMemory(uri, fmt.format(Date(ts)), curYear - y))
                    }
                }
            }
        } catch (_: Throwable) {
        }
        return results
    }

    @JvmStatic
    fun checkAndNotifyToday(ctx: Context?) {
        if (ctx == null) return
        try {
            val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            val mmdd = today.substring(5)
            val prefs = ctx.getSharedPreferences((PREFS).toString() + "_acc" + org.telegram.messenger.UserConfig.selectedAccount, Context.MODE_PRIVATE)
            if (prefs.getString(KEY_LAST_NOTIFY, "") == today) return

            var count = findGalleryOnThisDay(ctx).size
            val arr = loadSaved(ctx)
            for (i in 0 until arr.length()) {
                val d = arr.optJSONObject(i)?.optString("date", "") ?: ""
                if (d.length >= 10 && d != today && d.substring(5) == mmdd) {
                    count++
                }
            }
            prefs.edit().putString(KEY_LAST_NOTIFY, today).apply()
            if (count <= 0) return

            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val chId = "zema_memories_daily"
            if (Build.VERSION.SDK_INT >= 26) {
                val ch = NotificationChannel(chId, "Zema Memories", NotificationManager.IMPORTANCE_DEFAULT)
                nm.createNotificationChannel(ch)
            }
            val intent = Intent(ctx, ZemaMemoriesActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val piFlags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            val pi = PendingIntent.getActivity(ctx, 9105, intent, piFlags)
            val builder = if (Build.VERSION.SDK_INT >= 26) {
                android.app.Notification.Builder(ctx, chId)
            } else {
                @Suppress("DEPRECATION")
                android.app.Notification.Builder(ctx)
            }
            val notif = builder
                .setSmallIcon(android.R.drawable.ic_menu_gallery)
                .setContentTitle("የዛሬ ዓመት ትውስታ (On This Day)")
                .setContentText("በዚህ ቀን የተነሱ $count ትውስታዎች አሉ — ለማየት ይንኩ")
                .setAutoCancel(true)
                .setContentIntent(pi)
                .build()
            nm.notify(9105, notif)
        } catch (_: Throwable) {
        }
    }
}
