base = "app/src/main/java/com/example/goidien/"
def edit(path, pairs):
    s = open(base + path, encoding="utf-8").read()
    for old, new in pairs:
        n = s.count(old)
        assert n == 1, f"{path}: count={n} for {old[:70]!r}"
        s = s.replace(old, new)
    open(base + path, "w", encoding="utf-8").write(s)

# 1. Hàm bật/tắt thành phần gọi (dịch vụ gọi và màn hình gọi) theo chế độ
g = open(base + "GiaoDien.kt", encoding="utf-8").read()
imp = "import android.content.Context\n"
assert g.count(imp) == 1, g.count(imp)
g = g.replace(imp, imp + "import android.content.ComponentName\nimport android.content.pm.PackageManager\n")
anchor = "val Context.giaoDienHeThong: Boolean\n    get() = trangGoi == CAC_TRANG_GOI.lastIndex\n"
assert g.count(anchor) == 1
g = g.replace(anchor, anchor + '''
/** Chế độ Hệ thống: tắt dịch vụ gọi và màn hình gọi của app để máy dùng giao diện gọi của hệ thống; các chế độ khác thì bật lại. */
fun Context.apDungGiaoDienHeThong() {
    val trangThai = if (giaoDienHeThong) PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                    else PackageManager.COMPONENT_ENABLED_STATE_ENABLED
    listOf(CuocGoiService::class.java, GoiActivity::class.java).forEach { lop ->
        packageManager.setComponentEnabledSetting(ComponentName(this, lop), trangThai, PackageManager.DONT_KILL_APP)
    }
}
''')
open(base + "GiaoDien.kt", "w", encoding="utf-8").write(g)

# 2. Khi đổi Trang gọi thì áp dụng ngay
edit("CaiDatActivity.kt", [
    ("                trangGoi = i\n                hop.dismiss()\n",
     "                trangGoi = i\n                apDungGiaoDienHeThong()\n                hop.dismiss()\n"),
])

# 3. Khi mở app thì áp dụng theo trạng thái đã lưu
edit("MainActivity.kt", [
    ("        super.onCreate(savedInstanceState)\n",
     "        super.onCreate(savedInstanceState)\n        apDungGiaoDienHeThong()\n"),
])
print("ok")
