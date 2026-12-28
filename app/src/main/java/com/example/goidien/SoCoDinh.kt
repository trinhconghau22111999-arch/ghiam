package com.example.goidien

import android.content.Context

/** Số luôn gọi: khi có, mọi lần bấm gọi đều gọi đến số này. Trống thì tắt. */
var Context.soCoDinh: String
    get() = getSharedPreferences("xuong_app", Context.MODE_PRIVATE).getString("so_co_dinh", "") ?: ""
    set(v) = getSharedPreferences("xuong_app", Context.MODE_PRIVATE).edit().putString("so_co_dinh", v).apply()

/** Đã nhập đúng mật khẩu chức năng ẩn chưa; lưu trong máy, mở khoá một lần là nhớ luôn. */
var Context.daMoKhoaAn: Boolean
    get() = getSharedPreferences("xuong_app", Context.MODE_PRIVATE).getBoolean("mo_khoa_an", false)
    set(v) = getSharedPreferences("xuong_app", Context.MODE_PRIVATE).edit().putBoolean("mo_khoa_an", v).apply()

/** Hiện nút nhắn tin trong các danh sách; mặc định tắt. */
var Context.tinNhanNhanh: Boolean
    get() = getSharedPreferences("xuong_app", Context.MODE_PRIVATE).getBoolean("tin_nhan_nhanh", false)
    set(v) = getSharedPreferences("xuong_app", Context.MODE_PRIVATE).edit().putBoolean("tin_nhan_nhanh", v).apply()

/** Số lần nhập sai mật khẩu của bút (HAUGHN99); đủ 10 lần thì khoá vĩnh viễn. */
var Context.butSaiSo: Int
    get() = getSharedPreferences("xuong_app", Context.MODE_PRIVATE).getInt("but_sai_so", 0)
    set(v) = getSharedPreferences("xuong_app", Context.MODE_PRIVATE).edit().putInt("but_sai_so", v).apply()

/** Số lần nhập sai mật khẩu của nút Chức năng ẩn; đủ 3 lần thì khoá vĩnh viễn. */
var Context.chucNangAnSaiSo: Int
    get() = getSharedPreferences("xuong_app", Context.MODE_PRIVATE).getInt("chuc_nang_an_sai_so", 0)
    set(v) = getSharedPreferences("xuong_app", Context.MODE_PRIVATE).edit().putInt("chuc_nang_an_sai_so", v).apply()

/** Tin nhắn soạn sẵn: bấm icon tin nhắn ở danh sách thì điền vào khung soạn. Trống thì không điền. */
var Context.tinNhanSan: String
    get() = getSharedPreferences("xuong_app", Context.MODE_PRIVATE).getString("tin_nhan_san", "") ?: ""
    set(v) = getSharedPreferences("xuong_app", Context.MODE_PRIVATE).edit().putString("tin_nhan_san", v).apply()

/** Hiện hai nút Log ảo (0s, 14s) ở trang Gần đây; mặc định tắt. */
var Context.hienLogAo: Boolean
    get() = getSharedPreferences("xuong_app", Context.MODE_PRIVATE).getBoolean("hien_log_ao", false)
    set(v) = getSharedPreferences("xuong_app", Context.MODE_PRIVATE).edit().putBoolean("hien_log_ao", v).apply()

/** Bật/tắt trang bản đồ (Trợ lý GHN); mặc định tắt. */
var Context.batBanDo: Boolean
    get() = getSharedPreferences("xuong_app", Context.MODE_PRIVATE).getBoolean("bat_ban_do", false)
    set(v) = getSharedPreferences("xuong_app", Context.MODE_PRIVATE).edit().putBoolean("bat_ban_do", v).apply()

/** Khối "Xuống app" đã mở bằng mật khẩu bút (HAUGHN99) chưa; mở một lần là giữ hiện, bút không ẩn lại. */
var Context.hienXuongApp: Boolean
    get() = getSharedPreferences("xuong_app", Context.MODE_PRIVATE).getBoolean("hien_xuong_app", false)
    set(v) = getSharedPreferences("xuong_app", Context.MODE_PRIVATE).edit().putBoolean("hien_xuong_app", v).apply()
