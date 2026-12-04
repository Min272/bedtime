package com.example.bedtimedim

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import java.util.Calendar

object Prefs {
    fun get(c: Context): SharedPreferences =
        c.getSharedPreferences("bedtime", Context.MODE_PRIVATE)
}

object Scheduler {
    const val ACTION_FIRE = "com.example.bedtimedim.FIRE"
    const val ACTION_WAKE = "com.example.bedtimedim.WAKE"

    private fun pi(ctx: Context, code: Int, action: String): PendingIntent =
        PendingIntent.getBroadcast(
            ctx, code, Intent(ctx, AlarmReceiver::class.java).setAction(action),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    private fun showPi(ctx: Context): PendingIntent = PendingIntent.getActivity(
        ctx, 2, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
    )

    private fun nextTime(hour: Int, minute: Int): Long =
        Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1)
        }.timeInMillis

    /** Đặt báo thức giờ đi ngủ (làm tối). Trả về thời điểm, hoặc null nếu đang tắt. */
    fun schedule(ctx: Context): Long? {
        val p = Prefs.get(ctx)
        val am = ctx.getSystemService(AlarmManager::class.java)
        if (!p.getBoolean("enabled", false)) {
            am.cancel(pi(ctx, 1, ACTION_FIRE))
            return null
        }
        val t = nextTime(p.getInt("h", 23), p.getInt("m", 0))
        am.setAlarmClock(AlarmManager.AlarmClockInfo(t, showPi(ctx)), pi(ctx, 1, ACTION_FIRE))
        return t
    }

    /** Đặt báo thức giờ thức dậy (tự tắt làm tối). Gọi khi bắt đầu phiên ngủ. */
    fun scheduleWake(ctx: Context): Long {
        val p = Prefs.get(ctx)
        val am = ctx.getSystemService(AlarmManager::class.java)
        val t = nextTime(p.getInt("wh", 6), p.getInt("wm", 30))
        am.setAlarmClock(AlarmManager.AlarmClockInfo(t, showPi(ctx)), pi(ctx, 3, ACTION_WAKE))
        return t
    }

    fun cancelWake(ctx: Context) {
        ctx.getSystemService(AlarmManager::class.java).cancel(pi(ctx, 3, ACTION_WAKE))
    }
}

class AlarmReceiver : android.content.BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        when (intent.action) {
            Scheduler.ACTION_WAKE -> {
                // Dịch vụ tự khôi phục màu/âm thanh trong onDestroy
                ctx.stopService(Intent(ctx, DimService::class.java))
            }
            Scheduler.ACTION_FIRE -> {
                ctx.startForegroundService(Intent(ctx, DimService::class.java))
                Scheduler.schedule(ctx)
            }
            else -> Scheduler.schedule(ctx) // khởi động lại máy, cập nhật app, đổi múi giờ
        }
    }
}
