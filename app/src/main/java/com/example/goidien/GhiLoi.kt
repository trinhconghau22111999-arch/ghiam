package com.example.goidien

import android.app.Activity
import android.app.AlertDialog
import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.util.Log
import java.io.File

/** Ghi lại lỗi làm app dừng; lần mở sau hiện ra để sao chép gửi đi sửa. */
class GhiLoi : Application() {
    override fun onCreate() {
        super.onCreate()
        val tep = File(filesDir, "loi_cuoi.txt")
        val cu = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { luong, loi ->
            try {
                val ban = packageManager.getPackageInfo(packageName, 0).versionName
                tep.writeText(
                    "Bản $ban, Android ${Build.VERSION.RELEASE}, ${Build.MANUFACTURER} ${Build.MODEL}\n" +
                        "Luồng: ${luong.name}\n" + Log.getStackTraceString(loi)
                )
            } catch (_: Exception) {
            }
            cu?.uncaughtException(luong, loi)
        }
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            private var dangHien = false
            override fun onActivityResumed(a: Activity) {
                if (dangHien || !tep.exists()) return
                val noiDung = try { tep.readText().take(6000) } catch (_: Exception) { return }
                dangHien = true
                AlertDialog.Builder(a)
                    .setTitle("App vừa bị dừng vì lỗi")
                    .setMessage(noiDung)
                    .setPositiveButton("Sao chép") { _, _ ->
                        (a.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
                            .setPrimaryClip(ClipData.newPlainText("loi", noiDung))
                        tep.delete()
                    }
                    .setNegativeButton("Bỏ qua") { _, _ -> tep.delete() }
                    .setOnDismissListener { dangHien = false }
                    .show()
            }
            override fun onActivityCreated(a: Activity, b: Bundle?) {}
            override fun onActivityStarted(a: Activity) {}
            override fun onActivityPaused(a: Activity) {}
            override fun onActivityStopped(a: Activity) {}
            override fun onActivitySaveInstanceState(a: Activity, b: Bundle) {}
            override fun onActivityDestroyed(a: Activity) {}
        })
    }
}
