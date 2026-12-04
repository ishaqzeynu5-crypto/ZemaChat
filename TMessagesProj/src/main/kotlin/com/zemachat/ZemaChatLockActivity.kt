package com.zemachat

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.text.InputFilter
import android.text.InputType
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import org.telegram.messenger.MessagesController
import org.telegram.messenger.UserConfig
import org.telegram.messenger.UserObject
import org.telegram.tgnet.TLRPC

class ZemaChatLockActivity : Activity() {

    private lateinit var chatsList: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#121212"))
            setPadding(dp(16), dp(42), dp(16), dp(24))
        }

        root.addView(TextView(this).apply {
            text = "Chat Lock / ቻት መቆለፊያ 🔒"
            setTextColor(Color.parseColor("#D4AF37"))
            textSize = 20f
            setTypeface(Typeface.DEFAULT_BOLD)
            setPadding(0, 0, 0, dp(6))
        })

        root.addView(TextView(this).apply {
            text = "Lock specific chats with Fingerprint or Secret PIN"
            setTextColor(Color.parseColor("#AAAAAA"))
            textSize = 12f
            setPadding(0, 0, 0, dp(14))
        })

        // Fingerprint toggle
        var useBio = ZemaChatLockHelper.isUseBiometric(this)
        val bioBtn = Button(this).apply {
            textSize = 14f
            setTypeface(Typeface.DEFAULT_BOLD)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
        }
        fun refreshBio() {
            if (useBio) {
                bioBtn.text = "Fingerprint Unlock: ON ✓"
                bioBtn.setBackgroundColor(Color.parseColor("#D4AF37"))
                bioBtn.setTextColor(Color.parseColor("#121212"))
            } else {
                bioBtn.text = "Fingerprint Unlock: OFF (PIN only)"
                bioBtn.setBackgroundColor(Color.parseColor("#2A2A2A"))
                bioBtn.setTextColor(Color.WHITE)
            }
        }
        refreshBio()
        bioBtn.setOnClickListener {
            useBio = !useBio
            ZemaChatLockHelper.setUseBiometric(this, useBio)
            refreshBio()
        }
        root.addView(bioBtn)

        // Secret PIN row
        root.addView(TextView(this).apply {
            text = "Secret PIN (4–8 digits)"
            setTextColor(Color.parseColor("#D4AF37"))
            textSize = 13f
            setPadding(0, dp(6), 0, dp(6))
        })
        val pinRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(16) }
        }
        val pinInput = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
            filters = arrayOf(InputFilter.LengthFilter(8))
            hint = "Current: ${ZemaChatLockHelper.getPin(this@ZemaChatLockActivity)}"
            setHintTextColor(Color.GRAY)
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#222222"))
            setPadding(dp(12), dp(10), dp(12), dp(10))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                rightMargin = dp(8)
            }
        }
        val savePinBtn = Button(this).apply {
            text = "Save PIN"
            setBackgroundColor(Color.parseColor("#D4AF37"))
            setTextColor(Color.parseColor("#121212"))
            setTypeface(Typeface.DEFAULT_BOLD)
            setOnClickListener {
                val p = pinInput.text.toString().trim()
                if (p.length < 4) {
                    Toast.makeText(this@ZemaChatLockActivity, "PIN must be at least 4 digits", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                ZemaChatLockHelper.setPin(this@ZemaChatLockActivity, p)
                pinInput.setText("")
                pinInput.hint = "PIN saved ✓"
                Toast.makeText(this@ZemaChatLockActivity, "Secret PIN updated ✓", Toast.LENGTH_SHORT).show()
            }
        }
        pinRow.addView(pinInput)
        pinRow.addView(savePinBtn)
        root.addView(pinRow)

        root.addView(TextView(this).apply {
            text = "Tap a chat to Lock / Unlock"
            setTextColor(Color.parseColor("#D4AF37"))
            textSize = 15f
            setTypeface(Typeface.DEFAULT_BOLD)
            setPadding(0, dp(4), 0, dp(10))
        })

        chatsList = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        root.addView(chatsList)
        renderChats()

        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#121212"))
            addView(root)
        }
        setContentView(scroll)
        ZemaInsetsHelper.applySystemBarPadding(this)
    }

    private fun renderChats() {
        chatsList.removeAllViews()
        val account = UserConfig.selectedAccount
        val mc = MessagesController.getInstance(account)
        val dialogs = mc.getAllDialogs()
        if (dialogs.isEmpty()) {
            chatsList.addView(TextView(this).apply {
                text = "Open your chats first so they appear here."
                setTextColor(Color.GRAY)
                textSize = 13f
            })
            return
        }

        val maxShow = minOf(dialogs.size, 60)
        for (i in 0 until maxShow) {
            val d: TLRPC.Dialog = dialogs[i]
            val did = d.id
            if (did == 0L) continue
            val name = if (did > 0) {
                val u = mc.getUser(did)
                if (u != null) UserObject.getUserName(u) else "User $did"
            } else {
                val c = mc.getChat(-did)
                c?.title ?: "Chat $did"
            }
            if (name.isBlank()) continue

            var locked = ZemaChatLockHelper.isLocked(this, did)
            val btn = Button(this).apply {
                gravity = Gravity.START or Gravity.CENTER_VERTICAL
                setPadding(dp(14), dp(12), dp(14), dp(12))
                textSize = 14f
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(8) }
            }
            fun updateBtn() {
                if (locked) {
                    btn.text = "🔒  $name  (Locked)"
                    btn.setBackgroundColor(Color.parseColor("#2B220E"))
                    btn.setTextColor(Color.parseColor("#D4AF37"))
                } else {
                    btn.text = "🔓  $name"
                    btn.setBackgroundColor(Color.parseColor("#1E1E1E"))
                    btn.setTextColor(Color.WHITE)
                }
            }
            updateBtn()
            btn.setOnClickListener {
                locked = !locked
                ZemaChatLockHelper.setLocked(this, did, locked)
                updateBtn()
            }
            chatsList.addView(btn)
        }
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
}
