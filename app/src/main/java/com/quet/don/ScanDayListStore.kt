package com.quet.don

import android.content.Context
import org.json.JSONObject
import java.io.File

/**
 * Danh sach ma tren man hinh chinh, luu trong FILE de khong mat khi thoat app.
 * Moi ma chi duoc giu TOI DA 20 GIO ke tu luc quet, qua han thi tu bi bo.
 * Moi muc: id (= thoi diem, ms), noi dung ma, duong dan anh (neu co chup).
 */
object ScanDayListStore {

    data class Row(val id: Long, val content: String, val photo: String?)

    private const val FILE_NAME = "scan_day_list.jsonl"
    private val lock = Any()

    /** Thoi gian giu toi da cua moi ma. */
    const val KEEP_MS = 20L * 60L * 60L * 1000L

    /** Moi nhat dung dau. Muc qua 20 gio bi loai (va file duoc ghi lai gon). */
    fun load(c: Context): List<Row> = synchronized(lock) { loadLocked(c) }

    fun add(c: Context, row: Row) = synchronized(lock) {
        val rows = loadLocked(c).toMutableList() // moi nhat truoc
        rows.add(0, row)
        writeLocked(c, rows)
    }

    fun setPhoto(c: Context, id: Long, photo: String) = synchronized(lock) {
        val rows = loadLocked(c).map { if (it.id == id) it.copy(photo = photo) else it }
        writeLocked(c, rows)
    }

    /** Xoa het danh sach tren man hinh quet. */
    fun clear(c: Context) = synchronized(lock) { file(c).delete() }

    private fun file(c: Context) = File(c.applicationContext.filesDir, FILE_NAME)

    private fun loadLocked(c: Context): List<Row> {
        val f = file(c)
        if (!f.exists()) return emptyList()
        val since = System.currentTimeMillis() - KEEP_MS
        val all = ArrayList<Row>()
        try {
            f.forEachLine(Charsets.UTF_8) { line ->
                if (line.isBlank()) return@forEachLine
                try {
                    val o = JSONObject(line)
                    all.add(Row(o.getLong("id"), o.getString("content"), if (o.has("photo")) o.getString("photo") else null))
                } catch (ignored: Exception) { }
            }
        } catch (ignored: Exception) { }
        val kept = all.filter { it.id >= since }
        if (kept.size != all.size) writeLocked(c, kept.asReversed())
        return kept.asReversed()
    }

    /** [rows] moi nhat truoc; file luu cu nhat truoc. */
    private fun writeLocked(c: Context, rows: List<Row>) {
        try {
            val sb = StringBuilder()
            for (r in rows.asReversed()) {
                val o = JSONObject().put("id", r.id).put("content", r.content)
                if (r.photo != null) o.put("photo", r.photo)
                sb.append(o.toString()).append('\n')
            }
            val f = file(c)
            val tmp = File(f.parentFile, "$FILE_NAME.tmp")
            tmp.writeText(sb.toString(), Charsets.UTF_8)
            if (!tmp.renameTo(f)) { f.writeText(sb.toString(), Charsets.UTF_8); tmp.delete() }
        } catch (ignored: Exception) { }
    }
}
