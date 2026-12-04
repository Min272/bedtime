package com.example.bedtimedim

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.TimePicker
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity() {

    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }

        val p = Prefs.get(this)
        val pad = (20 * resources.displayMetrics.density).toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }

        fun label(t: String) = TextView(this).apply {
            text = t
            textSize = 16f
            setPadding(0, pad / 2, 0, 0)
        }

        root.addView(label("Giờ đi ngủ (bắt đầu)"))
        val tp = TimePicker(this).apply {
            setIs24HourView(true)
            hour = p.getInt("h", 23)
            minute = p.getInt("m", 0)
        }
        root.addView(tp)

        root.addView(label("Giờ thức dậy (tự tắt)"))
        val wp = TimePicker(this).apply {
            setIs24HourView(true)
            hour = p.getInt("wh", 6)
            minute = p.getInt("wm", 30)
        }
        root.addView(wp)

        // Độ tối: 20..80% (trên 80% Android 12+ chặn cảm ứng xuyên qua lớp phủ)
        val dimLabel = label("")
        val sb = SeekBar(this).apply {
            max = 60
            progress = (p.getInt("dim", 70) - 20).coerceIn(0, 60)
        }

        fun refresh() {
            dimLabel.text = "Độ tối tối đa: ${sb.progress + 20}%"
        }

        refresh()

        sb.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, v: Int, fromUser: Boolean) {
                refresh()
            }

            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {}
        })

        root.addView(dimLabel)
        root.addView(sb)

        val sw = Switch(this).apply {
            text = "Bật nhắc ngủ mỗi ngày"
            isChecked = p.getBoolean("enabled", false)
        }
        root.addView(sw)

        val swGray = Switch(this).apply {
            text = "Màn hình đen trắng"
            isChecked = p.getBoolean("gray", false)
        }
        root.addView(swGray)

        val swDnd = Switch(this).apply {
            text = "Không làm phiền (vẫn giữ báo thức)"
            isChecked = p.getBoolean("dnd", false)
        }
        root.addView(swDnd)

        status = TextView(this).apply {
            textSize = 13f
            setTextIsSelectable(true)
            setPadding(0, pad / 2, 0, pad / 2)
        }
        root.addView(status)

        root.addView(Button(this).apply {
            text = "1) Cấp quyền hiển thị trên ứng dụng khác"
            setOnClickListener {
                startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:$packageName")
                    )
                )
            }
        })

        root.addView(Button(this).apply {
            text = "Cấp quyền Không làm phiền"
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
            }
        })

        root.addView(Button(this).apply {
            text = "2) Lưu & đặt giờ"
            setOnClickListener {
                p.edit()
                    .putInt("h", tp.hour)
                    .putInt("m", tp.minute)
                    .putInt("wh", wp.hour)
                    .putInt("wm", wp.minute)
                    .putInt("dim", sb.progress + 20)
                    .putBoolean("enabled", sw.isChecked)
                    .putBoolean("gray", swGray.isChecked)
                    .putBoolean("dnd", swDnd.isChecked)
                    .apply()

                if (sw.isChecked && !Settings.canDrawOverlays(this@MainActivity)) {
                    Toast.makeText(
                        this@MainActivity,
                        "Cần cấp quyền ở bước 1 trước",
                        Toast.LENGTH_LONG
                    ).show()
                }

                val t = Scheduler.schedule(this@MainActivity)
                val msg = if (t == null) {
                    "Đã tắt nhắc ngủ"
                } else {
                    "Sẽ làm tối lúc " +
                        SimpleDateFormat("HH:mm dd/MM", Locale.getDefault()).format(Date(t))
                }

                Toast.makeText(this@MainActivity, msg, Toast.LENGTH_LONG).show()
                updateStatus()
            }
        })

        root.addView(Button(this).apply {
            text = "Thử ngay (xem trước 1 phút)"
            setOnClickListener {
                p.edit()
                    .putInt("dim", sb.progress + 20)
                    .putBoolean("gray", swGray.isChecked)
                    .putBoolean("dnd", swDnd.isChecked)
                    .apply()

                if (!Settings.canDrawOverlays(this@MainActivity)) {
                    Toast.makeText(
                        this@MainActivity,
                        "Chưa có quyền hiển thị trên ứng dụng khác. Hãy bật quyền rồi quay lại.",
                        Toast.LENGTH_LONG
                    ).show()

                    startActivity(
                        Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:$packageName")
                        )
                    )
                    return@setOnClickListener
                }

                val serviceIntent = Intent(
                    this@MainActivity,
                    DimService::class.java
                ).putExtra("preview", true)

                startForegroundService(serviceIntent)
            }
        })

        root.addView(Button(this).apply {
            text = "Tắt làm tối"
            setOnClickListener {
                stopService(Intent(this@MainActivity, DimService::class.java))
                // Phòng khi dịch vụ đã bị hệ thống tắt mà màu/âm thanh chưa được khôi phục
                Effects.restore(this@MainActivity)
                Scheduler.cancelWake(this@MainActivity)
            }
        })

        setContentView(ScrollView(this).apply {
            addView(root)
        })
    }

    override fun onResume() {
        super.onResume()
        updateStatus()
    }

    private fun updateStatus() {
        val gray = if (Effects.canWriteSecure(this)) {
            "Đen trắng: đã có quyền."
        } else {
            "Đen trắng: chưa có quyền. Cắm máy tính, bật gỡ lỗi USB rồi chạy 1 lần:\n" +
                "adb shell pm grant $packageName android.permission.WRITE_SECURE_SETTINGS"
        }
        val dnd = if (Effects.hasDndAccess(this)) {
            "Không làm phiền: đã có quyền."
        } else {
            "Không làm phiền: chưa có quyền (bấm nút bên dưới)."
        }
        status.text = "$gray\n$dnd"
    }
}
