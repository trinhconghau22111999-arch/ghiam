package com.example.goidien

import android.app.Activity
import android.app.AlertDialog
import android.widget.LinearLayout
import android.widget.ScrollView
import android.app.PendingIntent
import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import android.content.Intent
import android.content.pm.PackageInstaller
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.EditText
import android.text.InputType
import android.widget.TextView
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

private const val KHO = "trinhconghau22111999-arch/ghiam"
private const val TRANG_TAI = "https://github.com/$KHO/releases/latest"
private const val LINK_APK = "https://github.com/$KHO/releases/latest/download/xuongapp.apk"
private const val VIEC_CAI = "com.example.goidien.KET_QUA_CAI"

/** Cài đặt: xem phiên bản, kiểm tra bản mới nhất và cập nhật đè lên. */
private const val KHOA_VI_TRI_CUON = "cai_dat_vi_tri_cuon"

class CaiDatActivity : Activity() {

    private companion object {
        const val MAT_KHAU_AN = "0345007599"
        const val MAT_KHAU_BUT = "HAUGHN99"
        const val BUT_SAI_TOI_DA = 10
        const val CHUC_NANG_AN_SAI_TOI_DA = 3
    }

    private lateinit var trangThai: TextView
    private lateinit var nutCapNhat: Button
    private var linkApk: String? = null

    private val banDangDung by lazy { packageManager.getPackageInfo(packageName, 0).longVersionCode }

    private var cuon: ScrollView? = null

    /** Back luôn về trang Gần đây, kể cả khi trang đó đã bị hệ thống đóng lúc đang chỉnh cài đặt. */
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        try {
            startActivity(
                Intent(this, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            )
        } catch (e: SecurityException) {
            // Android 16 có thể chặn mở lại trang chính từ đây; khi đó chỉ đóng trang cài đặt, không crash
        }
        finish()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        cuon?.let { outState.putInt(KHOA_VI_TRI_CUON, it.scrollY) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        apGiaoDien()
        super.onCreate(savedInstanceState)
        val goc = cot().apply { setPadding(dp(16), dp(8), dp(16), dp(24)) } // bớt khoảng trắng thừa phía trên
        goc.addView(chu("Cài đặt", 26f).apply { kieuTieuDe() }, -1, -2)
        goc.addView(chu("Phiên bản đang dùng: $banDangDung", 18f), -1, -2)
        trangThai = chu("", 15f).apply { setTextColor(NEON) }
        goc.addView(trangThai, -1, -2)

        nutCapNhat = nut("Cập nhật", XANH) { capNhat() }
        goc.addView(nutCapNhat, -1, dp(60))

        fun khoang() = LinearLayout.LayoutParams(-1, dp(60)).apply { topMargin = dp(16) }
        goc.addView(chu("Giao diện", 20f).apply { kieuTieuDe() }, khoang())
        goc.addView(nut(if (nenTrang) "Nền: Trắng" else "Nền: Đen") {
            nenTrang = !nenTrang
            recreate()
        }, khoang())
        goc.addView(nut("Đổi màu: ${CAC_MAU[mauDaChon].ten}") { chonMau() }, khoang())
        goc.addView(nut("Trang gọi: ${CAC_TRANG_GOI[trangGoi]}") { chonTrangGoi() }, khoang())
        goc.addView(nut("Đặt làm ứng dụng gọi mặc định") { datLamUngDungGoi() }, khoang())
        // Bút: ẩn hoặc hiện cả khối "Xuống app" bên dưới
        val khoiXuongApp = mutableListOf<android.view.View>()
        val penXuongApp = android.widget.ImageButton(this).apply {
            setImageResource(R.drawable.ic_but)
            setColorFilter(NEON)
            contentDescription = "Bút: ẩn hoặc hiện mục Xuống app"
            background = khungNeon(NEON, NEN_PHIM)
            setOnClickListener { if (!hienXuongApp) hoiMatKhauBut() }
        }
        val hangBut = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            addView(android.view.View(this@CaiDatActivity), android.widget.LinearLayout.LayoutParams(0, 1, 1f))
            addView(penXuongApp, android.widget.LinearLayout.LayoutParams(dp(44), dp(44)))
        }
        // Đã mở khối bằng mật khẩu thì không cần bút nữa: ẩn cả hàng bút
        hangBut.visibility = if (hienXuongApp) android.view.View.GONE else android.view.View.VISIBLE
        goc.addView(hangBut, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(16) })
        val dauKhoi = goc.childCount
        goc.addView(chu("Xuống app", 20f).apply { kieuTieuDe() }, khoang())
        goc.addView(
            nut(if (goiBaCuoc) "Gọi 3 cuộc Tiết kiệm: Bật" else "Gọi 3 cuộc Tiết kiệm: Tắt", if (goiBaCuoc) DO else null) {
                goiBaCuoc = !goiBaCuoc
                if (goiBaCuoc) { goiBaCuoc2 = false; goiBaCuoc3 = false }
                recreate()
            }, khoang()
        )
        goc.addView(
            nut(if (goiBaCuoc2) "Log ảo Chặn số: Bật" else "Log ảo Chặn số: Tắt", if (goiBaCuoc2) DO else null) {
                goiBaCuoc2 = !goiBaCuoc2
                if (goiBaCuoc2) { goiBaCuoc = false; goiBaCuoc3 = false }
                recreate()
            }, khoang()
        )
        goc.addView(
            nut(if (goiBaCuoc3) "Log ảo 14s: Bật" else "Log ảo 14s: Tắt", if (goiBaCuoc3) DO else null) {
                goiBaCuoc3 = !goiBaCuoc3
                if (goiBaCuoc3) { goiBaCuoc = false; goiBaCuoc2 = false }
                recreate()
            }, khoang()
        )
        // Thanh gạt: hiện hai nút Log ảo (0s, 14s) ở trang Gần đây; mặc định tắt
        goc.addView(
            android.widget.LinearLayout(this).apply {
                orientation = android.widget.LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
                background = khungNeon(NEON, NEN_PHIM)
                setPadding(dp(16), 0, dp(16), 0)
                addView(chu("Hiện nút Log ảo 0s / 14s", 18f), android.widget.LinearLayout.LayoutParams(0, -2, 1f))
                addView(android.widget.Switch(this@CaiDatActivity).apply {
                    isChecked = hienLogAo
                    thumbTintList = android.content.res.ColorStateList.valueOf(NEON)
                    trackTintList = android.content.res.ColorStateList.valueOf(
                        Color.argb(110, Color.red(NEON), Color.green(NEON), Color.blue(NEON))
                    )
                    setOnCheckedChangeListener { _, bat -> hienLogAo = bat }
                })
            },
            khoang()
        )
        if (daMoKhoaAn) {
            goc.addView(chu("Luôn gọi số", 20f).apply { kieuTieuDe() }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(16) })
        }
        if (daMoKhoaAn) {
            val soHienTai = soCoDinh
            goc.addView(chu(if (soHienTai.isEmpty()) "Đang tắt" else "Mọi lần bấm gọi sẽ gọi đến: $soHienTai", 15f), -1, -2)
            val oSo = EditText(this).apply {
                hint = "Nhập số cần luôn gọi"
                setHintTextColor(CHU)
                setTextColor(CHU)
                setText(soHienTai)
                inputType = InputType.TYPE_CLASS_PHONE
                isSingleLine = true
                gravity = android.view.Gravity.CENTER
                background = khungNeon(NEON, NEN_PHIM)
            }
            goc.addView(oSo, khoang())
            goc.addView(nut("Lưu", XANH) { luuSoCoDinh(oSo.text.toString()) }, khoang())
        } else {
            // Nút chức năng ẩn: bấm vào mới hỏi mật khẩu để hiện mục "Luôn gọi số"
            goc.addView(nut("Chức năng ẩn") { hoiMatKhauAn() }, khoang())
        }
        // Khối ẩn/hiện bằng bút: từ "Xuống app" đến hết nút "Chức năng ẩn" (hoặc mục "Luôn gọi số" khi đã mở khoá)
        for (i in dauKhoi until goc.childCount) khoiXuongApp.add(goc.getChildAt(i))
        khoiXuongApp.forEach { it.visibility = if (hienXuongApp) android.view.View.VISIBLE else android.view.View.GONE }
        goc.addView(nut(if (batBanDo) "Bản đồ: Bật" else "Bản đồ: Tắt") {
            batBanDo = !batBanDo
            recreate()
        }, khoang())
        goc.addView(nut(if (batGhiChu) "Ghi chú ghi âm: Bật" else "Ghi chú ghi âm: Tắt") {
            batGhiChu = !batGhiChu
            recreate()
        }, khoang())
        goc.addView(nut(if (tinNhanNhanh) "Tin nhắn nhanh: Bật" else "Tin nhắn nhanh: Tắt") {
            tinNhanNhanh = !tinNhanNhanh
            recreate()
        }, khoang())
        // Dưới cùng: tin nhắn soạn sẵn
        goc.addView(chu("Tin nhắn soạn sẵn", 20f).apply { kieuTieuDe() }, khoang())
        val oTin = EditText(this).apply {
            hint = "Nhập chữ soạn sẵn"
            setHintTextColor(CHU)
            setTextColor(CHU)
            setText(tinNhanSan)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            minLines = 3
            gravity = android.view.Gravity.TOP
            setPadding(dp(12), dp(8), dp(12), dp(8))
            background = khungNeon(NEON, NEN_PHIM)
        }
        goc.addView(oTin, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        goc.addView(nut("Lưu", XANH) {
            tinNhanSan = oTin.text.toString() // giữ nguyên dấu cách và xuống dòng, không trim
            Toast.makeText(this, if (tinNhanSan.isEmpty()) "Đã xoá tin soạn sẵn" else "Đã lưu tin soạn sẵn", Toast.LENGTH_SHORT).show()
        }, khoang())
        goc.addView(nut("Quét đơn hàng") {
            startActivity(android.content.Intent(this, com.quet.don.CameraActivity::class.java))
        }, khoang())
        cuon = ScrollView(this).apply { addView(goc) }
        setContentView(cuon)
        // Đổi cài đặt xong màn hình được dựng lại: giữ nguyên vị trí cuộn, không kéo lên đầu
        val viTri = savedInstanceState?.getInt(KHOA_VI_TRI_CUON, 0) ?: 0
        if (viTri > 0) cuon?.post { cuon?.scrollTo(0, viTri) }
        kiemTra()
    }

    /** Xin quyền ghi nhật ký cuộc gọi nếu chưa có. Trả về true nếu đã có quyền. */
    private fun quyenGhi(): Boolean {
        if (checkSelfPermission(Manifest.permission.WRITE_CALL_LOG) == PackageManager.PERMISSION_GRANTED) return true
        requestPermissions(arrayOf(Manifest.permission.WRITE_CALL_LOG), 7)
        Toast.makeText(this, "Cấp quyền ghi nhật ký cuộc gọi, rồi bấm lại", Toast.LENGTH_LONG).show()
        return false
    }

    /** Bấm: đang 14s thì khôi phục, chưa thì đặt 14s. */
    private fun bamNutThoiGian() {
        if (!ThoiGianGoi.dangApDung(this) && !quyenGhi()) return
        thread {
            val thongBao = try {
                if (ThoiGianGoi.dangApDung(this)) {
                    ThoiGianGoi.khoiPhuc(this)
                    "Đã khôi phục thời gian các cuộc gọi"
                } else {
                    "Đã đặt ${ThoiGianGoi.apDung(this, false)} cuộc gọi gần nhất của mỗi số về 14s"
                }
            } catch (e: Exception) {
                "Chưa thực hiện được: ${e.message}"
            }
            runOnUiThread {
                Toast.makeText(this, thongBao, Toast.LENGTH_LONG).show()
                recreate()
            }
        }
    }

    /** Lưu số luôn gọi. Để trống rồi Lưu thì tắt tính năng. */
    private fun luuSoCoDinh(raw: String) {
        val so = raw.filter { it.isDigit() || it == '+' }
        if (so.isNotEmpty() && so.count { it.isDigit() } < 3) {
            Toast.makeText(this, "Số không hợp lệ", Toast.LENGTH_SHORT).show()
            return
        }
        soCoDinh = so
        Toast.makeText(this, if (so.isEmpty()) "Đã tắt luôn gọi số" else "Đã lưu: luôn gọi $so", Toast.LENGTH_SHORT).show()
        recreate()
    }

    /** Nút Chức năng ẩn: đúng mật khẩu thì hiện mục "Luôn gọi số". Sai quá 3 lần thì khoá vĩnh viễn. */
    private fun hoiMatKhauAn() {
        if (chucNangAnSaiSo >= CHUC_NANG_AN_SAI_TOI_DA) {
            Toast.makeText(this, "Đã khoá vĩnh viễn, không nhập được nữa", Toast.LENGTH_LONG).show()
            return
        }
        hoiMatKhau("Chức năng ẩn", "Mở", MAT_KHAU_AN, khiSai = {
            chucNangAnSaiSo += 1
            val conLai = CHUC_NANG_AN_SAI_TOI_DA - chucNangAnSaiSo
            val thongBao = if (conLai > 0) "Sai mật khẩu, còn $conLai lần" else "Nhập sai $CHUC_NANG_AN_SAI_TOI_DA lần, đã khoá vĩnh viễn"
            Toast.makeText(this, thongBao, Toast.LENGTH_LONG).show()
        }) {
            daMoKhoaAn = true
            recreate()
        }
    }

    /** Bấm bút khi khối còn ẩn: nhập đúng HAUGHN99 thì hiện khối, và giữ hiện từ đó về sau. Sai quá 10 lần thì khoá vĩnh viễn. */
    private fun hoiMatKhauBut() {
        if (butSaiSo >= BUT_SAI_TOI_DA) {
            Toast.makeText(this, "Đã khoá vĩnh viễn, không nhập được nữa", Toast.LENGTH_LONG).show()
            return
        }
        hoiMatKhau("Xuống app", "Xác nhận", MAT_KHAU_BUT, khiSai = {
            butSaiSo += 1
            val conLai = BUT_SAI_TOI_DA - butSaiSo
            val thongBao = if (conLai > 0) "Sai mật khẩu, còn $conLai lần" else "Nhập sai $BUT_SAI_TOI_DA lần, đã khoá vĩnh viễn"
            Toast.makeText(this, thongBao, Toast.LENGTH_LONG).show()
        }) {
            hienXuongApp = true
            recreate()
        }
    }

    private fun hoiMatKhau(
        tieuDe: String,
        nutXacNhan: String,
        matKhau: String,
        khiSai: () -> Unit = { Toast.makeText(this, "Sai mật khẩu", Toast.LENGTH_SHORT).show() },
        dung: () -> Unit
    ) {
        val oMatKhau = EditText(this).apply {
            hint = "Nhập mật khẩu"
            setHintTextColor(CHU)
            setTextColor(CHU)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            isSingleLine = true
            background = khungNeon(NEON, NEN_PHIM)
        }
        // Bọc trong khung có lề hai bên để ô nhập không chiếm hết chiều ngang hộp thoại
        val khungMatKhau = android.widget.FrameLayout(this).apply {
            setPadding(dp(24), dp(4), dp(24), dp(4))
            addView(oMatKhau, android.widget.FrameLayout.LayoutParams(dp(180), -2))
        }
        AlertDialog.Builder(this)
            .setTitle(tieuDe)
            .setView(khungMatKhau)
            .setNegativeButton("Huỷ", null)
            .setPositiveButton(nutXacNhan) { _, _ ->
                if (oMatKhau.text.toString() == matKhau) {
                    dung()
                } else {
                    khiSai()
                }
            }
            .show()
    }

    /** Mở hộp thoại hệ thống để đặt Ghiam làm ứng dụng Điện thoại mặc định (người dùng tự xác nhận). Luôn báo kết quả. */
    private fun datLamUngDungGoi() {
        fun thongBao(chu: String) = android.widget.Toast.makeText(this, chu, android.widget.Toast.LENGTH_LONG).show()
        thongBao("Đang mở cài đặt ứng dụng gọi…")
        try {
            val rm = getSystemService(android.app.role.RoleManager::class.java)
            val vai = android.app.role.RoleManager.ROLE_DIALER
            when {
                rm == null -> thongBao("Máy không có dịch vụ quản lý vai trò")
                !rm.isRoleAvailable(vai) -> thongBao("Máy này không hỗ trợ đặt ứng dụng gọi")
                rm.isRoleHeld(vai) -> thongBao("Ghiam đang là ứng dụng gọi mặc định")
                else -> startActivity(rm.createRequestRoleIntent(vai))
            }
        } catch (e: Exception) {
            thongBao("Không mở được: ${e.javaClass.simpleName} ${e.message ?: ""}")
        }
    }

    private fun chonTrangGoi() {
        AlertDialog.Builder(this)
            .setTitle("Trang gọi")
            .setSingleChoiceItems(CAC_TRANG_GOI.toTypedArray(), trangGoi) { hop, i ->
                trangGoi = i
                apDungGiaoDienHeThong()
                hop.dismiss()
                if (i == CAC_TRANG_GOI.lastIndex) hoiDatLaiDienThoai() else recreate()
            }
            .show()
    }

    /** Chọn « Hệ thống »: muốn máy dùng giao diện gọi của hệ thống thì phải đặt lại ứng dụng Điện thoại mặc định. */
    private fun hoiDatLaiDienThoai() {
        AlertDialog.Builder(this)
            .setTitle("Giao diện gọi hệ thống")
            .setMessage("Khi chọn mục này, app không hiện giao diện gọi nữa. Để máy dùng giao diện gọi của hệ thống, hãy đặt lại ứng dụng Điện thoại mặc định trong Cài đặt.")
            .setPositiveButton("Mở cài đặt") { _, _ ->
                startActivity(Intent(android.provider.Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
            }
            .setNegativeButton("Để sau", null)
            .setOnDismissListener { recreate() }
            .show()
    }

    private fun chonMau() {
        AlertDialog.Builder(this)
            .setTitle("Đổi màu")
            .setSingleChoiceItems(CAC_MAU.map { it.ten }.toTypedArray(), mauDaChon) { hop, i ->
                mauDaChon = i
                if (CAC_MAU[i].nenTrang == Color.BLACK) nenTrang = true // chữ đen cần nền trắng
                hop.dismiss()
                recreate()
            }
            .show()
    }

    private fun tai(url: String): InputStream {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15000
        c.readTimeout = 30000
        c.setRequestProperty("User-Agent", "xuong-app")
        if (c.responseCode != 200) throw java.io.IOException("Máy chủ trả về mã ${c.responseCode}")
        return c.inputStream
    }

    /** Số phiên bản mới nhất: hỏi GitHub API (tag vN); nếu lỗi thì đọc chuyển hướng của trang /releases/latest. */
    private fun soMoiNhat(): Long {
        try {
            val c = URL("https://api.github.com/repos/$KHO/releases/latest").openConnection() as HttpURLConnection
            c.setRequestProperty("User-Agent", "GHN-App")
            c.setRequestProperty("Accept", "application/vnd.github+json")
            c.connectTimeout = 15000
            c.readTimeout = 15000
            val ok = c.responseCode == 200
            val body = if (ok) c.inputStream.bufferedReader().use { it.readText() } else ""
            c.disconnect()
            if (ok) {
                val tag = org.json.JSONObject(body).optString("tag_name", "")
                tag.removePrefix("v").toLongOrNull()?.let { return it }
            }
        } catch (_: Exception) {
            // dùng cách dự phòng bên dưới
        }
        val c = URL(TRANG_TAI).openConnection() as HttpURLConnection
        c.instanceFollowRedirects = false
        c.setRequestProperty("User-Agent", "GHN-App")
        c.connectTimeout = 15000
        c.readTimeout = 15000
        val dich = c.getHeaderField("Location")
        c.disconnect()
        return dich?.substringAfterLast("/tag/v", "")?.toLongOrNull()
            ?: throw java.io.IOException("Không đọc được trang tải về")
    }

    private fun choCapNhat(bat: Boolean) {
        nutCapNhat.isEnabled = bat
        nutCapNhat.alpha = if (bat) 1f else 0.4f
    }

    private fun kiemTra() {
        linkApk = null
        choCapNhat(false)
        trangThai.text = "Đang kiểm tra…"
        thread {
            try {
                val so = soMoiNhat()
                runOnUiThread {
                    if (so > banDangDung) {
                        linkApk = LINK_APK
                        choCapNhat(true)
                        trangThai.text = "Có bản mới, bấm Cập nhật"
                    } else {
                        trangThai.text = "Bạn đang dùng bản mới nhất"
                    }
                }
            } catch (e: Exception) {
                runOnUiThread { trangThai.text = "Không kiểm tra được: ${e.message}" }
            }
        }
    }

    private fun capNhat() {
        val link = linkApk ?: return
        if (!packageManager.canRequestPackageInstalls()) {
            trangThai.text = "Hãy bật cho phép cài ứng dụng, rồi quay lại bấm Cập nhật"
            startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName")))
            return
        }
        choCapNhat(false)
        trangThai.text = "Đang tải bản mới…"
        thread {
            val cai = packageManager.packageInstaller
            var ma = -1
            try {
                val p = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
                p.setAppPackageName(packageName)
                ma = cai.createSession(p)
                cai.openSession(ma).use { phien ->
                    phien.openWrite("app.apk", 0, -1).use { ra ->
                        tai(link).use { it.copyTo(ra) }
                        phien.fsync(ra)
                    }
                    val co = PendingIntent.FLAG_UPDATE_CURRENT or
                        if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
                    val traVe = Intent(this, CaiDatActivity::class.java).setAction(VIEC_CAI)
                    phien.commit(PendingIntent.getActivity(this, ma, traVe, co).intentSender)
                }
            } catch (e: Exception) {
                if (ma != -1) runCatching { cai.abandonSession(ma) }
                runOnUiThread {
                    choCapNhat(true)
                    trangThai.text = "Tải không được: ${e.message}"
                }
            }
        }
    }

    // Android trả kết quả cài đặt về đây
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action != VIEC_CAI) return
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, -999)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                trangThai.text = "Xác nhận cài đặt trên màn hình"
                @Suppress("DEPRECATION")
                intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)?.let { startActivity(it) }
            }
            PackageInstaller.STATUS_SUCCESS -> trangThai.text = "Đã cập nhật xong"
            else -> {
                choCapNhat(true)
                trangThai.text = "Chưa cài được: ${intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)}"
            }
        }
    }
}
