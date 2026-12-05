package com.example.bedtimedim

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** Vòng tròn 24 giờ: kéo 🌙 (giờ ngủ) và ☀️ (giờ dậy). */
class DialView(ctx: Context) : View(ctx) {
    var bed = 22 * 60
    var wake = 7 * 60
    var onChange: (() -> Unit)? = null

    private val d = resources.displayMetrics.density
    private val sd = resources.displayMetrics.scaledDensity
    private val purple = 0xFF8B7CF6.toInt()
    private val orange = 0xFFF5A623.toInt()

    private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = 0xFF3A3A3C.toInt()
        strokeWidth = 6 * d
    }
    private val arc = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 6 * d
        strokeCap = Paint.Cap.ROUND
    }
    private val tick = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF6A6A70.toInt() }
    private val lbl = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFC8C8CC.toInt()
        textSize = 15 * sd
        textAlign = Paint.Align.CENTER
    }
    private val big = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 32 * sd
        textAlign = Paint.Align.CENTER
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2 * d
    }
    private val glyph = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 16 * sd
        textAlign = Paint.Align.CENTER
    }

    private var drag = 0 // 0: không, 1: giờ ngủ, 2: giờ dậy

    override fun onMeasure(wSpec: Int, hSpec: Int) {
        val s = min(MeasureSpec.getSize(wSpec), (320 * d).toInt())
        setMeasuredDimension(s, s)
    }

    private fun cx(): Float = width / 2f
    private fun rad(): Float = width * 0.40f

    private fun pos(m: Int): PointF {
        val a = Math.toRadians(m / 1440.0 * 360.0)
        return PointF(
            cx() + rad() * sin(a).toFloat(),
            cx() - rad() * cos(a).toFloat()
        )
    }

    private fun fmt(m: Int): String = "%02d:%02d".format(m / 60, m % 60)

    override fun onDraw(canvas: Canvas) {
        val c = cx()
        val r = rad()

        canvas.drawCircle(c, c, r, track)

        for (i in 0 until 96) {
            val a = Math.toRadians(i * 3.75)
            val major = i % 16 == 0
            tick.strokeWidth = if (major) 2 * d else d
            val r1 = r - 12 * d
            val r2 = r1 - (if (major) 9 * d else 5 * d)
            canvas.drawLine(
                c + r1 * sin(a).toFloat(), c - r1 * cos(a).toFloat(),
                c + r2 * sin(a).toFloat(), c - r2 * cos(a).toFloat(),
                tick
            )
        }

        val lr = r - 38 * d
        fun lab(t: String, deg: Double) {
            val a = Math.toRadians(deg)
            canvas.drawText(
                t,
                c + lr * sin(a).toFloat(),
                c - lr * cos(a).toFloat() + lbl.textSize / 3,
                lbl
            )
        }
        lab("0", 0.0)
        lab("6", 90.0)
        lab("12", 180.0)
        lab("18", 270.0)

        val b = pos(bed)
        val w = pos(wake)
        arc.shader = LinearGradient(b.x, b.y, w.x, w.y, purple, orange, Shader.TileMode.CLAMP)
        val span = (wake - bed + 1440) % 1440
        canvas.drawArc(RectF(c - r, c - r, c + r, c + r), bed / 4f - 90f, span / 4f, false, arc)

        big.color = purple
        canvas.drawText("🌙 " + fmt(bed), c, c - 4 * d, big)
        big.color = orange
        canvas.drawText("☀️ " + fmt(wake), c, c + 40 * d, big)

        fun handle(p: PointF, bg: Int, stroke: Int, g: String) {
            fill.color = bg
            canvas.drawCircle(p.x, p.y, 15 * d, fill)
            ring.color = stroke
            canvas.drawCircle(p.x, p.y, 15 * d, ring)
            canvas.drawText(g, p.x, p.y + glyph.textSize / 3, glyph)
        }
        handle(b, 0xFF2C2A55.toInt(), purple, "🌙")
        handle(w, 0xFF4A3410.toInt(), orange, "☀️")
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val b = pos(bed)
                val w = pos(wake)
                val db = hypot(e.x - b.x, e.y - b.y)
                val dw = hypot(e.x - w.x, e.y - w.y)
                val slop = 36 * d
                drag = when {
                    db <= dw && db < slop -> 1
                    dw < db && dw < slop -> 2
                    else -> 0
                }
                if (drag == 0) return false
                parent?.requestDisallowInterceptTouchEvent(true)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (drag == 0) return false
                var deg = Math.toDegrees(
                    atan2((e.x - cx()).toDouble(), (cx() - e.y).toDouble())
                )
                if (deg < 0) deg += 360.0
                val m = (deg / 360.0 * 288).roundToInt() % 288 * 5 // bước 5 phút
                if (drag == 1) bed = m else wake = m
                invalidate()
                onChange?.invoke()
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                drag = 0
                return true
            }
        }
        return super.onTouchEvent(e)
    }
}

class MainActivity : Activity() {

    private var askedOverlay = false
    private var askedDnd = false
    private lateinit var perm: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }

        val p = Prefs.get(this)
        val d = resources.displayMetrics.density
        val gray = 0xFFB5B5BA.toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setBackgroundColor(Color.BLACK)
            setPadding((20 * d).toInt(), (32 * d).toInt(), (20 * d).toInt(), (20 * d).toInt())
        }

        fun tv(t: String, size: Float, color: Int) = TextView(this).apply {
            text = t
            textSize = size
            setTextColor(color)
            gravity = Gravity.CENTER
        }

        root.addView(tv("🌙  ☀️", 24f, Color.WHITE))
        root.addView(tv("Đặt lịch ngủ của bạn", 23f, Color.WHITE).apply {
            setPadding(0, (14 * d).toInt(), 0, (16 * d).toInt())
        })

        val dial = DialView(this).apply {
            bed = p.getInt("h", 22) * 60 + p.getInt("m", 0)
            wake = p.getInt("wh", 7) * 60 + p.getInt("wm", 0)
        }
        root.addView(dial, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))

        val dur = tv("", 13f, gray).apply { setPadding(0, (8 * d).toInt(), 0, 0) }
        fun refresh() {
            val s = (dial.wake - dial.bed + 1440) % 1440
            dur.text = "Thời gian ngủ: ${s / 60} giờ" + if (s % 60 > 0) " ${s % 60} phút" else ""
        }
        dial.onChange = { refresh() }
        refresh()
        root.addView(dur)

        root.addView(View(this), LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))

        root.addView(Button(this).apply {
            text = "Lưu"
            isAllCaps = false
            textSize = 16f
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                setColor(0xFF7C6CF0.toInt())
                cornerRadius = 24 * d
            }
            setPadding((44 * d).toInt(), 0, (44 * d).toInt(), 0)
            setOnClickListener {
                p.edit()
                    .putInt("h", dial.bed / 60)
                    .putInt("m", dial.bed % 60)
                    .putInt("wh", dial.wake / 60)
                    .putInt("wm", dial.wake % 60)
                    .putBoolean("enabled", true)
                    .apply()

                val t = Scheduler.schedule(this@MainActivity)
                val msg = if (t == null) {
                    "Đã lưu"
                } else {
                    "Sẽ làm tối lúc " +
                        SimpleDateFormat("HH:mm dd/MM", Locale.getDefault()).format(Date(t)) +
                        ", tự tắt lúc %02d:%02d".format(dial.wake / 60, dial.wake % 60)
                }
                Toast.makeText(this@MainActivity, msg, Toast.LENGTH_LONG).show()
            }
        }, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, (48 * d).toInt()
        ))

        val links = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, (10 * d).toInt(), 0, 0)
        }

        links.addView(tv("Thử 1 phút", 13f, gray).apply {
            setPadding((14 * d).toInt(), (8 * d).toInt(), (14 * d).toInt(), (8 * d).toInt())
            setOnClickListener {
                if (!Settings.canDrawOverlays(this@MainActivity)) {
                    Toast.makeText(
                        this@MainActivity,
                        "Cần cấp quyền hiển thị trên ứng dụng khác",
                        Toast.LENGTH_LONG
                    ).show()
                    return@setOnClickListener
                }
                startForegroundService(
                    Intent(this@MainActivity, DimService::class.java).putExtra("preview", true)
                )
            }
        })

        links.addView(tv("Tắt nhắc ngủ", 13f, gray).apply {
            setPadding((14 * d).toInt(), (8 * d).toInt(), (14 * d).toInt(), (8 * d).toInt())
            setOnClickListener {
                p.edit().putBoolean("enabled", false).apply()
                Scheduler.schedule(this@MainActivity) // huỷ báo thức
                stopService(Intent(this@MainActivity, DimService::class.java))
                Effects.restore(this@MainActivity)
                Scheduler.cancelWake(this@MainActivity)
                Toast.makeText(this@MainActivity, "Đã tắt nhắc ngủ", Toast.LENGTH_SHORT).show()
            }
        })
        root.addView(links)

        perm = tv("", 11f, 0xFF8E8E93.toInt()).apply {
            setTextIsSelectable(true)
            setPadding(0, (6 * d).toInt(), 0, 0)
        }
        root.addView(perm)

        setContentView(root)
    }

    override fun onResume() {
        super.onResume()

        perm.text = if (Effects.canWriteSecure(this)) {
            ""
        } else {
            "Chưa bật được đen trắng. Chạy 1 lần trên máy tính:\n" +
                "adb shell pm grant $packageName android.permission.WRITE_SECURE_SETTINGS"
        }

        // Tự mở lần lượt các màn hình cấp quyền (mỗi quyền hỏi 1 lần khi mở app)
        if (!Settings.canDrawOverlays(this) && !askedOverlay) {
            askedOverlay = true
            startActivity(
                Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                )
            )
        } else if (!Effects.hasDndAccess(this) && !askedDnd) {
            askedDnd = true
            startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
        }
    }
}
