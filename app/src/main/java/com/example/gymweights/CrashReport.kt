package com.example.gymweights

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.util.Log
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.io.File

/** Записывает причину сбоя в файл и при следующем запуске показывает её на экране. */
object CrashReport {
    private fun file(a: Activity) = File(a.filesDir, "last-crash.txt")

    fun install(a: Activity) {
        val f = file(a)
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                val old = if (f.isFile) f.readText().take(6000) + "\n\n--- ошибка в следующем запуске ---\n" else ""
                f.writeText(old + "Версия ${BuildConfig.VERSION_NAME}, поток ${thread.name}\n" + Log.getStackTraceString(error))
            }
            previous?.uncaughtException(thread, error)
        }
    }

    fun pending(a: Activity): String? = runCatching { file(a).takeIf { it.isFile }?.readText() }.getOrNull()

    fun show(a: Activity, text: String) {
        val title = TextView(a).apply { this.text = "Приложение закрылось из-за ошибки"; textSize = 20f }
        val body = TextView(a).apply { this.text = text; textSize = 11f; setTextIsSelectable(true) }
        val copy = Button(a).apply {
            this.text = "Скопировать текст ошибки"
            setOnClickListener {
                (a.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("crash", text))
            }
        }
        val go = Button(a).apply {
            this.text = "Очистить и закрыть (потом откройте приложение сами)"
            setOnClickListener { file(a).delete(); a.finishAffinity() }
        }
        val column = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL; setPadding(32, 64, 32, 32)
            addView(title); addView(copy); addView(go); addView(body)
        }
        a.setContentView(ScrollView(a).apply { addView(column, ViewGroup.LayoutParams(-1, -2)) })
    }
}
