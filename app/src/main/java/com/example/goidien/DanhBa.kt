package com.example.goidien

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import java.io.File
import java.util.concurrent.Executors
import android.provider.ContactsContract.PhoneLookup
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.text.Editable
import android.text.InputType
import android.text.SpannableString
import android.text.Spanned
import android.text.TextWatcher
import android.graphics.Typeface
import android.text.style.AbsoluteSizeSpan
import android.text.style.BackgroundColorSpan
import android.text.style.StyleSpan
import android.text.style.ForegroundColorSpan
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.TextView
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ListView
import java.text.Collator
import java.text.Normalizer
import java.util.Locale

/** Các tên đã lưu cho số này; rỗng nếu chưa lưu hoặc chưa có quyền đọc danh bạ. */
fun Context.timTenDanhBa(so: String): List<String> {
    if (so.isEmpty() || checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
        return emptyList()
    }
    val uri = Uri.withAppendedPath(PhoneLookup.CONTENT_FILTER_URI, Uri.encode(so))
    val ten = linkedSetOf<String>() // một số có thể lưu dưới nhiều tên
    contentResolver.query(uri, arrayOf(PhoneLookup.DISPLAY_NAME), null, null, null)?.use { c ->
        while (c.moveToNext()) c.getString(0)?.let { ten.add(it) }
    }
    return ten.toList()
}

/** Trang danh bạ: ô tìm tên/số ở trên, danh sách A-Z, rồi đến số và ký tự khác. */
class DanhBa(private val ctx: Context, private val chon: (String) -> Unit) {

    private class Muc(val ten: String, val so: String, val tuApp: Boolean = false) {
        val tenTim by lazy { boDau(ten) }
        val soTim = chuanSo(so)
        // Số viết liền để nhìn thấy ngay đoạn đang tìm
        val soLien = so.filter { it.isDigit() || it in "+*#" }.replaceFirst("+84", "0")
    }

    private var tatCa = listOf<Muc>()
    private var dangHien = listOf<Muc>()
    private var nutMo: android.widget.Button? = null // nút Xoá đang hiện ở hàng nào (chỉ một hàng một lúc)
    private var danhBaApp = listOf<Muc>() // "Danh bạ cũ" lưu trong app, chỉ hiện khi tìm

    val oTim = EditText(ctx).apply {
        hint = "Nhập tên hoặc số"
        textSize = 20f
        isSingleLine = true
        inputType = InputType.TYPE_CLASS_TEXT
    }
    private val trong = ctx.chu("", 16f)
    private val tieuDe = ctx.chu("Danh bạ", 26f).apply {
        textAlignment = android.view.View.TEXT_ALIGNMENT_VIEW_START
        kieuTieuDe()
    }
    private val tongSo = ctx.chu("", 15f).apply {
        setTextColor(NEON)
        textAlignment = android.view.View.TEXT_ALIGNMENT_VIEW_START
        setPadding(ctx.dp(8), 0, ctx.dp(8), ctx.dp(4))
    }
    private val ds = ListView(ctx)

    // Chữ cái to hiện giữa danh sách khi đang kéo cột chữ
    private val chuTo = TextView(ctx).apply {
        textSize = 44f
        gravity = Gravity.CENTER
        visibility = View.GONE
    }
    private val cotChu = ThanhChuCai(ctx, ::nhayToi) { chuTo.visibility = View.GONE }

    val view: LinearLayout = ctx.cot().apply {
        setPadding(ctx.dp(12), ctx.dp(12), ctx.dp(12), ctx.dp(12))
        isFocusableInTouchMode = true
        addView(tieuDe, -1, -2)
        addView(tongSo, -1, -2)
        addView(oTim, -1, -2)
        addView(trong, -1, -2)
        val hangDs = ctx.hang().apply {
            addView(ds, LinearLayout.LayoutParams(0, -1, 1f))
            addView(cotChu, LinearLayout.LayoutParams(ctx.dp(28), -1))
        }
        val khung = FrameLayout(ctx).apply {
            addView(hangDs, FrameLayout.LayoutParams(-1, -1))
            addView(chuTo, FrameLayout.LayoutParams(ctx.dp(88), ctx.dp(88), Gravity.CENTER))
        }
        addView(khung, LinearLayout.LayoutParams(-1, 0, 1f))
    }

    init {
        ds.setOnItemClickListener { _, _, i, _ -> chon(dangHien[i].soLien) }
        ds.setOnItemLongClickListener { _, _, i, _ -> ctx.chepSo(dangHien[i].soLien); true }
        oTim.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) = loc()
        })
    }

    /** Đã có danh sách để dò (hoặc không được đọc danh bạ). */
    var daTai = false
        private set

    private val chinh = Handler(Looper.getMainLooper())

    /** Gọi mỗi khi danh bạ đọc xong. */
    var khiTaiXong: () -> Unit = {}

    /** Các liên hệ có số chứa đúng đoạn đang gõ; số trùng hẳn hoặc trùng đầu số xếp trước. */
    fun timTheoSo(nhap: String): List<LienHe> {
        val so = chuanSo(nhap)
        if (so.isEmpty()) return emptyList()
        return tatCa.filter { it.soTim.contains(so) }
            .sortedBy { if (it.soTim == so) 0 else if (it.soTim.startsWith(so)) 1 else 2 }
            .take(50)
            .map { LienHe(it.ten, it.soLien) }
    }

    fun tai() {
        luong.execute {
            val ds = com.vitriso.app.OldContactsActivity.loadPairs(ctx).map { Muc(it.first, it.second, true) }
            chinh.post {
                danhBaApp = ds
                if (oTim.text.isNotEmpty()) loc()
            }
        }
        if (ctx.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            trong.text = "Chưa được cấp quyền đọc danh bạ"
            trong.visibility = android.view.View.VISIBLE
            File(ctx.filesDir, TEP_NHO).delete()
            daTai = true
            return
        }
        luong.execute { // đọc ở luồng phụ, lần lượt từng lượt
            val tep = File(ctx.filesDir, TEP_NHO)
            // 1. Bản lưu từ lần trước: dò được ngay, không phải chờ đọc lại danh bạ máy
            val cu = try {
                if (tep.exists()) tep.readLines().mapNotNull { d ->
                    val p = d.split('\t')
                    if (p.size == 2) Muc(p[0], p[1]) else null
                } else emptyList()
            } catch (_: Exception) {
                emptyList()
            }
            if (cu.isNotEmpty()) chinh.post { if (tatCa.isEmpty()) hien(cu) }

            // 2. Đọc danh bạ máy để cập nhật
            val kq = mutableListOf<Muc>()
            try {
                val c = ctx.contentResolver.query(
                    Phone.CONTENT_URI, arrayOf(Phone.DISPLAY_NAME, Phone.NUMBER), null, null, null
                ) ?: return@execute
                c.use {
                    while (it.moveToNext()) {
                        val so = it.getString(1) ?: continue
                        kq.add(Muc(it.getString(0)?.trim().orEmpty().ifEmpty { so }, so))
                    }
                }
            } catch (_: Exception) {
                chinh.post { daTai = true; khiTaiXong() }
                return@execute
            }
            val gon = kq.distinctBy { it.ten to it.soTim }
            // Chưa có bản lưu: cho dò số ngay, sắp xếp sau
            if (cu.isEmpty()) chinh.post { if (tatCa.isEmpty()) hien(gon) }
            val soSanh = Collator.getInstance(Locale("vi", "VN"))
            val xep = gon.sortedWith(
                Comparator<Muc> { x, y ->
                    val n = nhom(x.ten) - nhom(y.ten)
                    if (n != 0) n else soSanh.compare(x.ten, y.ten)
                }
            )
            chinh.post { hien(xep) }
            try {
                tep.writeText(xep.joinToString("\n") { sach(it.ten) + "\t" + sach(it.so) })
            } catch (_: Exception) {
            }
        }
    }

    /** Mở hoặc đóng nút Xoá của một hàng; mở hàng này thì đóng hàng đang mở khác. */
    private fun datMo(nut: android.widget.Button, mo: Boolean) {
        val w = ctx.dp(NUT_XOA_RONG).toFloat()
        nut.animate().translationX(if (mo) 0f else w).setDuration(150).start()
        if (mo) {
            if (nutMo !== nut) nutMo?.let { datMo(it, false) }
            nutMo = nut
        } else if (nutMo === nut) {
            nutMo = null
        }
    }

    private fun xacNhanXoa(m: Muc) {
        android.app.AlertDialog.Builder(ctx)
            .setTitle("Xoá liên hệ?")
            .setMessage("Xoá \"${m.ten}\" (${m.soLien}) khỏi danh bạ? Không hoàn tác được.")
            .setPositiveButton("Xoá") { _, _ -> xoaSo(m) }
            .setNegativeButton("Huỷ", null)
            .show()
    }

    /** Xoá mọi liên hệ đang có số này trong danh bạ máy. */
    private fun xoaSo(m: Muc) {
        luong.execute {
            val soDong = try {
                val ma = mutableListOf<Long>()
                ctx.contentResolver.query(
                    Phone.CONTENT_URI, arrayOf(Phone.CONTACT_ID), "${Phone.NUMBER}=?", arrayOf(m.so), null
                )?.use { c ->
                    while (c.moveToNext()) ma.add(c.getLong(0))
                }
                var dem = 0
                for (id in ma.distinct()) {
                    dem += ctx.contentResolver.delete(
                        android.provider.ContactsContract.RawContacts.CONTENT_URI,
                        "${android.provider.ContactsContract.RawContacts.CONTACT_ID}=?",
                        arrayOf(id.toString())
                    )
                }
                dem
            } catch (_: Exception) {
                0
            }
            chinh.post {
                if (soDong > 0) {
                    android.widget.Toast.makeText(ctx, "Đã xoá liên hệ", android.widget.Toast.LENGTH_SHORT).show()
                    hien(tatCa.filterNot { it.so == m.so })
                } else {
                    android.widget.Toast.makeText(ctx, "Không xoá được (kiểm tra quyền sửa danh bạ)", android.widget.Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun hien(ds: List<Muc>) {
        tatCa = ds
        daTai = true
        // Một số lưu dưới nhiều tên chỉ tính một lần
        tongSo.text = "Tổng cộng ${tatCa.distinctBy { it.soTim }.size} số"
        loc()
        khiTaiXong()
    }

    private fun sach(s: String) = s.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ')

    /** Nhảy tới liên hệ đầu tiên của chữ đã chọn; chữ đó không có ai thì tới chữ kế tiếp. */
    private fun nhayToi(muc: Int) {
        chuTo.text = ThanhChuCai.MUC[muc]
        chuTo.setTextColor(NEON)
        chuTo.background = ctx.khungNeon(NEON, NEN_PHIM, 18)
        chuTo.visibility = View.VISIBLE
        var i = dangHien.indexOfFirst { thuTu(it.ten) == muc }
        if (i < 0) i = dangHien.indexOfFirst { thuTu(it.ten) > muc }
        if (i < 0) i = dangHien.lastIndex
        if (i >= 0) ds.setSelection(i)
    }

    private fun loc() {
        val tu = boDau(oTim.text.toString().trim())
        // Chỉ so theo số khi người dùng gõ toàn chữ số và dấu trong số điện thoại
        val so = if (tu.all { it.isDigit() || it in " +.-()" }) chuanSo(tu) else ""
        dangHien = tatCa.filter {
            it.tenTim.contains(tu) || (so.isNotEmpty() && it.soTim.contains(so))
        }
        if (tu.isNotEmpty()) {
            // Thêm kết quả từ danh bạ app; trùng cả tên lẫn số với danh bạ máy thì bỏ
            val coSan = dangHien.map { it.ten to it.soTim }.toHashSet()
            dangHien = dangHien + danhBaApp.filter {
                (it.tenTim.contains(tu) || (so.isNotEmpty() && it.soTim.contains(so))) &&
                    (it.ten to it.soTim) !in coSan
            }
        }
        // Tên chữ to hơn số, mỗi liên hệ cách nhau rộng hơn
        val dong = dangHien.map {
            val nhan = if (it.tuApp) "  •  danh bạ app" else ""
            SpannableString("${it.ten}\n${it.soLien}$nhan").apply {
                if (nhan.isNotEmpty()) {
                    setSpan(StyleSpan(Typeface.ITALIC), length - nhan.length, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    setSpan(ForegroundColorSpan(android.graphics.Color.rgb(255, 179, 0)), length - nhan.length, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                // Tô sáng đoạn số trùng với số đang tìm
                val viTri = if (so.isNotEmpty()) it.soLien.indexOf(so) else -1
                if (viTri >= 0) {
                    val dau = it.ten.length + 1 + viTri
                    setSpan(BackgroundColorSpan(mo(NEON, 110)), dau, dau + so.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    setSpan(StyleSpan(Typeface.BOLD), dau, dau + so.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                setSpan(AbsoluteSizeSpan(21, true), 0, it.ten.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                setSpan(ForegroundColorSpan(NEON), 0, it.ten.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                setSpan(AbsoluteSizeSpan(16, true), it.ten.length, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }
        ds.adapter = object : android.widget.BaseAdapter() {
            override fun getCount() = dong.size
            override fun getItem(i: Int) = dong[i]
            override fun getItemId(i: Int) = i.toLong()
            override fun getView(i: Int, cu: View?, cha: ViewGroup): View {
                val muc = dangHien[i]
                val noi = TextView(ctx).apply {
                    text = dong[i]
                    setPadding(ctx.dp(16), ctx.dp(18), ctx.dp(16), ctx.dp(18))
                }
                val nutXoa = android.widget.Button(ctx).apply {
                    text = "Xoá"
                    isAllCaps = false
                    setTextColor(android.graphics.Color.WHITE)
                    setBackgroundColor(DO)
                    translationX = ctx.dp(NUT_XOA_RONG).toFloat() // ẩn sẵn bên phải
                    setOnClickListener { xacNhanXoa(muc) }
                }
                val khung = FrameLayout(ctx)
                khung.addView(noi, FrameLayout.LayoutParams(-1, -2))
                khung.addView(nutXoa, FrameLayout.LayoutParams(ctx.dp(NUT_XOA_RONG), -1, Gravity.END))
                if (!muc.tuApp) {
                    var x0 = 0f
                    var y0 = 0f
                    var tBanDau = 0f
                    var keo = false
                    var cuon = false
                    val slop = ctx.dp(10).toFloat()
                    khung.setOnTouchListener { _, e ->
                        val w = ctx.dp(NUT_XOA_RONG).toFloat()
                        when (e.actionMasked) {
                            MotionEvent.ACTION_DOWN -> {
                                x0 = e.rawX
                                y0 = e.rawY
                                tBanDau = nutXoa.translationX
                                keo = false
                                cuon = false
                                // Giữ cử chỉ ở hàng này để danh sách không cướp khi vuốt ngang
                                khung.parent?.requestDisallowInterceptTouchEvent(true)
                                true
                            }
                            MotionEvent.ACTION_MOVE -> {
                                val dx = e.rawX - x0
                                val dy = e.rawY - y0
                                if (!keo && !cuon) {
                                    if (Math.abs(dy) > slop && Math.abs(dy) > Math.abs(dx)) {
                                        // Kéo dọc: trả quyền cho danh sách để cuộn
                                        cuon = true
                                        khung.parent?.requestDisallowInterceptTouchEvent(false)
                                    } else if (dx < -slop && Math.abs(dx) > Math.abs(dy)) {
                                        keo = true
                                    }
                                }
                                if (keo) nutXoa.translationX = (tBanDau + dx).coerceIn(0f, w)
                                true
                            }
                            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                                when {
                                    keo -> datMo(nutXoa, nutXoa.translationX < w / 2f)
                                    cuon -> nutMo?.let { datMo(it, false) }
                                    nutMo != null -> datMo(nutMo!!, false)
                                    e.actionMasked == MotionEvent.ACTION_UP -> chon(muc.soLien)
                                }
                                true
                            }
                            else -> false
                        }
                    }
                }
                return khung
            }
        }
        trong.text = "Không có liên hệ nào"
        trong.visibility = if (dangHien.isEmpty()) android.view.View.VISIBLE else android.view.View.GONE
    }

    private companion object {
        const val TEP_NHO = "danh_ba_nho.txt"
        const val NUT_XOA_RONG = 96
        val luong = Executors.newSingleThreadExecutor()
        val DAU = Regex("\\p{Mn}+")

        // 0: chữ cái, 1: chữ số, 2: ký tự khác
        fun nhom(s: String): Int {
            val c = s.firstOrNull() ?: return 2
            return if (c.isLetter()) 0 else if (c.isDigit()) 1 else 2
        }

        // Vị trí của tên trong cột chữ: Á, Ă, Â tính là A; Đ tính là D
        fun thuTu(ten: String): Int = when (nhom(ten)) {
            0 -> (boDau(ten.take(1)).firstOrNull() ?: 'z').code.minus('a'.code).coerceIn(0, 25)
            1 -> 26
            else -> 27
        }

        fun boDau(s: String) = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD)
            .replace(DAU, "")
            .replace('đ', 'd')

        fun chuanSo(s: String): String {
            val so = s.filter { it.isDigit() || it == '+' }
            return if (so.startsWith("+84")) "0" + so.substring(3) else so
        }
    }
}
