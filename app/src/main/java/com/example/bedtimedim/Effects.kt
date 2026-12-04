package com.example.bedtimedim

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings

/** Các hiệu ứng hệ thống bật khi đến giờ ngủ: đen trắng + Không làm phiền (chỉ báo thức). */
object Effects {
    private const val K_ENABLED = "accessibility_display_daltonizer_enabled"
    private const val K_MODE = "accessibility_display_daltonizer"

    fun canWriteSecure(ctx: Context): Boolean =
        ctx.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) ==
            PackageManager.PERMISSION_GRANTED

    fun hasDndAccess(ctx: Context): Boolean =
        ctx.getSystemService(NotificationManager::class.java).isNotificationPolicyAccessGranted

    fun apply(ctx: Context) {
        val p = Prefs.get(ctx)
        // Đã bật rồi thì không ghi đè giá trị gốc đã lưu
        if (p.getBoolean("saved", false)) return

        val e = p.edit().putBoolean("saved", true)

        if (p.getBoolean("dnd", false) && hasDndAccess(ctx)) {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            e.putInt("prev_filter", nm.currentInterruptionFilter)
            nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALARMS)
            e.putBoolean("did_dnd", true)
        }

        if (p.getBoolean("gray", false) && canWriteSecure(ctx)) {
            try {
                val cr = ctx.contentResolver
                e.putInt("prev_gray", Settings.Secure.getInt(cr, K_ENABLED, 0))
                e.putInt("prev_mode", Settings.Secure.getInt(cr, K_MODE, -1))
                Settings.Secure.putInt(cr, K_MODE, 0) // 0 = monochromacy (đen trắng)
                Settings.Secure.putInt(cr, K_ENABLED, 1)
                e.putBoolean("did_gray", true)
            } catch (ex: Exception) {
                // Máy không cho ghi cài đặt này: bỏ qua
            }
        }

        e.apply()
    }

    fun restore(ctx: Context) {
        val p = Prefs.get(ctx)
        if (!p.getBoolean("saved", false)) return

        if (p.getBoolean("did_dnd", false) && hasDndAccess(ctx)) {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            val prev = p.getInt("prev_filter", NotificationManager.INTERRUPTION_FILTER_ALL)
            nm.setInterruptionFilter(
                if (prev <= 0) NotificationManager.INTERRUPTION_FILTER_ALL else prev
            )
        }

        if (p.getBoolean("did_gray", false) && canWriteSecure(ctx)) {
            try {
                val cr = ctx.contentResolver
                val mode = p.getInt("prev_mode", -1)
                if (mode >= 0) {
                    Settings.Secure.putInt(cr, K_MODE, mode)
                } else {
                    Settings.Secure.putString(cr, K_MODE, null)
                }
                Settings.Secure.putInt(cr, K_ENABLED, p.getInt("prev_gray", 0))
            } catch (ex: Exception) {
            }
        }

        p.edit()
            .remove("saved")
            .remove("did_dnd")
            .remove("did_gray")
            .apply()
    }
}
