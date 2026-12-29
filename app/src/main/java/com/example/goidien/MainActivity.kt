package com.example.goidien

import android.Manifest
import com.vitriso.app.MainActivity as TroLyGhnActivity
import kotlin.math.abs
import android.view.MotionEvent
import android.view.GestureDetector
import android.app.Activity
import android.app.AlertDialog
import android.provider.Settings
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.provider.CallLog
import android.os.Looper
import android.os.Handler
import android.database.ContentObserver
import android.text.Editable
import android.text.TextWatcher
import android.widget.TextView
import android.telecom.PhoneAccount
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.AbsListView
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ListView
import android.widget.Toast
import kotlin.concurrent.thread
import androidx.viewpager.widget.PagerAdapter
import androidx.viewpager.widget.ViewPager

class MainActivity : Activity() {

    // Vuốt ngón tay từ trái sang phải để mở Trợ lý GHN (bản đồ trượt vào từ bên trái)
    private val nhanVuot by lazy {
        GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onFling(e1: MotionEvent?, e2: MotionEvent, vx: Float, vy: Float): Boolean {
                if (e1 == null) return false
                val dx = e2.x - e1.x
                val dy = e2.y - e1.y
                val nguong = 100 * resources.displayMetrics.density
                val dangOGanDay = ::trang.isInitialized && trang.currentItem == 0
                if (dangOGanDay && dx > nguong && abs(dx) > abs(dy) * 2 && vx > 0) {
                    moTroLyGhn()
                    return true
                }
                return false
            }
        })
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        nhanVuot.onTouchEvent(ev)
        return super.dispatchTouchEvent(ev)
    }

    private fun moTroLyGhn() {
        if (!batBanDo) return // đã tắt bản đồ trong Cài đặt
        val y = Intent(this, TroLyGhnActivity::class.java)
        // Đang nhập dở dãy số thì mang sang ô số của trang bản đồ
        val so = if (::edtSo.isInitialized) edtSo.text.toString().trim() else ""
        if (so.isNotEmpty()) y.putExtra(TroLyGhnActivity.DIEN_SO, so)
        startActivity(y)
        overridePendingTransition(R.anim.vao_tu_trai, R.anim.ra_ben_phai) // bản đồ vào từ bên trái (bên đã vuốt)
    }

    private companion object {
        const val MOI_LAN = 100
        var daHoiThanhNoi = false
    }

    private lateinit var edtSo: EditText
    private var simDaVe = listOf<PhoneAccountHandle>()
    private var daDungMa = 0
    private lateinit var dongSo: FrameLayout // hàng số và nút x, chỉ hiện khi có gì để xoá
    private lateinit var nutLuuViTri: android.widget.Button // dấu "+": số chưa lưu vị trí
    private lateinit var nutTimViTri: android.widget.Button // số đã lưu vị trí
    private lateinit var dongMoBanGhi: View // số chưa lưu danh bạ nhưng đã có ghi âm
    private lateinit var dongLichSuSo: View // số chưa lưu nhưng đã từng gọi: hiện hàng như app Điện thoại
    private lateinit var tvLichSuSo: TextView
    private lateinit var tvLichSuPhu: TextView
    private var dongTuyChonSo: List<View> = emptyList() // 3 mục menu khi số chưa từng gọi
    private var vuaGoi = false // đã bấm gọi, xoá số khi rời màn hình này
    private lateinit var lichSu: ListView
    private val soTrongLichSu = mutableListOf<String>()
    private var nhatKy = listOf<CuocGoi>()
    private val hienThi = mutableListOf<CuocGoi>()
    private lateinit var boLichSu: LichSuAdapter
    private var gioiHan = MOI_LAN
    private var conNua = false
    private var chiGoiNho = false
    private lateinit var oTimSo: EditText
    private lateinit var khongCo: TextView
    private lateinit var tabGanDay: TextView
    private lateinit var tabGoiNho: TextView
    private lateinit var banPhim: android.widget.LinearLayout
    private lateinit var hangGoi: android.widget.LinearLayout
    private lateinit var trang: ViewPager
    private lateinit var danhBa: DanhBa
    private lateinit var vungLichSu: android.widget.LinearLayout // ô tìm, hai tab và danh sách
    private lateinit var vungTraCuu: android.widget.LinearLayout // thế chỗ lịch sử khi đang nhập số
    private lateinit var tieuDeTraCuu: TextView
    private lateinit var dsTraCuu: ListView
    private lateinit var vungKhongCo: android.widget.LinearLayout // số đang gõ chưa có trong danh bạ
    private lateinit var boTraCuu: TraCuuAdapter
    private lateinit var hangTieuDe: android.widget.LinearLayout
    private lateinit var nutLogChanSo: Button
    private lateinit var nutLog14s: Button
    private lateinit var nutViTriAo: Button
    private lateinit var anKhiTraCuu: List<View> // tiêu đề, kính lúp, bánh răng: ẩn khi đang nhập số

    override fun onCreate(savedInstanceState: Bundle?) {
        apGiaoDien()
        daDungMa = maGiaoDien()
        super.onCreate(savedInstanceState)
        saoLuuGhiAmHeThong()
        val goc = cot().apply {
            setPadding(dp(12), dp(12), dp(12), dp(12))
            isFocusableInTouchMode = true // không tự mở bàn phím ở ô tìm kiếm
        }

        val tieuDe = chu("Gần đây", 26f).apply {
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
            kieuTieuDe()
        }
        val nutTim = ImageButton(this).apply {
            setImageResource(R.drawable.ic_tim)
            setColorFilter(NEON)
            contentDescription = "Tìm số"
            background = khungNeon(NEON, NEN_PHIM)
            setOnClickListener { hienNutTim() }
        }
        val banhRang = ImageButton(this).apply {
            setImageResource(R.drawable.ic_banh_rang)
            setColorFilter(NEON)
            contentDescription = "Cài đặt"
            background = khungNeon(NEON, NEN_PHIM)
            setOnClickListener { startActivity(Intent(this@MainActivity, CaiDatActivity::class.java)) }
        }
        nutLogChanSo = nutLogAo("0s") { bamLogAo(2) }
        nutLog14s = nutLogAo("14s") { bamLogAo(3) }
        nutViTriAo = nutLogAo("VT") { batTatViTriAo() }
        hangTieuDe = hang()
        goc.addView(hangTieuDe.apply {
            gravity = Gravity.CENTER_VERTICAL
            // Ô trái: "Gần đây", hoặc "Tất cả liên hệ" khi đang nhập số
            tieuDeTraCuu = chu("Tất cả liên hệ", 15f).apply {
                textAlignment = View.TEXT_ALIGNMENT_VIEW_START
                setTextColor(Color.GRAY)
                visibility = View.GONE
            }
            addView(FrameLayout(this@MainActivity).apply {
                addView(tieuDe, FrameLayout.LayoutParams(-1, -2, Gravity.CENTER_VERTICAL))
                addView(tieuDeTraCuu, FrameLayout.LayoutParams(-1, -2, Gravity.CENTER_VERTICAL))
            }, android.widget.LinearLayout.LayoutParams(0, -2, 1f))
            addView(nutLogChanSo, android.widget.LinearLayout.LayoutParams(dp(48), dp(40)).apply { marginEnd = dp(6) })
            addView(nutLog14s, android.widget.LinearLayout.LayoutParams(dp(48), dp(40)).apply { marginEnd = dp(6) })
            addView(nutViTriAo, android.widget.LinearLayout.LayoutParams(dp(64), dp(40)).apply { marginEnd = dp(6) })
            addView(nutTim, android.widget.LinearLayout.LayoutParams(dp(44), dp(44)).apply { marginEnd = dp(8) })
            addView(banhRang, android.widget.LinearLayout.LayoutParams(dp(44), dp(44)))
        }, -1, -2)
        anKhiTraCuu = listOf(tieuDe, nutTim, banhRang)

        vungLichSu = cot()
        oTimSo = EditText(this).apply {
            hint = "Tìm số"
            setHintTextColor(CHU)
            textSize = 18f
            isSingleLine = true
            inputType = InputType.TYPE_CLASS_PHONE
            showSoftInputOnFocus = false // gõ bằng bàn phím số của app
            visibility = View.GONE // chỉ hiện khi bấm nút kính lúp
        }
        vungLichSu.addView(oTimSo, -1, -2)

        tabGanDay = chu("Tất cả", 17f).apply { setOnClickListener { chonTab(false) } }
        tabGoiNho = chu("Cuộc gọi nhỡ", 17f).apply { setOnClickListener { chonTab(true) } }
        vungLichSu.addView(hang().apply {
            addView(tabGanDay, android.widget.LinearLayout.LayoutParams(0, -2, 1f))
            addView(tabGoiNho, android.widget.LinearLayout.LayoutParams(0, -2, 1f))
        }, -1, -2)

        lichSu = ListView(this)
        boLichSu = LichSuAdapter(this, hienThi)
        lichSu.adapter = boLichSu
        // Lướt đến cuối thì tải thêm 100 cuộc gọi kế tiếp
        lichSu.setOnScrollListener(object : AbsListView.OnScrollListener {
            override fun onScrollStateChanged(v: AbsListView, trangThai: Int) {}
            override fun onScroll(v: AbsListView, dau: Int, soThay: Int, tong: Int) {
                if (conNua && tong > 0 && dau + soThay >= tong) {
                    conNua = false // tránh tải trùng khi đang vẽ lại
                    v.post {
                        gioiHan += MOI_LAN
                        locLichSu()
                    }
                }
            }
        })
        lichSu.setOnItemClickListener { _, _, i, _ ->
            edtSo.setText(soTrongLichSu[i])
            edtSo.setSelection(edtSo.text.length)
            thoiTim()
        }
        lichSu.setOnItemLongClickListener { _, _, i, _ -> chepSo(soTrongLichSu[i]); true }
        vungLichSu.addView(lichSu, android.widget.LinearLayout.LayoutParams(-1, 0, 1f))
        khongCo = chu("Không có cuộc gọi nào", 16f)
        vungLichSu.addView(khongCo, -1, -2)
        goc.addView(vungLichSu, android.widget.LinearLayout.LayoutParams(-1, 0, 1f))
        boTraCuu = TraCuuAdapter(this)
        dsTraCuu = ListView(this).apply {
            adapter = boTraCuu
            setOnItemClickListener { _, _, i, _ ->
                edtSo.setText(boTraCuu.getItem(i).so)
                edtSo.setSelection(edtSo.text.length)
                goi() // bấm vào dòng tra cứu là gọi luôn, không cần bấm thêm nút gọi
            }
            setOnItemLongClickListener { _, _, i, _ -> chepSo(boTraCuu.getItem(i).so); true }
        }
        // Số đang gõ chưa có trong danh bạ: hiện các thao tác như app Điện thoại bình thường
        vungKhongCo = cot().apply {
            visibility = View.GONE
            dongLichSuSo = dongLichSu()
            addView(dongLichSuSo)
            val cacTuyChon = listOf(
                dongTuyChon(R.drawable.ic_them_goi, "Tạo liên hệ mới") { taoLienHe() },
                dongTuyChon(R.drawable.ic_nguoi_them, "Thêm vào liên lạc hiện có") { themVaoLienHe() },
                dongTuyChon(R.drawable.ic_tin_nhan, "Gửi tin nhắn SMS") { nhanTin(edtSo.text.toString().trim(), tinNhanSan) },
            )
            cacTuyChon.forEach { addView(it) }
            dongTuyChonSo = cacTuyChon
            dongMoBanGhi = dongTuyChon(R.drawable.ic_but, "Mở bản ghi") { moGhiChu(edtSo.text.toString().trim()) }
            addView(dongMoBanGhi)
        }
        nutTimViTri = nut("📍 Tìm vị trí trong bản đồ") {}.apply { visibility = View.GONE }
        // Bấm một lần: mở bản đồ. Bấm nhanh hai lần: đánh dấu vào "Tất cả" của hôm nay
        val cuChi = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent) = true
            override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                xemViTri()
                return true
            }
            override fun onDoubleTap(e: MotionEvent): Boolean {
                danhDauViTri()
                return true
            }
        })
        nutTimViTri.setOnTouchListener { v, e ->
            if (e.actionMasked == MotionEvent.ACTION_DOWN) v.isPressed = true
            if (e.actionMasked == MotionEvent.ACTION_UP || e.actionMasked == MotionEvent.ACTION_CANCEL) v.isPressed = false
            cuChi.onTouchEvent(e)
            true
        }
        vungTraCuu = cot().apply {
            visibility = View.GONE
            addView(dsTraCuu, -1, -2)
            addView(nutTimViTri, android.widget.LinearLayout.LayoutParams(-1, dp(56)).apply { topMargin = dp(12) })
            addView(vungKhongCo, -1, -2)
        }
        goc.addView(vungTraCuu, android.widget.LinearLayout.LayoutParams(-1, 0, 1f))
        banPhim = cot()

        edtSo = EditText(this).apply {
            textSize = 30f
            gravity = Gravity.CENTER
            inputType = InputType.TYPE_CLASS_PHONE
            showSoftInputOnFocus = false
        }
        val xoa = nut("x") {
            // Xoá ký tự ngay bên trái con trỏ (hoặc đoạn đang chọn), không phải ký tự cuối cùng
            val o = oDangGo()
            val a = o.selectionStart
            val b = o.selectionEnd
            if (a < 0) return@nut
            if (a != b) o.text.delete(minOf(a, b), maxOf(a, b))
            else if (a > 0) o.text.delete(a - 1, a)
        }
        xoa.setOnLongClickListener { oDangGo().text.clear(); true }

        // Nút x nằm ngay trong ô nhập số, không có nền
        xoa.background = null
        xoa.stateListAnimator = null
        xoa.setTextColor(if (mauDaChon == 0) Color.rgb(0, 172, 193) else NEON)
        xoa.textSize = 24f
        // chừa hai bên bằng nhau để số vẫn ở giữa và không đè lên nút x
        edtSo.setPadding(dp(56), edtSo.paddingTop, dp(56), edtSo.paddingBottom)
        dongSo = FrameLayout(this)
        dongSo.addView(edtSo, FrameLayout.LayoutParams(-1, -2))
        dongSo.addView(xoa, FrameLayout.LayoutParams(dp(56), dp(52), Gravity.END or Gravity.CENTER_VERTICAL))
        // Dấu "+" bên trái ô số: lưu vị trí cho số đang nhập
        nutLuuViTri = nut("+") { luuViTriChoSo() }.apply {
            background = null
            stateListAnimator = null
            setTextColor(if (mauDaChon == 0) Color.rgb(0, 172, 193) else NEON)
            textSize = 32f
            contentDescription = "Lưu vị trí cho số này"
            translationY = -dp(5).toFloat() // nâng dấu + ngang tầm với số và nút x
            visibility = View.GONE
        }
        dongSo.addView(nutLuuViTri, FrameLayout.LayoutParams(dp(56), dp(52), Gravity.START or Gravity.CENTER_VERTICAL))
        capNhatNutLuuViTri()
        banPhim.addView(dongSo)

        for (dong in listOf("123", "456", "789", "*0#")) {
            val h = hang()
            for (k in dong) h.addView(phim(k) { chen(it) }, deu(58))
            banPhim.addView(h)
        }

        hangGoi = hang().apply { gravity = Gravity.CENTER }
        banPhim.addView(hangGoi)
        goc.addView(banPhim, -1, -2)

        oTimSo.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                locTuDau()
                hienHangSo()
            }
        })
        chonTab(false)
        veNutGoi()
        edtSo.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) = hienTenDanhBa()
        })

        danhBa = DanhBa(this) { so ->
            edtSo.setText(so)
            edtSo.setSelection(edtSo.text.length)
            trang.currentItem = 0
        }
        danhBa.khiTaiXong = { hienTenDanhBa() }
        // Vuốt sang trái để mở danh bạ
        val cacTrang = listOf<View>(goc, danhBa.view)
        trang = ViewPager(this)
        trang.adapter = object : PagerAdapter() {
            override fun getCount() = cacTrang.size
            override fun isViewFromObject(view: View, o: Any) = view === o
            override fun instantiateItem(container: ViewGroup, position: Int): Any {
                container.addView(cacTrang[position])
                return cacTrang[position]
            }
            override fun destroyItem(container: ViewGroup, position: Int, o: Any) =
                container.removeView(o as View)
        }
        trang.addOnPageChangeListener(object : ViewPager.SimpleOnPageChangeListener() {
            override fun onPageSelected(position: Int) {
                oTimSo.clearFocus()
                if (position == 0) {
                    getSystemService(InputMethodManager::class.java)
                        .hideSoftInputFromWindow(trang.windowToken, 0)
                }
            }
        })
        setContentView(trang)
        nhanSo(intent)
        // Chỉ hỏi khi mở app, không lặp lại lúc màn hình được dựng lại
        if (savedInstanceState == null) {
            val rm = getSystemService(RoleManager::class.java)
            val chuaMacDinh = rm.isRoleAvailable(RoleManager.ROLE_DIALER) && !rm.isRoleHeld(RoleManager.ROLE_DIALER)
            // Chưa là app gọi mặc định mà mở từ biểu tượng: vào thẳng bản đồ, nút đặt mặc định nằm ở đó
            if (chuaMacDinh && batBanDo && intent.action == Intent.ACTION_MAIN) moTroLyGhn() else xinLamMacDinh()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        nhanSo(intent)
    }

    // Xoá lúc màn hình cuộc gọi đã che app, để số không biến mất ngay trước mắt
    override fun onStop() {
        super.onStop()
        if (vuaGoi) {
            vuaGoi = false
            edtSo.text.clear()
        }
    }

    // Tự làm mới lịch sử khi nhật ký thay đổi (kể cả khi 14s vừa được đặt tự động)
    private val handlerNhatKy = Handler(Looper.getMainLooper())
    private val taiNhatKyTre = Runnable { taiLichSu() }
    private val quanSatNhatKy = object : ContentObserver(handlerNhatKy) {
        override fun onChange(selfChange: Boolean) {
            handlerNhatKy.removeCallbacks(taiNhatKyTre)
            handlerNhatKy.postDelayed(taiNhatKyTre, 300) // gom các thay đổi liên tiếp thành một lần tải
        }
    }

    override fun onPause() {
        super.onPause()
        contentResolver.unregisterContentObserver(quanSatNhatKy)
    }

    /** Nút Log ảo ở trang Gần đây (hiện khi bật trong Cài đặt): 0s = Chặn số, 14s = 14s. */
    private fun nutLogAo(chuNut: String, bam: () -> Unit) = Button(this).apply {
        text = chuNut
        textSize = 14f
        isAllCaps = false
        setPadding(0, 0, 0, 0)
        minWidth = 0
        minHeight = 0
        setOnClickListener { bam() }
    }

    /** Bật/tắt đúng chế độ; chế độ kia và « Gọi 3 cuộc » tự tắt, giống cách cài đặt trước đây. */
    private fun bamLogAo(loai: Int) {
        if (loai == 2) {
            goiBaCuoc2 = !goiBaCuoc2
            if (goiBaCuoc2) { goiBaCuoc = false; goiBaCuoc3 = false }
        } else {
            goiBaCuoc3 = !goiBaCuoc3
            if (goiBaCuoc3) { goiBaCuoc = false; goiBaCuoc2 = false }
        }
        capNhatNutLogAo()
    }

    /** Nút VT ở trang quay số: bật/tắt vị trí ảo, dùng điểm đã chọn lần cuối trong mục Vị trí ảo. */
    private fun batTatViTriAo() {
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            android.widget.Toast.makeText(this, "Hãy cấp quyền vị trí trong mục Vị trí ảo trước", android.widget.Toast.LENGTH_LONG).show()
            return
        }
        if (com.vitriso.app.VitriAoService.active) {
            stopService(Intent(this, com.vitriso.app.VitriAoService::class.java))
        } else {
            val pr = getSharedPreferences("vitriao", MODE_PRIVATE)
            val lat = pr.getString("lat", null)?.toDoubleOrNull()
            val lng = pr.getString("lng", null)?.toDoubleOrNull()
            if (lat == null || lng == null) {
                android.widget.Toast.makeText(this, "Hãy mở Vị trí ảo và chọn điểm trước", android.widget.Toast.LENGTH_LONG).show()
                return
            }
            startForegroundService(
                Intent(this, com.vitriso.app.VitriAoService::class.java)
                    .putExtra("lat", lat)
                    .putExtra("lng", lng)
            )
        }
        nutViTriAo.postDelayed({ capNhatNutViTriAo() }, 300)
    }

    private fun capNhatNutViTriAo() {
        if (!::nutViTriAo.isInitialized) return
        val bat = com.vitriso.app.VitriAoService.active
        nutViTriAo.text = if (bat) "ON" else "OFF"
        nutViTriAo.setTextColor(if (bat) Color.rgb(211, 47, 47) else NEON)
    }

    private fun capNhatNutLogAo() {
        if (!::nutLogChanSo.isInitialized) return
        val hien = if (hienLogAo) View.VISIBLE else View.GONE
        nutLogChanSo.visibility = hien
        nutLog14s.visibility = hien
        // Nút VT chỉ hiện khi bản đồ đang bật và các nút 0s, 14s đang hiện
        nutViTriAo.visibility = if (hienLogAo && batBanDo && edtSo.text.toString().trim().isNotEmpty()) View.VISIBLE else View.GONE
        capNhatNutViTriAo()
        datKieuNutLog(nutLogChanSo, goiBaCuoc2)
        datKieuNutLog(nutLog14s, goiBaCuoc3)
    }

    private fun datKieuNutLog(b: Button, bat: Boolean) {
        b.background = if (bat) android.graphics.drawable.ColorDrawable(NEON) else khungNeon(NEON, NEN_PHIM)
        b.setTextColor(if (bat) Color.BLACK else NEON)
    }

    override fun onResume() {
        saoLuuGhiAmHeThong()
        super.onResume()
        // Không còn cuộc gọi nào thì gỡ thông báo cuộc gọi còn treo
        if (CuocGoiService.cuocGoi == null) getSystemService(android.app.NotificationManager::class.java).cancel(1)
        capNhatNutLogAo()
        if (daDungMa != maGiaoDien()) {
            window.decorView.post { recreate() } // vừa đổi nền hoặc màu trong Cài đặt; đợi quay về xong mới vẽ lại
            return
        }
        veNutGoi()
        taiLichSu()
        danhBa.tai()
        hienTenDanhBa() // danh bạ có thể vừa được sửa
        if (checkSelfPermission(Manifest.permission.READ_CALL_LOG) == PackageManager.PERMISSION_GRANTED) {
            contentResolver.registerContentObserver(CallLog.Calls.CONTENT_URI, true, quanSatNhatKy)
        }
        xinHienThanhNoi()
    }

    /** Xin quyền hiển thị trên ứng dụng khác để vẽ thanh cuộc gọi; hỏi sau khi đã là app gọi mặc định. */
    private fun xinHienThanhNoi() {
        if (daHoiThanhNoi || Settings.canDrawOverlays(this) ||
            !getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_DIALER)
        ) return
        daHoiThanhNoi = true
        AlertDialog.Builder(this)
            .setMessage("Bật \"Hiển thị trên ứng dụng khác\" để có thanh cuộc gọi ở đầu màn hình khi bạn rời trang gọi.")
            .setPositiveButton("Bật") { _, _ ->
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            }
            .setNegativeButton("Để sau", null)
            .show()
    }

    /** Nhận số từ app khác: link tel:, nút Chia sẻ, hoặc menu bôi đen văn bản. */
    private fun nhanSo(i: Intent?) {
        if (i == null) return
        val so = when (i.action) {
            Intent.ACTION_SEND -> trichSo(i.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString() ?: "")
            Intent.ACTION_PROCESS_TEXT ->
                trichSo(i.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString() ?: "")
            else -> i.data?.takeIf { it.scheme == "tel" }?.schemeSpecificPart ?: return
        }
        if (so.isEmpty()) {
            bao("Không tìm thấy số trong nội dung được gửi sang")
        } else {
            edtSo.setText(so)
            edtSo.setSelection(edtSo.text.length)
            trang.currentItem = 0
        }
    }

    /** Đang chọn ô tìm thì bàn phím số gõ vào ô tìm, còn lại gõ vào ô nhập số. */
    private fun oDangGo() = if (oTimSo.hasFocus()) oTimSo else edtSo

    private fun chen(k: String) {
        val o = oDangGo()
        o.text.insert(o.selectionStart.coerceAtLeast(0), k)
    }

    // Lấy số điện thoại đầu tiên trong đoạn văn bản, đổi +84 thành 0
    private fun trichSo(raw: String): String {
        val m = Regex("\\+?\\d[\\d .()-]{6,}\\d").find(raw) ?: return ""
        val so = m.value.filter { it.isDigit() || it == '+' }
        return if (so.startsWith("+84")) "0" + so.substring(3) else so
    }

    // ---- Ứng dụng gọi mặc định và quyền ----

    private fun xinLamMacDinh() {
        val rm = getSystemService(RoleManager::class.java)
        if (rm.isRoleAvailable(RoleManager.ROLE_DIALER) && !rm.isRoleHeld(RoleManager.ROLE_DIALER)) {
            // Đã có quyền Điện thoại mà chưa là mặc định: mở trang thông tin ứng dụng của app
            if (checkSelfPermission(Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED) {
                startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
                )
            } else {
                startActivityForResult(rm.createRequestRoleIntent(RoleManager.ROLE_DIALER), 1)
            }
        } else {
            xinQuyen()
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 1) xinQuyen()
    }

    private fun xinQuyen() {
        val ds = mutableListOf(
            Manifest.permission.CALL_PHONE,
            Manifest.permission.READ_CALL_LOG,
            Manifest.permission.WRITE_CALL_LOG,
            Manifest.permission.READ_PHONE_STATE,
            Manifest.permission.READ_PHONE_NUMBERS,
            quyenAm(),
            Manifest.permission.WRITE_CONTACTS,
            Manifest.permission.READ_CONTACTS
        )
        if (Build.VERSION.SDK_INT >= 33) ds.add(Manifest.permission.POST_NOTIFICATIONS)
        val thieu = ds.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (thieu.isNotEmpty()) requestPermissions(thieu.toTypedArray(), 2)
    }

    override fun onRequestPermissionsResult(code: Int, quyen: Array<out String>, kq: IntArray) {
        super.onRequestPermissionsResult(code, quyen, kq)
        veNutGoi()
        taiLichSu()
        danhBa.tai()
        hienTenDanhBa()
    }

    // ---- Gọi và lịch sử ----

    /** Đang gõ ở ô tìm cũng hiện hàng này, vì nút x là chỗ duy nhất để xoá. */
    private fun hienHangSo() {
        val coChu = edtSo.text.isNotEmpty() || oTimSo.text.isNotEmpty()
        dongSo.visibility = if (coChu) View.VISIBLE else View.GONE
    }

    /** Sau khi mở khoá chức năng ẩn: nút bên trái ô số đổi từ dấu "+" sang dấu 3 chấm dọc; chức năng giữ nguyên. */
    private fun capNhatNutLuuViTri() {
        val mau = if (mauDaChon == 0) Color.rgb(0, 172, 193) else NEON
        if (daMoKhoaAn) {
            nutLuuViTri.text = ""
            nutLuuViTri.setCompoundDrawablesWithIntrinsicBounds(R.drawable.ic_cham_doc, 0, 0, 0)
            nutLuuViTri.compoundDrawableTintList = android.content.res.ColorStateList.valueOf(mau)
            nutLuuViTri.translationY = 0f // dấu 3 chấm đã nằm giữa nút, không cần nâng như dấu +
        } else {
            nutLuuViTri.setCompoundDrawables(null, null, null, null)
            nutLuuViTri.text = "+"
            nutLuuViTri.setTextColor(mau)
            nutLuuViTri.translationY = -dp(5).toFloat()
        }
    }

    /** Đang nhập số: ẩn lịch sử, hiện các liên hệ khớp ở trên cùng (không có thì để trống). */
    private fun hienTenDanhBa() {
        val so = edtSo.text.toString().trim()
        val dangNhap = so.isNotEmpty()
        hienHangSo()
        capNhatNutLuuViTri()
        val soViTri = if (batBanDo) com.vitriso.app.Phone.looksLikePhone(so) else null
        val chuaLuu = soViTri != null &&
            com.vitriso.app.SyncHub.db(applicationContext).getPlace(soViTri) == null
        nutLuuViTri.visibility = if (chuaLuu) View.VISIBLE else View.GONE
        dongMoBanGhi.visibility = if (batGhiChu && coGhiChu(so)) View.VISIBLE else View.GONE
        nutTimViTri.visibility = if (soViTri != null && !chuaLuu) View.VISIBLE else View.GONE
        if (dangNhap && oTimSo.hasFocus()) thoiTim()
        vungLichSu.visibility = if (dangNhap) View.GONE else View.VISIBLE
        // Đang nhập số vẫn giữ 0s, 14s đúng chỗ (INVISIBLE giữ chỗ); tắt Log ảo thì GONE cho gọn
        val kieuAn = if (!dangNhap) View.VISIBLE else if (hienLogAo) View.INVISIBLE else View.GONE
        anKhiTraCuu.forEach { it.visibility = kieuAn }
        // Nút VT chỉ hiện ở màn quay số (đang nhập số), không hiện ở danh sách Gần đây
        if (::nutViTriAo.isInitialized) nutViTriAo.visibility = if (dangNhap && hienLogAo && batBanDo) View.VISIBLE else View.GONE
        vungTraCuu.visibility = if (dangNhap) View.VISIBLE else View.GONE
        val kq = if (dangNhap) danhBa.timTheoSo(so) else emptyList()
        boTraCuu.dat(kq, so)
        val coKhop = kq.isNotEmpty()
        tieuDeTraCuu.visibility = if (!dangNhap) View.GONE else if (coKhop) View.VISIBLE else View.INVISIBLE
        dsTraCuu.visibility = if (coKhop) View.VISIBLE else View.GONE
        vungKhongCo.visibility = if (dangNhap && !coKhop && danhBa.daTai) View.VISIBLE else View.GONE
        capNhatDongLichSu(if (dangNhap && !coKhop) docNhatKy().filter { cungSo(it.so, so) } else emptyList(), so)
    }

    private fun xemViTri() {
        val so = com.vitriso.app.Phone.looksLikePhone(edtSo.text.toString().trim()) ?: return
        startActivity(Intent(this, TroLyGhnActivity::class.java).putExtra(TroLyGhnActivity.XEM_VI_TRI, so))
    }

    private fun danhDauViTri() {
        val so = com.vitriso.app.Phone.looksLikePhone(edtSo.text.toString().trim()) ?: return
        val db = com.vitriso.app.SyncHub.db(applicationContext)
        val ngay = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        bao(if (db.markVisit(so, ngay)) "Đã thêm vào Tất cả hôm nay" else "Vị trí này đã có trong Tất cả hôm nay")
    }

    /** Sang trang bản đồ và mở ngay hộp lưu vị trí (tên + ảnh) cho số đang nhập. */
    private fun luuViTriChoSo() {
        val so = com.vitriso.app.Phone.looksLikePhone(edtSo.text.toString().trim()) ?: return
        startActivity(Intent(this, TroLyGhnActivity::class.java).putExtra(TroLyGhnActivity.LUU_VI_TRI, so))
    }

    /** Một dòng thao tác (tạo/thêm liên hệ, nhắn tin) khi số đang gõ chưa có trong danh bạ. */
    /** Hàng số đã từng gọi (giống app Điện thoại): số, cuộc gọi gần nhất, nút thông tin. */
    private fun dongLichSu(): View = hang().apply {
        gravity = Gravity.CENTER_VERTICAL
        isClickable = true
        setPadding(0, dp(14), dp(8), dp(14))
        val nenTron = android.graphics.drawable.GradientDrawable().apply {
            shape = android.graphics.drawable.GradientDrawable.OVAL
            setColor(NEON)
        }
        val anh = android.widget.ImageView(this@MainActivity).apply {
            setImageResource(R.drawable.ic_nguoi_them)
            setColorFilter(Color.WHITE)
            background = nenTron
            setPadding(dp(10), dp(10), dp(10), dp(10))
        }
        addView(anh, android.widget.LinearLayout.LayoutParams(dp(48), dp(48)).apply { marginEnd = dp(12) })
        val chuGiua = cot().apply {
            tvLichSuSo = chu("", 28f).apply {
                setTextColor(CHU)
                gravity = Gravity.START or Gravity.CENTER_VERTICAL
                textAlignment = View.TEXT_ALIGNMENT_VIEW_START
                setPadding(0, 0, 0, 0)
            }
            tvLichSuPhu = chu("", 15f).apply {
                setTextColor(Color.GRAY)
                gravity = Gravity.START or Gravity.CENTER_VERTICAL
                textAlignment = View.TEXT_ALIGNMENT_VIEW_START
                setPadding(0, 0, 0, 0)
            }
            addView(tvLichSuSo)
            addView(tvLichSuPhu)
        }
        addView(chuGiua, android.widget.LinearLayout.LayoutParams(0, -2, 1f))
        val thongTin = android.widget.ImageButton(this@MainActivity).apply {
            setImageResource(R.drawable.ic_thong_tin)
            setColorFilter(NEON)
            background = null
            contentDescription = "Chi tiết"
            setOnClickListener {
                startActivity(Intent(this@MainActivity, ChiTietActivity::class.java)
                    .putExtra("so", edtSo.text.toString().trim()))
            }
        }
        addView(thongTin, android.widget.LinearLayout.LayoutParams(dp(48), dp(48)))
        setOnClickListener { goi() }
    }

    /** Hiện hàng lịch sử nếu số đã từng gọi, khi đó ẩn 3 mục menu; không có lịch sử thì hiện menu như cũ. */
    private fun capNhatDongLichSu(ds: List<CuocGoi>, so: String) {
        val daGoi = ds.isNotEmpty()
        dongLichSuSo.visibility = if (daGoi) View.VISIBLE else View.GONE
        dongTuyChonSo.forEach { it.visibility = if (daGoi) View.GONE else View.VISIBLE }
        if (!daGoi) return
        val gan = ds.maxByOrNull { it.luc } ?: return
        val loai = when (gan.loai) {
            android.provider.CallLog.Calls.OUTGOING_TYPE -> "Cuộc gọi đi"
            android.provider.CallLog.Calls.INCOMING_TYPE -> "Cuộc gọi đến"
            else -> "Cuộc gọi nhỡ"
        }
        val gio = java.text.SimpleDateFormat("HH:mm dd/MM/yyyy", java.util.Locale("vi", "VN"))
            .format(java.util.Date(gan.luc))
        tvLichSuSo.text = so
        tvLichSuPhu.text = "$loai • $gio"
    }

    private fun dongTuyChon(hinh: Int, nhan: String, bam: () -> Unit): View = hang().apply {
        gravity = Gravity.CENTER_VERTICAL
        isClickable = true
        background = khungNeon(Color.TRANSPARENT, Color.TRANSPARENT, 0)
        setPadding(dp(4), dp(14), dp(8), dp(14))
        addView(ImageButton(this@MainActivity).apply {
            setImageResource(hinh)
            setColorFilter(NEON)
            background = null
            isFocusable = false
            isClickable = false
        }, android.widget.LinearLayout.LayoutParams(dp(42), dp(42)))
        addView(chu(nhan, 17f).apply {
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
            setTextColor(CHU)
        }, android.widget.LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(14) })
        setOnClickListener { bam() }
    }

    private fun taoLienHe() {
        val so = edtSo.text.toString().trim()
        val i = Intent(Intent.ACTION_INSERT, android.provider.ContactsContract.Contacts.CONTENT_URI)
            .putExtra(android.provider.ContactsContract.Intents.Insert.PHONE, so)
        try {
            startActivity(i)
        } catch (e: android.content.ActivityNotFoundException) {
            Toast.makeText(this, "Máy không có app danh bạ", Toast.LENGTH_SHORT).show()
        }
    }

    private fun themVaoLienHe() {
        val so = edtSo.text.toString().trim()
        val i = Intent(Intent.ACTION_INSERT_OR_EDIT)
            .setType(android.provider.ContactsContract.Contacts.CONTENT_ITEM_TYPE)
            .putExtra(android.provider.ContactsContract.Intents.Insert.PHONE, so)
        try {
            startActivity(i)
        } catch (e: android.content.ActivityNotFoundException) {
            Toast.makeText(this, "Máy không có app danh bạ", Toast.LENGTH_SHORT).show()
        }
    }

    /** Danh sách SIM gọi được; rỗng nếu chưa có quyền đọc trạng thái máy. */
    private fun dsSim(): List<PhoneAccountHandle> {
        if (checkSelfPermission(Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED ||
            checkSelfPermission(Manifest.permission.READ_PHONE_NUMBERS) != PackageManager.PERMISSION_GRANTED
        ) {
            return emptyList()
        }
        val tm = getSystemService(TelecomManager::class.java)
        // Android 15 có thể ném SecurityException nếu chưa đủ quyền: coi như không có SIM, không crash
        return try {
            tm.callCapablePhoneAccounts.filter {
                tm.getPhoneAccount(it)?.hasCapabilities(PhoneAccount.CAPABILITY_SIM_SUBSCRIPTION) == true
            }
        } catch (e: SecurityException) {
            emptyList()
        }
    }

    /** 1 SIM: một nút Gọi ở giữa. 2 SIM: Gọi SIM 1 và Gọi SIM 2. */
    private fun veNutGoi() {
        val sim = dsSim()
        // Không dựng lại nút nếu số SIM không đổi, tránh mất cú chạm
        if (hangGoi.childCount > 0 && sim == simDaVe) return
        simDaVe = sim
        hangGoi.removeAllViews()
        val haiSim = sim.size >= 2
        hangGoi.addView(
            nutGoiTron(if (haiSim) 2 else 1) { i -> if (haiSim) goi(sim[i]) else goi() },
            android.widget.LinearLayout.LayoutParams(dp(if (haiSim) 240 else 170), dp(60))
                .apply { setMargins(0, dp(8), 0, dp(4)) }
        )
    }

    private fun goi(sim: PhoneAccountHandle? = null) {
        // Có số luôn gọi thì gọi số đó, bất kể số đang nhập
        val coDinh = soCoDinh
        val daGo = edtSo.text.toString().trim()
        val so = if (coDinh.isNotEmpty()) coDinh else daGo
        // Màn hình luôn hiện đúng số đã gõ, kể cả khi Số luôn gọi đang bật và máy quay số khác
        val hienThi = daGo.ifEmpty { so }
        if (so.isEmpty()) {
            // Lần bấm đầu chỉ điền số vừa gọi đi gần nhất, bấm thêm lần nữa mới gọi
            nhatKy.firstOrNull { it.loai == CallLog.Calls.OUTGOING_TYPE && it.so.isNotEmpty() }?.let {
                edtSo.setText(it.so)
                edtSo.setSelection(edtSo.text.length)
                thoiTim()
            }
            return
        }
        if (checkSelfPermission(Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED) {
            xinQuyen()
            return
        }
        CuocGoiService.nhoSo(so, hienThi)
        // Bấm gọi lần kế: tắt 14s tự động (nếu đang bật) trước khi gọi
        thread { ThoiGianGoi.tuDongKhoiPhuc(applicationContext) }
        // Chỉ tự gọi lại với số điện thoại thường, không lặp số khẩn cấp hay tổng đài ngắn
        if ((goiBaCuoc || goiBaCuoc2 || goiBaCuoc3) && so.count { it.isDigit() } >= 9 && so.none { it == '*' || it == '#' }) {
            GoiLai.dung()
            GoiLai2.dung()
            GoiLai3.dung()
            when {
                goiBaCuoc3 -> GoiLai3.batDau(this, so, sim, hienThi)
                goiBaCuoc2 -> GoiLai2.batDau(this, so, sim, hienThi)
                else -> GoiLai.batDau(this, so, sim, hienThi)
            }
            vuaGoi = true
            return
        }
        GoiLai.dung()
        GoiLai2.dung()
        GoiLai3.dung()
        val tuyChon = Bundle()
        if (sim != null) tuyChon.putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, sim)
        getSystemService(TelecomManager::class.java).placeCall(Uri.fromParts("tel", so, null), tuyChon)
        vuaGoi = true
    }

    /** Đọc nhật ký cuộc gọi thật của máy. */
    private fun taiLichSu() {
        if (checkSelfPermission(Manifest.permission.READ_CALL_LOG) != PackageManager.PERMISSION_GRANTED) return
        thread { // nhật ký dài, đọc ở luồng phụ để nút bấm không bị khựng
            val kq = docNhatKy()
            runOnUiThread {
                nhatKy = kq
                boLichSu.quenTen()
                locLichSu()
            }
        }
    }

    /** Lọc theo tab đang chọn và số đang tìm. */
    private fun locLichSu() {
        fun chuSo(x: String) = x.filter { it.isDigit() || it in "+*#" }.replaceFirst("+84", "0")
        val tu = chuSo(oTimSo.text.toString())
        val khop = nhatKy.asSequence()
            .filter { !chiGoiNho || it.loai == CallLog.Calls.MISSED_TYPE }
            .filter { tu.isEmpty() || chuSo(it.so).contains(tu) }
            .take(gioiHan + 1) // lấy dư 1 để biết còn nữa hay không
            .toList()
        conNua = khop.size > gioiHan
        hienThi.clear()
        hienThi.addAll(khop.take(gioiHan))
        soTrongLichSu.clear()
        soTrongLichSu.addAll(hienThi.map { it.so })
        boLichSu.notifyDataSetChanged()
        khongCo.visibility = if (hienThi.isEmpty()) View.VISIBLE else View.GONE
    }

    /** Đổi tab hoặc đổi từ khoá: quay về 100 cuộc gọi đầu. */
    private fun locTuDau() {
        gioiHan = MOI_LAN
        locLichSu()
        lichSu.setSelection(0)
    }

    private fun chonTab(goiNho: Boolean) {
        chiGoiNho = goiNho
        for ((tab, chon) in listOf(tabGanDay to !goiNho, tabGoiNho to goiNho)) {
            tab.setTypeface(null, if (chon) Typeface.BOLD else Typeface.NORMAL)
            val mau = if (goiNhoTab(tab)) DO else NEON
            tab.setTextColor(if (chon) mau else Color.GRAY)
            tab.setShadowLayer((if (chon) 16f else 0f) * BONG, 0f, 0f, mau)
            tab.paintFlags = if (chon) tab.paintFlags or Paint.UNDERLINE_TEXT_FLAG
            else tab.paintFlags and Paint.UNDERLINE_TEXT_FLAG.inv()
        }
        locTuDau()
    }

    private fun goiNhoTab(tab: TextView) = tab === tabGoiNho

    /** Bấm nút kính lúp: hiện ô Tìm số và mở bàn phím; bấm lần nữa thì ẩn và quên từ khoá. */
    private fun hienNutTim() {
        if (oTimSo.visibility == View.VISIBLE) {
            oTimSo.text.clear()
            thoiTim()
            oTimSo.visibility = View.GONE
        } else {
            oTimSo.visibility = View.VISIBLE
            oTimSo.requestFocus() // gõ bằng bàn phím số của app, không mở bàn phím hệ thống
        }
    }

    private fun thoiTim() {
        oTimSo.clearFocus()
        getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(oTimSo.windowToken, 0)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (oTimSo.hasFocus()) {
            oTimSo.text.clear()
            thoiTim()
            oTimSo.visibility = View.GONE
        } else {
            super.onBackPressed()
        }
    }

    private fun bao(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
}
