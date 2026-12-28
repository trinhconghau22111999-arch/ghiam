import sys
base = "app/src/main/java/com/example/goidien/"
def edit(path, pairs):
    s = open(base + path, encoding="utf-8").read()
    for old, new in pairs:
        n = s.count(old)
        assert n == 1, f"{path}: count={n} for {old[:70]!r}"
        s = s.replace(old, new)
    open(base + path, "w", encoding="utf-8").write(s)

edit("GiaoDien.kt", [
    ('val CAC_TRANG_GOI = listOf("Mẫu 1 (mặc định)", "Mẫu 2 - xanh sáng", "Mẫu 3 - xám mờ")',
     'val CAC_TRANG_GOI = listOf("Mẫu 1", "Mẫu 2 - xanh sáng", "Mẫu 3 - xám mờ", "Hệ thống (mặc định)")'),
    ('    get() = luu().getInt("trang_goi", 0).coerceIn(0, CAC_TRANG_GOI.lastIndex)\n    set(v) = luu().edit().putInt("trang_goi", v).apply()\n',
     '    get() = luu().getInt("trang_goi", CAC_TRANG_GOI.lastIndex).coerceIn(0, CAC_TRANG_GOI.lastIndex)\n    set(v) = luu().edit().putInt("trang_goi", v).apply()\n\n'
     '/** Chọn « Hệ thống »: app không hiện giao diện gọi nữa, tắt hẳn 3 mẫu. */\n'
     'val Context.giaoDienHeThong: Boolean\n    get() = trangGoi == CAC_TRANG_GOI.lastIndex\n'),
])

edit("CuocGoiService.kt", [
    ('        if (call == null || trangGoiDangMo || call.state == Call.STATE_RINGING ||\n',
     '        if (giaoDienHeThong || call == null || trangGoiDangMo || call.state == Call.STATE_RINGING ||\n'),
    ('        GoiLai.themCuoc(call)\n        GoiLai2.themCuoc(call)\n        GoiLai3.themCuoc(call)\n        baoHieu()\n        startActivity(manHinh().addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))\n',
     '        if (!giaoDienHeThong) {\n            GoiLai.themCuoc(call)\n            GoiLai2.themCuoc(call)\n            GoiLai3.themCuoc(call)\n        }\n        baoHieu()\n        if (!giaoDienHeThong) startActivity(manHinh().addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))\n'),
])

edit("CaiDatActivity.kt", [
    ('''            .setSingleChoiceItems(CAC_TRANG_GOI.toTypedArray(), trangGoi) { hop, i ->
                trangGoi = i
                hop.dismiss()
                recreate()
            }
            .show()
    }
''', '''            .setSingleChoiceItems(CAC_TRANG_GOI.toTypedArray(), trangGoi) { hop, i ->
                trangGoi = i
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
'''),
])
print("ok")
