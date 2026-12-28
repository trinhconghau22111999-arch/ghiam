package com.example.goidien

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.SystemClock
import android.provider.Settings
import android.telecom.Call
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.Chronometer
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs

/** Nút "Kết thúc" trên thông báo. */
class KetThucReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        CuocGoiService.cuocGoi?.disconnect()
    }
}

/** Thanh nổi đầu màn hình khi rời trang gọi: chạm để quay lại, hoặc kết thúc luôn. */
class ThanhNoi(private val ctx: Context) {

    private var thanh: View? = null
    private var anCuoc: Call? = null // cuộc đã bị vuốt ẩn: không hiện lại cho đến khi cuộc khác

    fun an() {
        thanh?.let { ctx.getSystemService(WindowManager::class.java).removeView(it) }
        thanh = null
    }

    fun hien(call: Call) {
        if (call === anCuoc) return // đã vuốt ẩn cho cuộc này
        an() // vẽ lại theo trạng thái mới
        if (!Settings.canDrawOverlays(ctx)) return

        fun chuTrang(s: String, co: Float): TextView = ctx.chu(s, co).apply {
            setTextColor(Color.WHITE)
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
            setPadding(0, 0, 0, 0)
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }

        val so = CuocGoiService.soHien(call)
        val ten = so?.let { ctx.timTenDanhBa(it).firstOrNull() } ?: so ?: "Số ẩn"
        val thongTin = ctx.cot().apply {
            addView(chuTrang(ten, 17f))
            if (call.state == Call.STATE_ACTIVE && call.details.connectTimeMillis > 0) {
                addView(Chronometer(ctx).apply {
                    base = SystemClock.elapsedRealtime() -
                        (System.currentTimeMillis() - call.details.connectTimeMillis)
                    textSize = 13f
                    setTextColor(Color.WHITE)
                    format = "%s • Chạm để quay lại"
                    start()
                })
            } else {
                addView(chuTrang("Đang gọi • Chạm để quay lại", 13f))
            }
        }
        val ketThuc = chuTrang("Kết thúc", 15f).apply {
            setPadding(ctx.dp(14), ctx.dp(8), ctx.dp(14), ctx.dp(8))
            background = GradientDrawable().apply {
                setColor(DO)
                cornerRadius = ctx.dp(20).toFloat()
            }
            setOnClickListener { call.disconnect() }
        }
        val moi = ctx.hang().apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(ctx.dp(16), ctx.dp(10), ctx.dp(10), ctx.dp(10))
            background = GradientDrawable().apply {
                setColor(Color.rgb(0, 121, 107))
                cornerRadius = ctx.dp(16).toFloat()
            }
            addView(thongTin, LinearLayout.LayoutParams(0, -2, 1f))
            addView(ketThuc, LinearLayout.LayoutParams(-2, -2))
            setOnClickListener {
                ctx.startActivity(
                    Intent(ctx, GoiActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
        // Vuốt ngang trên thanh để ẩn; chạm ngắn vẫn là quay lại trang gọi
        val nguongCham = ViewConfiguration.get(ctx).scaledTouchSlop
        var xDau = 0f
        var yDau = 0f
        var dangVuot = false
        moi.setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    xDau = e.rawX
                    yDau = e.rawY
                    dangVuot = false
                    false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - xDau
                    val dy = e.rawY - yDau
                    if (!dangVuot && abs(dx) > nguongCham && abs(dx) > abs(dy) * 2) dangVuot = true
                    if (dangVuot) v.translationX = dx
                    dangVuot
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (!dangVuot) return@setOnTouchListener false
                    dangVuot = false
                    val dich = v.translationX
                    if (e.actionMasked == MotionEvent.ACTION_UP && abs(dich) > v.width / 3f) {
                        anCuoc = call
                        val ra = if (dich < 0) -v.width.toFloat() else v.width.toFloat()
                        v.animate().translationX(ra).setDuration(150).withEndAction { an() }.start()
                    } else {
                        v.animate().translationX(0f).setDuration(150).start()
                    }
                    true
                }
                else -> false
            }
        }
        val viTri = WindowManager.LayoutParams(
            -1, -2,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP }
        ctx.getSystemService(WindowManager::class.java).addView(moi, viTri)
        thanh = moi
    }
}
