package com.example.goidien

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.format.DateUtils
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.io.File

/** Ghi chú bằng giọng nói cho từng số (vd: đọc lại địa chỉ nhà); mỗi số giữ được nhiều bản. */
var Context.batGhiChu: Boolean
    get() = getSharedPreferences("xuong_app", Context.MODE_PRIVATE).getBoolean("bat_ghi_chu", false)
    set(v) = getSharedPreferences("xuong_app", Context.MODE_PRIVATE).edit().putBoolean("bat_ghi_chu", v).apply()

fun khoaGhiChu(so: String): String {
    val s = so.filter { it.isDigit() || it == '+' }
    return if (s.startsWith("+84")) "0" + s.substring(3) else s
}

private fun Context.thuMucGhiChu() = File(filesDir, "ghi_chu")

/** Bản đầu là "số.m4a" (giữ nguyên bản ghi cũ), các bản sau là "số_2.m4a", "số_3.m4a"... */
private fun Context.dsGhiChu(so: String): List<Pair<Int, File>> {
    val khoa = khoaGhiChu(so)
    if (khoa.isEmpty()) return emptyList()
    val mau = Regex(Regex.escape(khoa) + "(?:_(\\d+))?\\.m4a")
    return thuMucGhiChu().listFiles().orEmpty().mapNotNull { f ->
        mau.matchEntire(f.name)?.let { (it.groupValues[1].toIntOrNull() ?: 1) to f }
    }.sortedBy { it.first }
}

private fun Context.tepMoi(so: String): File {
    val stt = (dsGhiChu(so).lastOrNull()?.first ?: 0) + 1
    val duoi = if (stt == 1) "" else "_$stt"
    return File(thuMucGhiChu(), "${khoaGhiChu(so)}$duoi.m4a")
}

fun Context.coGhiChu(so: String) = dsGhiChu(so).isNotEmpty()

fun quyenAm(): String =
    if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE

/** 9 số cuối của một chuỗi số điện thoại: 0965257030 và 84965257030 đều cho 965257030. */
fun so9(chuoi: String): String = chuoi.filter { it.isDigit() }.takeLast(9)

/** Các dãy 9–12 chữ số trong đường dẫn hoặc tên file; lấy 9 số cuối làm khoá để khớp với số trong danh bạ. */
private val mauDaySo = Regex("(?<!\\d)\\d{9,12}(?!\\d)")

private fun soTrong(chuoi: String): Set<String> =
    mauDaySo.findAll(chuoi).map { it.value.takeLast(9) }.toSet()

/** Một bản ghi cuộc gọi của máy, thuộc số [so]. */
data class BanGhiCuocGoi(val id: Long, val keys: Set<String>, val ten: String, val thoiGian: Long)

/** Quét mọi bản ghi cuộc gọi của máy (các hãng lưu ở thư mục khác nhau): file nằm trong thư mục có "call" hoặc "record" và có số trong đường dẫn hoặc tên. */
fun Context.quetBanGhiCuocGoi(): List<BanGhiCuocGoi> {
    val uri = android.provider.MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
    val cot = arrayOf(
        android.provider.MediaStore.Audio.Media._ID,
        android.provider.MediaStore.Audio.Media.DISPLAY_NAME,
        android.provider.MediaStore.Audio.Media.DATE_TAKEN,
        android.provider.MediaStore.Audio.Media.DATE_MODIFIED,
        android.provider.MediaStore.Audio.Media.RELATIVE_PATH,
    )
    val ketQua = mutableListOf<BanGhiCuocGoi>()
    contentResolver.query(
        uri, cot,
        "LOWER(${android.provider.MediaStore.Audio.Media.RELATIVE_PATH}) LIKE '%call%' OR LOWER(${android.provider.MediaStore.Audio.Media.RELATIVE_PATH}) LIKE '%record%'",
        null, null
    )?.use { c ->
        while (c.moveToNext()) {
            val id = c.getLong(0)
            val ten = c.getString(1) ?: continue
            val taken = c.getLong(2)
            val modified = c.getLong(3) * 1000L
            val duong = c.getString(4).orEmpty()
            // Tên file dạng "Tên-yyyyMMddHHmmss.aac" có sẵn giờ ghi thật: ưu tiên giờ đó
            val gioTrongTen = Regex("(?<!\\d)(20\\d{12})(?!\\d)").find(ten)?.value?.let {
                try { java.text.SimpleDateFormat("yyyyMMddHHmmss", java.util.Locale.US).parse(it)?.time ?: 0L } catch (e: Exception) { 0L }
            } ?: 0L
            val thoiGian = if (gioTrongTen > 0L) gioTrongTen else if (taken > 0L) taken else modified
            if (thoiGian <= 0L) continue
            ketQua.add(BanGhiCuocGoi(id, soTrong(duong) + soTrong(ten), ten, thoiGian))
        }
    }
    return ketQua
}

/** Danh bạ: (số, tên) của mọi số điện thoại. */
private fun Context.danhBa(): List<Pair<String, String>> {
    val ds = mutableListOf<Pair<String, String>>()
    contentResolver.query(
        android.provider.ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
        arrayOf(
            android.provider.ContactsContract.CommonDataKinds.Phone.NUMBER,
            android.provider.ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
        ), null, null, null
    )?.use { c ->
        while (c.moveToNext()) {
            val so = c.getString(0) ?: continue
            ds.add(so to (c.getString(1) ?: ""))
        }
    }
    return ds
}

/**
 * Bản ghi thuộc đúng số này: có 9 số cuối trùng số đó; hoặc khi bản ghi không chứa số nào
 * thì tên file phải chứa tên liên hệ duy nhất của số đó. Bản ghi có số của người khác thì không bao giờ được gán.
 */
fun Context.banGhiChoSo(
    so: String,
    rows: List<BanGhiCuocGoi> = quetBanGhiCuocGoi(),
    dh: List<Pair<String, String>> = danhBa(),
): List<BanGhiCuocGoi> {
    val key = so9(so)
    if (key.length != 9) return emptyList()
    val tenCuaSo = dh.filter { so9(it.first) == key }.map { it.second }.filter { it.length >= 3 }.toSet()
    val tenDuyNhat = tenCuaSo.singleOrNull()?.takeIf { t -> dh.count { it.second == t } == 1 }
    return rows.filter { r ->
        when {
            key in r.keys -> true
            r.keys.isNotEmpty() -> false
            tenDuyNhat != null -> r.ten.contains(tenDuyNhat)
            else -> false
        }
    }
}

/** Bản ghi này là bản đã nhập từ ghi âm cuộc gọi của hệ thống (khớp đúng giờ ghi đã lưu khi nhập). */
private fun Context.laBanGhiHeThong(tep: File, khoa: String): Boolean {
    val daNhap = getSharedPreferences("xuong_app", Context.MODE_PRIVATE)
        .getStringSet("ghi_am_da_nhap_v3_$khoa", emptySet()) ?: emptySet()
    val duoi = "|${tep.lastModified()}"
    return daNhap.any { it.endsWith(duoi) }
}

private val khoaNhapGhiAm = Any()

/** Xoá bản sao y hệt (cùng số, cùng giờ ghi, cùng dung lượng), mỗi bản chỉ giữ lại một. */
private fun Context.donBanSaoGhiAm() {
    thuMucGhiChu().listFiles().orEmpty()
        .filter { it.name.endsWith(".m4a") }
        .groupBy { f -> Triple(f.name.substringBefore("_").removeSuffix(".m4a"), f.lastModified(), f.length()) }
        .values
        .forEach { nhom -> nhom.drop(1).forEach { it.delete() } }
}

/** Nhập bản ghi của số này: chạy lần lượt (không chép trùng khi nhiều nơi gọi cùng lúc), dọn bản sao trước khi nhập. */
fun Context.nhapGhiAmHeThong(so: String): Int = synchronized(khoaNhapGhiAm) {
    donBanSaoGhiAm()
    nhapGhiAmHeThongChinh(so)
}

/** Nhập bản ghi cuộc gọi của đúng số này (mọi hãng) vào ghi chú, theo đúng thời gian ghi. Trả về số bản mới. */
private fun Context.nhapGhiAmHeThongChinh(so: String): Int {
    val khoa = khoaGhiChu(so)
    if (khoa.length < 2) return 0
    val prefs = getSharedPreferences("xuong_app", Context.MODE_PRIVATE)
    val khoaNho = "ghi_am_da_nhap_v3_$khoa"
    val daNhap = prefs.getStringSet(khoaNho, emptySet())?.toMutableSet() ?: mutableSetOf()
    val uri = android.provider.MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
    var dem = 0
    for (ban in banGhiChoSo(so).sortedBy { it.thoiGian }) {
        val khoaBan = "${ban.ten}|${ban.thoiGian}"
        if (khoaBan in daNhap) continue
        val vao = contentResolver.openInputStream(android.content.ContentUris.withAppendedId(uri, ban.id)) ?: continue
        val dich = tepMoi(so)
        vao.use { nguon -> dich.outputStream().use { ra -> nguon.copyTo(ra) } }
        dich.setLastModified(ban.thoiGian)
        daNhap.add(khoaBan)
        dem++
    }
    prefs.edit().putStringSet(khoaNho, daNhap).apply()
    return dem
}

fun Context.moGhiChu(so: String) {
    if (khoaGhiChu(so).isEmpty()) return
    startActivity(Intent(this, GhiChuActivity::class.java).putExtra("so", so))
}

/** Sao lưu mọi bản ghi cuộc gọi của máy vào bộ nhớ riêng của app (chạy ở nền), để không mất khi hệ thống dọn file gốc. */
private var luanSaoLuuCuoi = 0L

fun Context.saoLuuGhiAmHeThong() {
    val bayGio = System.currentTimeMillis()
    if (bayGio - luanSaoLuuCuoi < 60_000L) return
    luanSaoLuuCuoi = bayGio
    if (checkPermission(quyenAm(), android.os.Process.myPid(), android.os.Process.myUid()) != PackageManager.PERMISSION_GRANTED) return
    Thread {
        try {
            val rows = quetBanGhiCuocGoi()
            if (rows.isEmpty()) return@Thread
            val dh = danhBa()
            for (so in dh.map { it.first }.distinct()) {
                if (banGhiChoSo(so, rows, dh).isNotEmpty()) nhapGhiAmHeThong(so)
            }
        } catch (e: Exception) {
            android.util.Log.e("GhiChu", "lỗi sao lưu ghi âm", e)
        }
    }.start()
}

/** Khung màu chủ đạo bo bốn góc quanh nút cây bút, để thấy rõ vùng bấm. */
fun Context.khungNut() = android.graphics.drawable.GradientDrawable().apply {
    setColor(Color.TRANSPARENT)
    setStroke(dp(1), NEON)
    cornerRadius = dp(12).toFloat()
}

/** Khung nhỏ: mỗi bản ghi một ô (chạm để nghe, "Xoá" bản đó), dấu "+" để ghi thêm; đang ghi thì có nút Lưu. */
class GhiChuActivity : Activity() {
    private lateinit var so: String
    private lateinit var khung: TextView
    private lateinit var nutLuu: Button
    private lateinit var danhSach: LinearLayout
    private lateinit var cuon: ScrollView
    private lateinit var nutThem: TextView
    private var oDangPhat: TextView? = null
    private var chuCu: CharSequence = ""
    private var may: MediaRecorder? = null
    private var phat: MediaPlayer? = null
    private var tangAm: android.media.audiofx.LoudnessEnhancer? = null
    private var batDau = 0L
    private val tay = Handler(Looper.getMainLooper())
    private val tam by lazy { File(cacheDir, "ghi_chu_tam.m4a") }

    private val dongHo = object : Runnable {
        override fun run() {
            if (may == null) return
            val giay = (SystemClock.elapsedRealtime() - batDau) / 1000
            khung.text = "● Đang ghi  ${DateUtils.formatElapsedTime(giay)}"
            tay.postDelayed(this, 500)
        }
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        so = intent.getStringExtra("so").orEmpty()
        if (khoaGhiChu(so).isEmpty()) {
            finish()
            return
        }
        khung = chu("", 18f).apply {
            gravity = Gravity.CENTER
            setTextColor(CHU)
            background = khungNeon(NEON, Color.TRANSPARENT, 14)
            minHeight = dp(96)
        }
        nutLuu = nut("Lưu", NEON) { luu() }
        danhSach = cot()
        xinQuyenAm()
        // Nhiều bản ghi thì vuốt để xem, khung không cao quá nửa màn hình
        cuon = object : ScrollView(this) {
            override fun onMeasure(rong: Int, cao: Int) {
                val toiDa = (resources.displayMetrics.heightPixels * 0.5f).toInt()
                super.onMeasure(rong, View.MeasureSpec.makeMeasureSpec(toiDa, View.MeasureSpec.AT_MOST))
            }
        }
        cuon.addView(danhSach)
        nutThem = chu("+", 30f).apply {
            gravity = Gravity.CENTER
            setTextColor(NEON)
            background = khungNeon(NEON, Color.TRANSPARENT, 14)
            contentDescription = "Ghi thêm bản mới"
            setOnClickListener { xinGhi() }
        }
        val goc = cot().apply {
            setPadding(dp(16), dp(12), dp(16), dp(16))
            val nutDong = chu("✕", 22f).apply {
                setTextColor(CHU)
                gravity = Gravity.CENTER
                setPadding(0, 0, 0, 0)
                contentDescription = "Đóng"
                setOnClickListener {
                    dungGhi() // đang ghi mà đóng thì bỏ bản đang ghi, các bản cũ còn nguyên
                    finish()
                }
            }
            addView(FrameLayout(this@GhiChuActivity).apply {
                addView(chu("Ghi chú • $so", 16f).apply { setTextColor(NEON) },
                    FrameLayout.LayoutParams(-1, -2, Gravity.CENTER).apply {
                        leftMargin = dp(48)
                        rightMargin = dp(48)
                    })
                addView(nutDong, FrameLayout.LayoutParams(dp(48), dp(40), Gravity.END or Gravity.CENTER_VERTICAL))
            }, -1, -2)
            addView(cuon, -1, -2)
            addView(nutThem, LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(10) })
            addView(khung, -1, -2)
            addView(nutLuu, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
        }
        setContentView(goc)
        window.setBackgroundDrawable(khungNeon(NEON, NEN_PHIM, 18))
        window.setLayout(dp(300), WindowManager.LayoutParams.WRAP_CONTENT)

        if (coGhiChu(so)) cheDoNghe() else xinGhi()
    }

    private fun cheDoNghe() {
        khung.visibility = View.GONE
        nutLuu.visibility = View.GONE
        cuon.visibility = View.VISIBLE
        nutThem.visibility = View.VISIBLE
        setFinishOnTouchOutside(true)
        veDanhSach()
    }

    private fun xinQuyenAm() {
        if (checkSelfPermission(quyenAm()) == PackageManager.PERMISSION_GRANTED) nhapVaVe()
        else requestPermissions(arrayOf(quyenAm()), 77)
    }

    /** Nhập bản ghi cuộc gọi ở nền rồi vẽ lại danh sách, bản mới nhất nằm trên. */
    private fun nhapVaVe() {
        Thread {
            try { nhapGhiAmHeThong(so) } catch (e: Exception) { -1 }
            runOnUiThread { veDanhSach() }
        }.start()
    }

    private fun veDanhSach() {
        danhSach.removeAllViews()
        oDangPhat = null
        // Sắp theo thời gian ghi thật: bản mới nhất nằm trên, hiện giờ ghi
        dsGhiChu(so).map { it.second }.sortedByDescending { it.lastModified() }.forEach { tep ->
            val ten = java.text.SimpleDateFormat("HH:mm dd/MM/yyyy", java.util.Locale("vi", "VN"))
                .format(java.util.Date(tep.lastModified()))
            val chuO = chu("▶ $ten\nChạm để nghe", 17f).apply {
                gravity = Gravity.CENTER
                setTextColor(CHU)
                minHeight = dp(76)
                setPadding(dp(52), dp(8), dp(52), dp(8))
                setOnClickListener { ngheHoacDung(this, tep) }
            }
            // Chữ "Xoá" nằm trong ô, góc trên bên trái
            // Nút Xoá: bản ghi tự ghi âm màu đỏ, bản từ ghi âm cuộc gọi của hệ thống màu cam
            val laHeThong = laBanGhiHeThong(tep, khoaGhiChu(so))
            val xoa = chu("Xoá", 16f).apply {
                setTextColor(if (laHeThong) Color.rgb(255, 140, 0) else DO)
                gravity = Gravity.CENTER
                setPadding(0, 0, 0, 0)
                contentDescription = "Xoá $ten"
                setOnClickListener { hoiXoa(ten, tep) }
            }
            // Nút chia sẻ nằm dưới nút Xoá
            val chiaSe = android.widget.ImageButton(this).apply {
                setImageResource(R.drawable.ic_chia_se)
                setColorFilter(CHU)
                background = null
                contentDescription = "Chia sẻ $ten"
                setOnClickListener { chiaSeBanGhi(tep) }
            }
            // Biểu tượng loa: bấm đúp để chỉnh âm lượng chung cho mọi bản ghi
            val loa = android.widget.ImageButton(this).apply {
                setImageResource(R.drawable.ic_loa)
                setColorFilter(CHU)
                background = null
                contentDescription = "Âm lượng"
                val nhanDoi = android.view.GestureDetector(this@GhiChuActivity, object : android.view.GestureDetector.SimpleOnGestureListener() {
                    override fun onDown(e: android.view.MotionEvent): Boolean = true
                    override fun onDoubleTap(e: android.view.MotionEvent): Boolean {
                        hienAmLuong()
                        return true
                    }
                })
                setOnTouchListener { _, e -> nhanDoi.onTouchEvent(e); false }
            }
            val o = FrameLayout(this).apply {
                background = khungNeon(NEON, Color.TRANSPARENT, 14)
                addView(chuO, FrameLayout.LayoutParams(-1, -2, Gravity.CENTER))
                addView(xoa, FrameLayout.LayoutParams(dp(52), dp(40), Gravity.START or Gravity.TOP))
                addView(chiaSe, FrameLayout.LayoutParams(dp(44), dp(44), Gravity.START or Gravity.TOP).apply { topMargin = dp(44) })
                addView(loa, FrameLayout.LayoutParams(dp(44), dp(44), Gravity.END or Gravity.CENTER_VERTICAL).apply { rightMargin = dp(8) })
            }
            danhSach.addView(o, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
        }
    }

    private fun hoiXoa(ten: String, tep: File) {
        dungNghe()
        android.app.AlertDialog.Builder(this)
            .setTitle("Xoá ${ten.lowercase()}?")
            .setMessage("$ten của $so sẽ bị xoá, không lấy lại được.")
            .setPositiveButton("Xoá") { _, _ ->
                bao(if (tep.delete()) "Đã xoá bản ghi" else "Không xoá được bản ghi")
                if (coGhiChu(so)) veDanhSach() else finish()
            }
            .setNegativeButton("Không", null)
            .show()
    }

    private fun xinGhi() {
        dungNghe()
        cuon.visibility = View.GONE
        nutThem.visibility = View.GONE
        khung.visibility = View.VISIBLE
        nutLuu.visibility = View.GONE
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            khung.text = "Cần quyền Micrô để ghi âm"
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 1)
        } else {
            ghi()
        }
    }

    override fun onRequestPermissionsResult(ma: Int, quyen: Array<out String>, kq: IntArray) {
        super.onRequestPermissionsResult(ma, quyen, kq)
        if (ma == 77) {
            if (kq.firstOrNull() == PackageManager.PERMISSION_GRANTED) nhapVaVe()
            return
        }
        if (kq.firstOrNull() == PackageManager.PERMISSION_GRANTED) ghi()
        else {
            bao("Chưa có quyền Micrô nên không ghi được")
            thoiGhi()
        }
    }

    private fun ghi() {
        if (may != null) return
        tam.delete()
        @Suppress("DEPRECATION")
        val m = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(this) else MediaRecorder()
        try {
            m.setAudioSource(MediaRecorder.AudioSource.MIC)
            m.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            m.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            m.setAudioSamplingRate(44100)
            m.setAudioEncodingBitRate(96000)
            m.setOutputFile(tam.path)
            m.prepare()
            m.start()
        } catch (_: Exception) {
            m.release()
            bao("Không ghi âm được (micrô đang bận?)")
            thoiGhi()
            return
        }
        may = m
        batDau = SystemClock.elapsedRealtime()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setFinishOnTouchOutside(false) // lỡ chạm ra ngoài không mất bản đang ghi
        nutLuu.visibility = View.VISIBLE
        dongHo.run()
    }

    /** Dừng máy ghi; trả về true nếu tệp tạm dùng được. */
    private fun dungGhi(): Boolean {
        val m = may ?: return false
        may = null
        tay.removeCallbacks(dongHo)
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        return try {
            m.stop()
            tam.length() > 0
        } catch (_: Exception) {
            false
        } finally {
            m.release()
        }
    }

    /** Không ghi được: còn bản cũ thì quay lại danh sách, chưa có gì thì đóng. */
    private fun thoiGhi() {
        if (coGhiChu(so)) cheDoNghe() else finish()
    }

    private fun luu() {
        if (!dungGhi()) {
            bao("Bản ghi quá ngắn, chưa lưu")
            thoiGhi()
            return
        }
        val dich = tepMoi(so)
        dich.parentFile?.mkdirs()
        bao(if (tam.renameTo(dich)) "Đã lưu ghi chú" else "Không lưu được ghi chú")
        thoiGhi()
    }

    private fun ngheHoacDung(o: TextView, tep: File) {
        val dungLai = oDangPhat === o
        dungNghe()
        if (dungLai) return
        val p = MediaPlayer()
        try {
            p.setDataSource(tep.path)
            p.prepare()
            p.setOnCompletionListener { dungNghe() }
            p.start()
        } catch (_: Exception) {
            p.release()
            bao("Không mở được bản ghi")
            return
        }
        phat = p
        try {
            tangAm?.release()
            tangAm = android.media.audiofx.LoudnessEnhancer(p.audioSessionId).apply {
                setTargetGain(amLuongDangChon() * 20)
                enabled = true
            }
        } catch (_: Exception) {
            tangAm = null
        }
        oDangPhat = o
        chuCu = o.text
        o.text = "■ Đang phát (${DateUtils.formatElapsedTime(p.duration / 1000L)})\nChạm để dừng"
    }

    /** Âm lượng bản ghi dùng chung cho mọi bản: 0 = mức bình thường, 100 = lớn nhất (tăng thêm 20 dB). */
    private fun amLuongDangChon(): Int = getSharedPreferences("xuong_app", Context.MODE_PRIVATE).getInt("am_luong_ghi_am", 0)

    /** Chia sẻ bản ghi qua các ứng dụng (Zalo, Telegram...). */
    private fun chiaSeBanGhi(tep: File) {
        try {
            val uri = androidx.core.content.FileProvider.getUriForFile(this, "$packageName.files", tep)
            val y = Intent(Intent.ACTION_SEND).apply {
                type = "audio/*"
                putExtra(Intent.EXTRA_STREAM, uri)
                clipData = android.content.ClipData.newUri(contentResolver, "Bản ghi", uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(y, "Chia sẻ bản ghi"))
        } catch (e: Exception) {
            bao("Không chia sẻ được bản ghi này")
        }
    }

    private fun hienAmLuong() {
        val thanh = android.widget.SeekBar(this).apply {
            max = 100
            progress = amLuongDangChon()
            setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: android.widget.SeekBar?, mucMoi: Int, tuNguoiDung: Boolean) {
                    getSharedPreferences("xuong_app", Context.MODE_PRIVATE).edit().putInt("am_luong_ghi_am", mucMoi).apply()
                    tangAm?.setTargetGain(mucMoi * 20)
                }
                override fun onStartTrackingTouch(sb: android.widget.SeekBar?) {}
                override fun onStopTrackingTouch(sb: android.widget.SeekBar?) {}
            })
            setPadding(dp(24), dp(16), dp(24), dp(16))
        }
        android.app.AlertDialog.Builder(this)
            .setTitle("Âm lượng bản ghi")
            .setView(thanh)
            .setPositiveButton("Xong", null)
            .show()
    }

    private fun dungNghe() {
        tangAm?.release()
        tangAm = null
        phat?.release()
        phat = null
        oDangPhat?.text = chuCu
        oDangPhat = null
    }

    override fun onStop() {
        super.onStop()
        dungNghe()
        // Rời khung khi đang ghi: lưu thành bản mới, không đè bản nào
        if (may != null) luu()
    }

    override fun onDestroy() {
        dungGhi()
        dungNghe()
        super.onDestroy()
    }

    private fun bao(s: String) = Toast.makeText(applicationContext, s, Toast.LENGTH_SHORT).show()
}
