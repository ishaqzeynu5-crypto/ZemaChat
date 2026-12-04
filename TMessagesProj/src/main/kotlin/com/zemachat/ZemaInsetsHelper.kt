package com.zemachat

import android.app.Activity
import android.os.Build
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController

object ZemaInsetsHelper {
    @JvmStatic
    fun applySystemBarPadding(activity: Activity) {
        try {
            activity.window?.apply {
                @Suppress("DEPRECATION")
                statusBarColor = 0xFF0E0E10.toInt()
                @Suppress("DEPRECATION")
                navigationBarColor = 0xFF0E0E10.toInt()
                if (Build.VERSION.SDK_INT >= 30) {
                    insetsController?.setSystemBarsAppearance(
                        0,
                        WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                            WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
                    )
                }
            }
        } catch (_: Throwable) {}

        val content: View = activity.findViewById(android.R.id.content) ?: return
        content.setBackgroundColor(0xFF0E0E10.toInt())

        content.setOnApplyWindowInsetsListener { v, insets ->
            val topInset: Int
            val bottomInset: Int
            val leftInset: Int
            val rightInset: Int
            if (Build.VERSION.SDK_INT >= 30) {
                val sys = insets.getInsets(
                    WindowInsets.Type.systemBars() or
                        WindowInsets.Type.displayCutout() or
                        WindowInsets.Type.ime()
                )
                topInset = sys.top
                bottomInset = sys.bottom
                leftInset = sys.left
                rightInset = sys.right
            } else {
                @Suppress("DEPRECATION")
                topInset = insets.systemWindowInsetTop
                @Suppress("DEPRECATION")
                bottomInset = insets.systemWindowInsetBottom
                @Suppress("DEPRECATION")
                leftInset = insets.systemWindowInsetLeft
                @Suppress("DEPRECATION")
                rightInset = insets.systemWindowInsetRight
            }
            v.setPadding(leftInset, topInset, rightInset, bottomInset)
            insets
        }
        content.requestApplyInsets()
    }
}
