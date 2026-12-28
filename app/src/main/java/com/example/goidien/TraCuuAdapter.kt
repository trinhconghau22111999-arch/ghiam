package com.example.goidien

import android.content.ClipData
import android.content.ClipboardManager
import android.text.Spannable
import android.text.TextPaint
import android.text.method.LinkMovementMethod
import android.text.style.ClickableSpan
import android.text.style.ImageSpan
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

class LienHe(val ten: String, val so: String)

/** Kết quả tra cứu khi đang nhập số: chữ cái đầu, tên, số (tô màu đoạn khớp), nút nhắn tin và nút (i). */
class TraCuuAdapter(private val ctx: Context) : BaseAdapter() {

    private var ds = listOf<LienHe>()
    private var tu = ""

    fun dat(moi: List<LienHe>, soDangGo: String) {
        ds = moi
        tu = soDangGo
        notifyDataSetChanged()
    }

    override fun getCount() = ds.size
    override fun getItem(i: Int) = ds[i]
    override fun getItemId(i: Int) = i.toLong()

    override fun getView(i: Int, cu: View?, cha: ViewGroup): View {
        val l = ds[i]
        val chuCai = TextView(ctx).apply {
            text = l.ten.take(1).uppercase()
            textSize = 20f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(toi(NEON, 0.6f))
            }
        }
        val soTo = SpannableString(l.so).apply {
            val viTri = l.so.indexOf(tu)
            if (tu.isNotEmpty() && viTri >= 0) {
                setSpan(ForegroundColorSpan(NEON), viTri, viTri + tu.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }
        // Tên: biểu tượng copy nằm đầu dòng đầu, bấm vào là copy tên. Tên chiếm toàn bộ chiều ngang.
        val tenView = TextView(ctx).apply {
            val icon = ctx.getDrawable(R.drawable.ic_copy)!!.mutate().apply {
                setTint(NEON)
                setBounds(0, 0, ctx.dp(26), ctx.dp(26))
            }
            // Biểu tượng copy chỉ hiện khi nút nhắn tin đang bật (cùng cài đặt Tin nhắn nhanh)
            val coCopy = ctx.tinNhanNhanh
            val chuoi = SpannableString(if (coCopy) "  " + l.ten else l.ten)
            if (coCopy) {
                chuoi.setSpan(ImageSpan(icon, ImageSpan.ALIGN_BASELINE), 0, 1, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                chuoi.setSpan(object : ClickableSpan() {
                    override fun onClick(widget: View) {
                        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("ten", l.ten))
                        Toast.makeText(ctx, "Đã copy tên", Toast.LENGTH_SHORT).show()
                    }
                    override fun updateDrawState(ds: TextPaint) {
                        ds.isUnderlineText = false
                    }
                }, 0, 1, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            text = chuoi
            textSize = 23f
            setTextColor(CHU)
            movementMethod = LinkMovementMethod.getInstance()
        }
        // Avatar: 1 dòng tên thì nằm giữa dòng đó; từ 2 dòng trở lên thì nằm giữa dòng 1 và dòng 2
        tenView.addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
            val lay = (v as TextView).layout ?: return@addOnLayoutChangeListener
            val y = if (lay.lineCount <= 1) (lay.getLineTop(0) + lay.getLineBottom(0)) / 2f
                    else (lay.getLineBottom(0) + lay.getLineTop(1)) / 2f
            chuCai.translationY = y - ctx.dp(21)
        }
        val thongTin = ImageButton(ctx).apply {
            setImageResource(R.drawable.ic_thong_tin)
            setColorFilter(NEON)
            contentDescription = "Chi tiết"
            background = null
            isFocusable = false // để bấm vào dòng vẫn điền số
            setOnClickListener {
                ctx.startActivity(Intent(ctx, ChiTietActivity::class.java).putExtra("so", l.so))
            }
        }
        val tinNhan = ImageButton(ctx).apply {
            setImageResource(R.drawable.ic_tin_nhan)
            setColorFilter(NEON)
            contentDescription = "Nhắn tin"
            background = null
            isFocusable = false // để bấm vào dòng vẫn gọi
            setOnClickListener { ctx.nhanTin(l.so, ctx.tinNhanSan) }
        }
        // Hàng số điện thoại: số bên trái, các nút bên phải nằm cùng hàng với số
        val hangSo = ctx.hang().apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(TextView(ctx).apply {
                text = soTo
                textSize = 17f
                setTextColor(Color.GRAY)
            }, LinearLayout.LayoutParams(0, -2, 1f))
            if (ctx.batGhiChu && ctx.coGhiChu(l.so)) {
                val but = ImageButton(ctx).apply {
                    setImageResource(R.drawable.ic_but)
                    setColorFilter(CHU)
                    contentDescription = "Mở bản ghi"
                    background = ctx.khungNut()
                    isFocusable = false
                    setOnClickListener { ctx.moGhiChu(l.so) }
                }
                addView(but, LinearLayout.LayoutParams(ctx.dp(40), ctx.dp(40)).apply { rightMargin = ctx.dp(16) })
            }
            if (ctx.tinNhanNhanh) addView(tinNhan, LinearLayout.LayoutParams(ctx.dp(40), ctx.dp(40)).apply { rightMargin = ctx.dp(16) })
            addView(thongTin, LinearLayout.LayoutParams(ctx.dp(40), ctx.dp(40)))
        }
        val giua = ctx.cot().apply {
            addView(tenView)
            addView(hangSo, LinearLayout.LayoutParams(-1, -2))
        }
        return ctx.hang().apply {
            gravity = Gravity.TOP
            setPadding(ctx.dp(4), ctx.dp(10), 0, ctx.dp(6))
            clipToPadding = false // để avatar không bị cắt ở mép trên khi vẽ ngoài vùng padding
            addView(chuCai, LinearLayout.LayoutParams(ctx.dp(42), ctx.dp(42)).apply { gravity = Gravity.TOP })
            addView(giua, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = ctx.dp(14) })
        }
    }
}
