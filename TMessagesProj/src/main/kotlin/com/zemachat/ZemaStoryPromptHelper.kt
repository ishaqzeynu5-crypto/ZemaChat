package com.zemachat

import android.app.Activity
import android.app.AlertDialog
import android.widget.Toast
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.UserConfig
import org.telegram.tgnet.ConnectionsManager
import org.telegram.tgnet.tl.TL_stories
import org.telegram.ui.LaunchActivity
import java.util.concurrent.ConcurrentHashMap

object ZemaStoryPromptHelper {
    private val decidedAt = ConcurrentHashMap<Long, Pair<Boolean, Long>>()
    private val showingFor = ConcurrentHashMap.newKeySet<Long>()
    private const val DECISION_TTL_MS = 2 * 60 * 1000L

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
                AlertDialog.Builder(act)
                    .setTitle("👁️ የስቶሪ እይታ (Story View)")
                    .setMessage("ይህንን ስቶሪ እንዳየህ ለባለቤቱ ይታይ?")
                    .setCancelable(true)
                    .setPositiveButton("አዎ፣ ይታይ") { _, _ ->
                        decidedAt[dialogId] = Pair(true, System.currentTimeMillis())
                        showingFor.remove(dialogId)
                        sendNow(currentAccount, req)
                        Toast.makeText(act, "እንዳየህ ታውቋል ✓", Toast.LENGTH_SHORT).show()
                    }
                    .setNegativeButton("አያስፈልግም (አይታይ)") { _, _ ->
                        decidedAt[dialogId] = Pair(false, System.currentTimeMillis())
                        showingFor.remove(dialogId)
                        Toast.makeText(act, "እይታህ ተደብቋል 👻", Toast.LENGTH_SHORT).show()
                    }
                    .setOnCancelListener {
                        decidedAt[dialogId] = Pair(false, System.currentTimeMillis())
                        showingFor.remove(dialogId)
                    }
                    .show()
            } catch (_: Throwable) {
                showingFor.remove(dialogId)
            }
        }
    }

    private fun sendNow(currentAccount: Int, req: TL_stories.TL_stories_readStories) {
        ConnectionsManager.getInstance(currentAccount).sendRequest(req, null)
        NotificationCenter.getInstance(currentAccount)
            .postNotificationName(NotificationCenter.storiesReadUpdated)
    }
}
