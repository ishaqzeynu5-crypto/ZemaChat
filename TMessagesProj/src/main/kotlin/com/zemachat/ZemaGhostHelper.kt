package com.zemachat

import android.content.Context
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.UserConfig
import org.telegram.tgnet.ConnectionsManager
import org.telegram.tgnet.RequestDelegate
import org.telegram.tgnet.TLObject
import org.telegram.tgnet.TLRPC
import org.telegram.tgnet.tl.TL_account

object ZemaGhostHelper {
    private const val PREFS = "zema_ghost_prefs"

    @Volatile
    private var allowOneStatusPacket = false

    fun isHideOnline(ctx: Context): Boolean =
        ctx.getSharedPreferences((PREFS).toString() + "_acc" + org.telegram.messenger.UserConfig.selectedAccount, Context.MODE_PRIVATE).getBoolean("hide_online", false)

    fun isHideRead(ctx: Context): Boolean =
        ctx.getSharedPreferences((PREFS).toString() + "_acc" + org.telegram.messenger.UserConfig.selectedAccount, Context.MODE_PRIVATE).getBoolean("hide_read", false)

    fun isHideTyping(ctx: Context): Boolean =
        ctx.getSharedPreferences((PREFS).toString() + "_acc" + org.telegram.messenger.UserConfig.selectedAccount, Context.MODE_PRIVATE).getBoolean("hide_typing", false)

    fun setHideOnline(ctx: Context, v: Boolean) {
        ctx.getSharedPreferences((PREFS).toString() + "_acc" + org.telegram.messenger.UserConfig.selectedAccount, Context.MODE_PRIVATE).edit().putBoolean("hide_online", v).apply()
        sendStatusNow(offline = v)
    }

    fun setHideRead(ctx: Context, v: Boolean) {
        ctx.getSharedPreferences((PREFS).toString() + "_acc" + org.telegram.messenger.UserConfig.selectedAccount, Context.MODE_PRIVATE).edit().putBoolean("hide_read", v).apply()
    }

    fun setHideTyping(ctx: Context, v: Boolean) {
        ctx.getSharedPreferences((PREFS).toString() + "_acc" + org.telegram.messenger.UserConfig.selectedAccount, Context.MODE_PRIVATE).edit().putBoolean("hide_typing", v).apply()
    }

    @JvmStatic
    fun isKeepDeleted(ctx: Context?): Boolean =
        ctx?.getSharedPreferences((PREFS).toString() + "_acc" + org.telegram.messenger.UserConfig.selectedAccount, Context.MODE_PRIVATE)?.getBoolean("keep_deleted", true) ?: false

    fun setKeepDeleted(ctx: Context, v: Boolean) {
        ctx.getSharedPreferences((PREFS).toString() + "_acc" + org.telegram.messenger.UserConfig.selectedAccount, Context.MODE_PRIVATE).edit().putBoolean("keep_deleted", v).apply()
    }

    private fun sendStatusNow(offline: Boolean) {
        try {
            val req = TL_account.updateStatus()
            req.offline = offline
            allowOneStatusPacket = true
            ConnectionsManager.getInstance(UserConfig.selectedAccount)
                .sendRequest(req, RequestDelegate { _, _ -> })
        } catch (_: Throwable) {
            allowOneStatusPacket = false
        }
    }

    @JvmStatic
    fun filterRequest(obj: TLObject?): Boolean {
        if (obj == null) return false
        val ctx = ApplicationLoader.applicationContext ?: return false

        if (obj is TL_account.updateStatus) {
            if (allowOneStatusPacket) {
                allowOneStatusPacket = false
                return false
            }
            if (isHideOnline(ctx)) {
                return true
            }
            return false
        }

        if (isHideRead(ctx) && (
                obj is TLRPC.TL_messages_readHistory ||
                obj is TLRPC.TL_channels_readHistory ||
                obj is TLRPC.TL_messages_readEncryptedHistory ||
                obj is TLRPC.TL_messages_readMessageContents
            )
        ) {
            return true
        }

        if (isHideTyping(ctx) && obj is TLRPC.TL_messages_setTyping) {
            return true
        }

        return false
    }
}
