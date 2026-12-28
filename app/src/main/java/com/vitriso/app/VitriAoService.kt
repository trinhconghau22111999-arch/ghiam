package com.vitriso.app

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.location.Location
import android.location.LocationManager
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.Process
import android.os.SystemClock
import android.widget.Toast
import com.google.android.gms.location.LocationServices

/** Giả vị trí liên tục (port từ MockService của app Giả Vị Trí). Cần chọn app này làm ứng dụng vị trí mô phỏng. */
@SuppressLint("MissingPermission")
class VitriAoService : Service() {

    companion object {
        @Volatile var active = false
        private const val KENH = "vitriao"
        private const val ID_THONG_BAO = 77
    }

    private val thread = HandlerThread("vitriao", Process.THREAD_PRIORITY_FOREGROUND).apply { start() }
    private val handler by lazy { Handler(thread.looper) }
    private val main = Handler(Looper.getMainLooper())
    private val lock = Any()
    private var running = false
    private var next = 0L
    private var wakeLock: PowerManager.WakeLock? = null
    private val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
    private val manager by lazy { getSystemService(LOCATION_SERVICE) as LocationManager }
    private val fused by lazy { LocationServices.getFusedLocationProviderClient(this) }
    @Volatile private var lat = 0.0
    @Volatile private var lng = 0.0

    private val tick = object : Runnable {
        override fun run() {
            synchronized(lock) {
                if (!running) return
                try {
                    providers.forEach { manager.setTestProviderLocation(it, viTri(it)) }
                    fused.setMockLocation(viTri("fused"))
                    // Lịch cố định 50ms, không cộng dồn độ trễ
                    next = maxOf(next + 50, SystemClock.uptimeMillis())
                    handler.postAtTime(this, next)
                } catch (e: Exception) {
                    running = false
                    main.post { loi() }
                }
            }
        }
    }

    private fun viTri(ten: String) = Location(ten).apply {
        latitude = lat
        longitude = lng
        accuracy = 5f
        time = System.currentTimeMillis()
        elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null) { stopSelf(); return START_NOT_STICKY }
        synchronized(lock) { running = false }
        lat = intent.getDoubleExtra("lat", 0.0)
        lng = intent.getDoubleExtra("lng", 0.0)
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(KENH, "Giả vị trí", NotificationManager.IMPORTANCE_LOW)
        )
        val thongBao = Notification.Builder(this, KENH)
            .setContentTitle("Đang giả vị trí")
            .setContentText("$lat, $lng")
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .build()
        startForeground(ID_THONG_BAO, thongBao)
        handler.removeCallbacks(tick)
        try {
            providers.forEach {
                try { manager.removeTestProvider(it) } catch (e: IllegalArgumentException) {}
                manager.addTestProvider(it, false, false, false, false, true, true, true, 1, 1)
                manager.setTestProviderEnabled(it, true)
            }
            fused.setMockMode(true)
            if (wakeLock == null) {
                wakeLock = (getSystemService(POWER_SERVICE) as PowerManager)
                    .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "vitriso:vitriao")
                    .apply { acquire() }
            }
            synchronized(lock) { running = true; next = SystemClock.uptimeMillis() }
            active = true
            handler.post(tick)
            Toast.makeText(this, "Đã bắt đầu giả vị trí", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            loi()
        }
        return START_REDELIVER_INTENT
    }

    private fun loi() {
        Toast.makeText(this, "Hãy chọn app này ở mục 'Ứng dụng vị trí mô phỏng'", Toast.LENGTH_LONG).show()
        stopSelf()
    }

    override fun onDestroy() {
        active = false
        synchronized(lock) { running = false }
        handler.removeCallbacks(tick)
        thread.quitSafely()
        wakeLock?.let { if (it.isHeld) it.release() }
        try { fused.setMockMode(false) } catch (e: Exception) {}
        providers.forEach { try { manager.removeTestProvider(it) } catch (e: Exception) {} }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
