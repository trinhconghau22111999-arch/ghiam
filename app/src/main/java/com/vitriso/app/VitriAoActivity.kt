package com.vitriso.app

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.android.gms.location.LocationServices
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker

/** Trang vị trí ảo: chọn điểm trên bản đồ rồi bật giả vị trí GPS (học theo app Giả Vị Trí). */
class VitriAoActivity : AppCompatActivity() {

    companion object {
        const val LAT = "lat"
        const val LNG = "lng"
        private const val PREFS = "vitriao"
        private const val MAC_DINH_LAT = 10.7769
        private const val MAC_DINH_LNG = 106.7009
    }

    private lateinit var map: MapView
    private lateinit var marker: Marker
    private lateinit var nutBatTat: Button
    private var daChon = false // người dùng đã tự chọn điểm trong phiên này

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Configuration.getInstance().userAgentValue =
            "TroLyGHN/1.0 (+https://github.com/trinhconghau22111999-arch/GHN_full)"

        val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
        val luuLat = prefs.getString("lat", null)?.toDoubleOrNull()
        val luuLng = prefs.getString("lng", null)?.toDoubleOrNull()
        val coLuu = luuLat != null && luuLng != null
        // Đã có điểm được chọn trước đó thì dùng lại; chưa có thì tạm hiện tâm bản đồ rồi lấy vị trí thật
        val lat = luuLat ?: intent.getDoubleExtra(LAT, Double.NaN).takeIf { !it.isNaN() } ?: MAC_DINH_LAT
        val lng = luuLng ?: intent.getDoubleExtra(LNG, Double.NaN).takeIf { !it.isNaN() } ?: MAC_DINH_LNG
        val start = GeoPoint(lat, lng)

        map = MapView(this).apply {
            setMultiTouchControls(true)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            controller.setZoom(15.0)
            controller.setCenter(start)
        }
        marker = Marker(map).apply { setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM) }
        map.overlays.add(MapEventsOverlay(object : MapEventsReceiver {
            override fun singleTapConfirmedHelper(p: GeoPoint): Boolean { chonVaLuu(p); return true }
            override fun longPressHelper(p: GeoPoint) = false
        }))
        map.overlays.add(marker)
        chon(start)
        if (!coLuu) layViTriThat()

        fun nut(text: String, action: () -> Unit) = Button(this).apply {
            this.text = text
            isAllCaps = false
            setOnClickListener { action() }
        }

        val nutViTri = Button(this).apply {
            foreground = getDrawable(com.example.goidien.R.drawable.ic_vi_tri) // biểu tượng tâm ngắm
            foregroundGravity = Gravity.CENTER
            contentDescription = "Về vị trí đang đặt"
            // Nền đặc (không dùng nền mặc định có viền inset) để cao đúng bằng nút bật/tắt
            setBackgroundColor(0xFFD6D6D6.toInt())
            setPadding(0, 0, 0, 0)
            minWidth = 0
            minHeight = 0
            setOnClickListener { veViTri() }
        }

        nutBatTat = nut("") { batTat() }
        // Hàng nút: bật/tắt thu gọn về bên trái, nút định vị nằm bên phải
        val hangNut = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        hangNut.addView(nutBatTat, LinearLayout.LayoutParams(0, dp(52), 1f))
        hangNut.addView(nutViTri, LinearLayout.LayoutParams(dp(52), dp(52)).apply { leftMargin = dp(6) })

        val duoi = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8), dp(8), dp(8), dp(8))
        }
        duoi.addView(hangNut, LinearLayout.LayoutParams(-1, -2))
        duoi.addView(
            nut("Mở Tùy chọn nhà phát triển") { moTuyChonNhaPhatTrien() },
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) }
        )

        val goc = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        goc.addView(map, LinearLayout.LayoutParams(-1, 0, 1f))
        goc.addView(duoi, LinearLayout.LayoutParams(-1, -2))
        setContentView(goc)
        capNhatNut()
    }

    /** Người dùng chọn một điểm: ghi nhớ làm vị trí ảo; nếu đang bật thì đổi ngay sang điểm mới. */
    private fun chonVaLuu(p: GeoPoint) {
        daChon = true
        chon(p)
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
            .putString("lat", p.latitude.toString())
            .putString("lng", p.longitude.toString())
            .apply()
        if (VitriAoService.active) {
            startForegroundService(
                Intent(this, VitriAoService::class.java)
                    .putExtra("lat", p.latitude)
                    .putExtra("lng", p.longitude)
            )
        }
    }

    /** Lần đầu chưa có điểm đã chọn: lấy vị trí thật hiện tại làm vị trí ảo ban đầu và ghi nhớ. */
    @SuppressLint("MissingPermission")
    private fun layViTriThat() {
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION), 3
            )
            return
        }
        LocationServices.getFusedLocationProviderClient(this).lastLocation
            .addOnSuccessListener { loc ->
                // Chỉ dùng vị trí thật nếu người dùng chưa tự chọn điểm nào trong lúc chờ
                if (loc != null && !daChon) {
                    val p = GeoPoint(loc.latitude, loc.longitude)
                    chonVaLuu(p)
                    map.controller.animateTo(p)
                }
            }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 3 && grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            layViTriThat()
        }
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun chon(p: GeoPoint) {
        marker.position = p
        map.invalidate()
    }

    private fun batTat() {
        if (VitriAoService.active) {
            stopService(Intent(this, VitriAoService::class.java))
            nutBatTat.postDelayed({ capNhatNut() }, 300)
        } else {
            batDau()
        }
    }

    /** Về vị trí đang đặt: VT Ảo đang bật thì về điểm ảo đang chạy; đang tắt thì lấy vị trí thật hiện tại. */
    @SuppressLint("MissingPermission")
    private fun veViTri() {
        if (VitriAoService.active) {
            val pr = getSharedPreferences(PREFS, MODE_PRIVATE)
            val lat = pr.getString("lat", null)?.toDoubleOrNull()
            val lng = pr.getString("lng", null)?.toDoubleOrNull()
            if (lat != null && lng != null) diDen(GeoPoint(lat, lng))
            return
        }
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION), 2
            )
            toast("Cấp quyền vị trí rồi bấm lại")
            return
        }
        LocationServices.getFusedLocationProviderClient(this).lastLocation
            .addOnSuccessListener { loc ->
                if (loc != null) {
                    val p = GeoPoint(loc.latitude, loc.longitude)
                    chonVaLuu(p)
                    map.controller.animateTo(p)
                }
                else toast("Chưa có vị trí hiện tại, hãy bật GPS")
            }
    }

    private fun diDen(p: GeoPoint) {
        chon(p)
        map.controller.animateTo(p)
    }

    private fun batDau() {
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            val quyen = mutableListOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION,
                Manifest.permission.POST_NOTIFICATIONS
            )
            requestPermissions(quyen.toTypedArray(), 1)
            toast("Cấp quyền xong hãy bấm lại")
            return
        }
        val p = GeoPoint(marker.position.latitude, marker.position.longitude)
        map.controller.animateTo(p)
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
            .putString("lat", p.latitude.toString())
            .putString("lng", p.longitude.toString())
            .apply()
        val i = Intent(this, VitriAoService::class.java)
            .putExtra("lat", p.latitude)
            .putExtra("lng", p.longitude)
        startForegroundService(i)
        nutBatTat.postDelayed({ capNhatNut() }, 300)
    }

    private fun capNhatNut() {
        val bat = VitriAoService.active
        nutBatTat.text = if (bat) "Đang mở" else "Đang tắt"
        nutBatTat.setBackgroundColor(if (bat) 0xFF2E7D32.toInt() else 0xFFD32F2F.toInt()) // ON xanh lá, OFF đỏ
        nutBatTat.setTextColor(0xFFFFFFFF.toInt())
    }

    private fun moTuyChonNhaPhatTrien() {
        try {
            startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS))
        } catch (e: Exception) {
            toast("Hãy bật Tùy chọn nhà phát triển trước")
        }
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()

    override fun onResume() {
        super.onResume()
        map.onResume()
        capNhatNut()
    }

    override fun onPause() {
        super.onPause()
        map.onPause()
    }
}
