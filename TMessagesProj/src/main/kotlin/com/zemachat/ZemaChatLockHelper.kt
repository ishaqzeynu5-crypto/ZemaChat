package com.zemachat

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.Bundle
import org.telegram.messenger.DialogObject
import android.os.CancellationSignal
import android.text.InputFilter
import android.text.InputType
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

object ZemaChatLockHelper {
    private const val PREFS = "zema_chat_lock_prefs"
    private const val KEY_LOCKED_IDS = "locked_dialog_ids"
    private const val KEY_PIN = "secret_pin"
    private const val KEY_USE_BIOMETRIC = "use_biometric"

    @Volatile
    private var bypassDialogId: Long = 0L

    @JvmStatic
    fun allowOnce(dialogId: Long) { bypassDialogId = dialogId }

    @JvmStatic
    fun consumeBypass(dialogId: Long): Boolean {
        if (bypassDialogId != 0L && bypassDialogId == dialogId) {
            bypassDialogId = 0L
            return true
        }
        return false
    }

    @JvmStatic
    fun extractDialogId(args: Bundle?): Long {
        if (args == null) return 0L
        val uid = args.getLong("user_id", 0L)
        if (uid != 0L) return uid
        val cid = args.getLong("chat_id", 0L)
        if (cid != 0L) return -cid
        val eid = args.getInt("enc_id", 0)
        if (eid != 0) return DialogObject.makeEncryptedDialogId(eid.toLong())
        return 0L
    }

    @JvmStatic
    fun isLocked(ctx: Context?, dialogId: Long): Boolean {
        if (ctx == null || dialogId == 0L) return false
        val set = ctx.getSharedPreferences((PREFS).toString() + "_acc" + org.telegram.messenger.UserConfig.selectedAccount, Context.MODE_PRIVATE)
            .getStringSet(KEY_LOCKED_IDS, emptySet()) ?: emptySet()
        return set.contains(dialogId.toString())
    }

    fun getLockedIds(ctx: Context): MutableSet<String> {
        val raw = ctx.getSharedPreferences((PREFS).toString() + "_acc" + org.telegram.messenger.UserConfig.selectedAccount, Context.MODE_PRIVATE)
            .getStringSet(KEY_LOCKED_IDS, emptySet()) ?: emptySet()
        return raw.toMutableSet()
    }

    fun setLocked(ctx: Context, dialogId: Long, locked: Boolean) {
        val set = getLockedIds(ctx)
        if (locked) set.add(dialogId.toString()) else set.remove(dialogId.toString())
        ctx.getSharedPreferences((PREFS).toString() + "_acc" + org.telegram.messenger.UserConfig.selectedAccount, Context.MODE_PRIVATE)
            .edit().putStringSet(KEY_LOCKED_IDS, set).apply()
    }

    fun getPin(ctx: Context): String =
        ctx.getSharedPreferences((PREFS).toString() + "_acc" + org.telegram.messenger.UserConfig.selectedAccount, Context.MODE_PRIVATE).getString(KEY_PIN, "0000") ?: "0000"

    fun setPin(ctx: Context, pin: String) {
        ctx.getSharedPreferences((PREFS).toString() + "_acc" + org.telegram.messenger.UserConfig.selectedAccount, Context.MODE_PRIVATE)
            .edit().putString(KEY_PIN, pin).apply()
    }

    fun isUseBiometric(ctx: Context): Boolean =
        ctx.getSharedPreferences((PREFS).toString() + "_acc" + org.telegram.messenger.UserConfig.selectedAccount, Context.MODE_PRIVATE).getBoolean(KEY_USE_BIOMETRIC, true)

    fun setUseBiometric(ctx: Context, use: Boolean) {
        ctx.getSharedPreferences((PREFS).toString() + "_acc" + org.telegram.messenger.UserConfig.selectedAccount, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_USE_BIOMETRIC, use).apply()
    }

    @JvmStatic
    fun unlockAndRun(activity: Activity?, dialogId: Long, onUnlocked: Runnable) {
        if (activity == null || !isLocked(activity, dialogId)) {
            onUnlocked.run()
            return
        }
        if (isUseBiometric(activity) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                val canBio = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val bm = activity.getSystemService(BiometricManager::class.java)
                    bm != null && bm.canAuthenticate() == BiometricManager.BIOMETRIC_SUCCESS
                } else {
                    true
                }
                if (canBio) {
                    val prompt = BiometricPrompt.Builder(activity)
                        .setTitle("Locked Chat / የተቆለፈ ቻት")
                        .setSubtitle("Use fingerprint to open / ለመክፈት የጣት አሻራ ይጠቀሙ")
                        .setNegativeButton("Use PIN / PIN ተጠቀም", activity.mainExecutor) { _, _ ->
                            showPinDialog(activity, onUnlocked)
                        }
                        .build()
                    prompt.authenticate(
                        CancellationSignal(),
                        activity.mainExecutor,
                        object : BiometricPrompt.AuthenticationCallback() {
                            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                                activity.runOnUiThread { onUnlocked.run() }
                            }
                            override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                            }
                        }
                    )
                    return
                }
            } catch (_: Throwable) {
            }
        }
        showPinDialog(activity, onUnlocked)
    }

    private fun showPinDialog(activity: Activity, onUnlocked: Runnable) {
        val box = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#121212"))
            val p = (18 * activity.resources.displayMetrics.density).toInt()
            setPadding(p, p, p, p)
        }
        val hintText = TextView(activity).apply {
            text = "Enter Secret PIN (default: 0000)"
            setTextColor(Color.parseColor("#D4AF37"))
            textSize = 13f
        }
        val input = EditText(activity).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
            filters = arrayOf(InputFilter.LengthFilter(8))
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#222222"))
            val p = (12 * activity.resources.displayMetrics.density).toInt()
            setPadding(p, p, p, p)
        }
        box.addView(hintText)
        box.addView(input)

        AlertDialog.Builder(activity, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("Locked Chat 🔒")
            .setView(box)
            .setPositiveButton("Unlock / ክፈት") { _, _ ->
                if (input.text.toString() == getPin(activity)) {
                    onUnlocked.run()
                } else {
                    Toast.makeText(activity, "Wrong PIN / የተሳሳተ PIN", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }
}
