package com.zemachat

import android.app.Activity
import android.app.Dialog
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.Gravity
import android.view.View
import android.view.Window
import android.view.animation.DecelerateInterpolator
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.LocaleController
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.UserConfig
import org.telegram.tgnet.ConnectionsManager
import org.telegram.tgnet.tl.TL_stories
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.LaunchActivity
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

object ZemaStoryPromptHelper {
    private val decidedAt = ConcurrentHashMap<Long, Pair<Boolean, Long>>()
    private val showingFor = ConcurrentHashMap.newKeySet<Long>()
    private const val DECISION_TTL_MS = 2 * 60 * 1000L

    private fun isAmharic(): Boolean {
        val lang = try {
            LocaleController.getInstance().getCurrentLocaleInfo()?.shortName?.lowercase(Locale.US)
                ?: Locale.getDefault().language.lowercase(Locale.US)
        } catch (_: Throwable) {
            Locale.getDefault().language.lowercase(Locale.US)
        }
        return lang.startsWith("am")
    }

    @JvmStatic
    fun handleStoryRead(currentAccount: Int, dialogId: Long, req: TL_stories.TL_stories_readStories) {
        if (dialogId == UserConfig.getInstance(currentAccount).getClientUserId()) {
            sendNow(currentAccount, req)
            return
        }
        val now = System.currentTimeMillis()
        val prev = decidedAt[dialogId]
        if (prev != null && (now - prev.second) < DECISION_TTL_MS) {
            if (prev.first) sendNow(currentAccount, req)
            return
        }
        if (!showingFor.add(dialogId)) return

        AndroidUtilities.runOnUIThread {
            val act: Activity? = LaunchActivity.getSafeLastFragment()?.parentActivity
            if (act == null || act.isFinishing || act.isDestroyed) {
                showingFor.remove(dialogId)
                return@runOnUIThread
            }
            try {
                showIosStyleDialog(act, currentAccount, dialogId, req)
            } catch (_: Throwable) {
                showingFor.remove(dialogId)
            }
        }
    }

    private fun showIosStyleDialog(
        act: Activity,
        currentAccount: Int,
        dialogId: Long,
        req: TL_stories.TL_stories_readStories
    ) {
        val am = isAmharic()
        val dark = try { Theme.isCurrentThemeDark() } catch (_: Throwable) { true }

        val titleText = if (am) "የስቶሪ እይታ" else "Story View"
        val bodyText = if (am) "ይህንን ስቶሪ እንዳየህ ለባለቤቱ ይታይ?" else "Let the owner know you viewed this story?"
        val hideText = if (am) "አያስፈልግም" else "Stay Hidden"
        val showText = if (am) "አዎ፣ ይታይ" else "Mark as Seen"
        val toastSeen = if (am) "እንዳየህ ታውቋል ✓" else "Marked as seen ✓"
        val toastHidden = if (am) "እይታህ ተደብቋል" else "View stays hidden"

        val cardBg = if (dark) 0xF0141416.toInt() else 0xF5FFFFFF.toInt()
        val cardStroke = if (dark) 0x55D4AF37 else 0x66D4AF37
        val titleColor = if (dark) Color.WHITE else 0xFF121212.toInt()
        val bodyColor = if (dark) 0xB8FFFFFF.toInt() else 0x99121212.toInt()
        val dividerColor = if (dark) 0x2ED4AF37 else 0x22000000
        val hideColor = if (dark) 0xCCFFFFFF.toInt() else 0xFF2C2C2E.toInt()
        val goldColor = if (dark) 0xFFD4AF37.toInt() else 0xFFB8860B.toInt()
        val rippleColor = if (dark) 0x28D4AF37 else 0x22D4AF37

        val dp = { v: Float -> AndroidUtilities.dp(v) }

        val dialog = Dialog(act)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.setCancelable(true)
        dialog.setCanceledOnTouchOutside(true)

        val card = LinearLayout(act).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(cardBg)
                cornerRadius = dp(22f).toFloat()
                setStroke(dp(1f).coerceAtLeast(1), cardStroke)
            }
            elevation = dp(18f).toFloat()
        }

        val contentBox = LinearLayout(act).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(22f), dp(16f), dp(22f), dp(20f))
        }

        // Subtle gold iOS-style top accent pill
        val accentBar = View(act).apply {
            background = GradientDrawable().apply {
                setColor(goldColor)
                cornerRadius = dp(2f).toFloat()
            }
        }
        contentBox.addView(accentBar, LinearLayout.LayoutParams(dp(34f), dp(3.5f)).apply {
            bottomMargin = dp(12f)
        })

        val titleView = TextView(act).apply {
            text = titleText
            setTextColor(titleColor)
            textSize = 17f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            gravity = Gravity.CENTER
        }

        val msgView = TextView(act).apply {
            text = bodyText
            setTextColor(bodyColor)
            textSize = 13.5f
            gravity = Gravity.CENTER
            setLineSpacing(dp(2f).toFloat(), 1f)
            setPadding(0, dp(6f), 0, 0)
        }

        contentBox.addView(titleView)
        contentBox.addView(msgView)
        card.addView(contentBox)

        // Horizontal hairline divider
        card.addView(View(act).apply {
            setBackgroundColor(dividerColor)
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(0.6f).coerceAtLeast(1)))

        val btnRow = LinearLayout(act).apply {
            orientation = LinearLayout.HORIZONTAL
        }

        fun makeIosButton(label: String, color: Int, bold: Boolean, cornerRadii: FloatArray): TextView {
            val mask = GradientDrawable().apply {
                setColor(Color.WHITE)
                this.cornerRadii = cornerRadii
            }
            val bg = RippleDrawable(ColorStateList.valueOf(rippleColor), null, mask)
            return TextView(act).apply {
                text = label
                setTextColor(color)
                textSize = 15.5f
                typeface = if (bold) Typeface.create("sans-serif-medium", Typeface.BOLD) else Typeface.DEFAULT
                gravity = Gravity.CENTER
                background = bg
                isClickable = true
                isFocusable = true
                setPadding(dp(10f), dp(14f), dp(10f), dp(14f))
            }
        }

        val r = dp(22f).toFloat()
        val hideBtn = makeIosButton(hideText, hideColor, false, floatArrayOf(0f, 0f, 0f, 0f, 0f, 0f, r, r))
        val showBtn = makeIosButton(showText, goldColor, true, floatArrayOf(0f, 0f, 0f, 0f, r, r, 0f, 0f))

        hideBtn.setOnClickListener {
            decidedAt[dialogId] = Pair(false, System.currentTimeMillis())
            showingFor.remove(dialogId)
            dialog.dismiss()
            Toast.makeText(act, toastHidden, Toast.LENGTH_SHORT).show()
        }

        showBtn.setOnClickListener {
            decidedAt[dialogId] = Pair(true, System.currentTimeMillis())
            showingFor.remove(dialogId)
            sendNow(currentAccount, req)
            dialog.dismiss()
            Toast.makeText(act, toastSeen, Toast.LENGTH_SHORT).show()
        }

        val lpBtn = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        btnRow.addView(hideBtn, lpBtn)
        btnRow.addView(View(act).apply {
            setBackgroundColor(dividerColor)
        }, LinearLayout.LayoutParams(dp(0.6f).coerceAtLeast(1), LinearLayout.LayoutParams.MATCH_PARENT))
        btnRow.addView(showBtn, lpBtn)

        card.addView(btnRow)

        dialog.setOnCancelListener {
            decidedAt[dialogId] = Pair(false, System.currentTimeMillis())
            showingFor.remove(dialogId)
        }
        dialog.setOnDismissListener {
            showingFor.remove(dialogId)
        }

        dialog.setContentView(card)
        dialog.window?.let { win ->
            win.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            win.setDimAmount(0.45f)
            win.setLayout(dp(286f), LinearLayout.LayoutParams.WRAP_CONTENT)
            win.setGravity(Gravity.CENTER)
        }

        card.alpha = 0f
        card.scaleX = 0.92f
        card.scaleY = 0.92f
        dialog.show()
        card.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(180)
            .setInterpolator(DecelerateInterpolator())
            .start()
    }

    private fun sendNow(currentAccount: Int, req: TL_stories.TL_stories_readStories) {
        ConnectionsManager.getInstance(currentAccount).sendRequest(req, null)
        NotificationCenter.getInstance(currentAccount)
            .postNotificationName(NotificationCenter.storiesReadUpdated)
    }
}
