package com.cyj265.iptvplayer

import android.content.Context
import java.io.File

/**
 * 运行日志（filesDir/app.log）统一写入入口。
 *
 * 设置 → 调试 →「运行日志」开关控制是否记录日志：关闭后所有来源（启动、崩溃、
 * 播放错误、播放停滞快照、开机广播、更新链路）均停止写盘；已有日志保留，
 * 仍可查看、导出和清空。默认开启，与既有行为一致。
 */
object RuntimeLog {
    private const val PREFS_NAME = "settings"
    private const val KEY_ENABLED = "runtime_log_enabled"
    private const val MAX_SIZE = 500 * 1024L

    fun enabled(context: Context): Boolean =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_ENABLED, true)

    fun setEnabled(context: Context, enabled: Boolean) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    private fun file(context: Context): File = File(context.filesDir, "app.log")

    /** 追加一行/一段日志；开关关闭时直接返回 false，不做任何 IO。 */
    fun append(context: Context, text: String): Boolean {
        if (!enabled(context)) return false
        return try {
            val f = file(context)
            synchronized(this) {
                // 日志大小限制：超过 500KB 自动清空，避免长期使用占用过多存储空间
                if (f.exists() && f.length() > MAX_SIZE) f.delete()
                f.appendText(text, Charsets.UTF_8)
            }
            true
        } catch (ignored: Throwable) {
            false
        }
    }
}
