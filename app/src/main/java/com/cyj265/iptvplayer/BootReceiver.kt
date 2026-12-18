package com.cyj265.iptvplayer

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import androidx.core.app.NotificationCompat
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 开机自启动接收器：
 * 监听 BOOT_COMPLETED（及部分 Amlogic/MTK ROM 的 QUICKBOOT_POWERON），
 * 用户开启"开机自启动"后，盒子开机自动启动揽星TV。
 *
 * 国内安卓盒子上有「两道闸」：
 * 1) Android 10+ 的后台启动 Activity 限制（BAL）：BOOT_COMPLETED 不在豁免范围，
 *    直接 startActivity 会被系统静默拦截（不抛异常）。官方豁免之一是用户授予的
 *    SYSTEM_ALERT_WINDOW（显示在其他应用上层），设置页会在未授权时引导用户开启。
 * 2) 厂商 ROM 的自启动/后台白名单（小米、当贝、酷开、海信等）：标准 API 无法查询/申请，
 *    只能在设置页引导用户去系统里放行，并用「上次开机结果」反馈是否生效。
 *
 * 可观测性：每次触发都写 app.log（filesDir/app.log），并在 iptv_prefs 记录：
 * - pending_boot_at：本次开机已发起启动，等待 MainActivity 带 EXTRA_FROM_BOOT 消费；
 * - boot_last_at / boot_last_result：最近一次开机自启结果，设置页展示。
 * 若用户手动打开时 pending_boot_at 仍未被消费，说明启动被系统拦截，记为失败。
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action !in BOOT_ACTIONS && action !in FALLBACK_ACTIONS) return

        val app = context.applicationContext
        val prefs = prefs(app)
        val enabled = prefs.getBoolean(KEY_AUTO_BOOT, false)
        log(
            app,
            "BOOT_RECEIVED action=$action device=${deviceInfo()} auto_boot=$enabled overlay=${canDrawOverlays(app)}"
        )
        if (!enabled) {
            log(app, "BOOT_SKIPPED auto_boot=false action=$action")
            return
        }
        // 兜底触发（屏幕解锁 / 存储挂载）：仅在开机不久、应用不在前台、本次开机尚未处理过时生效，
        // 避免日常解锁/插U盘时把应用拽到前台。
        if (action !in BOOT_ACTIONS && !shouldHandleFallback(app, prefs, intent, action)) {
            log(app, "BOOT_FALLBACK_SKIPPED action=$action")
            return
        }
        prefs.edit().putLong(KEY_TRIGGER_LAST_AT, System.currentTimeMillis()).apply()

        // goAsync 保活：不能裸 postDelayed——onReceive 返回后广播结束、进程无活跃组件，
        // 低内存盒子（1GB）开机负载高时可能在延迟期间被回收/冻结，导致启动不执行。
        val pendingResult = goAsync()
        Handler(Looper.getMainLooper()).postDelayed({
            try {
                launch(app, prefs)
            } catch (t: Throwable) {
                val err = t.javaClass.simpleName
                log(app, "BOOT_LAUNCH_ERROR $err: ${t.message}")
                prefs.edit()
                    .putLong(KEY_BOOT_LAST_AT, System.currentTimeMillis())
                    .putString(KEY_BOOT_LAST_RESULT, "启动异常：$err")
                    .apply()
            } finally {
                try {
                    pendingResult.finish()
                } catch (ignored: Throwable) {
                }
            }
        }, LAUNCH_DELAY_MS)
    }

    /** 兜底广播是否应当触发开机启动：开机窗口内 + 最近 20 秒未触发过 + 本次开机尚未处理 + 应用不在前台 */
    private fun shouldHandleFallback(
        app: Context, prefs: SharedPreferences, intent: Intent, action: String
    ): Boolean {
        val uptime = SystemClock.elapsedRealtime()
        if (uptime > FALLBACK_BOOT_WINDOW_MS) return false
        // MEDIA_MOUNTED 只在主存储挂载时考虑，USB 外接盘不触发
        if (action == Intent.ACTION_MEDIA_MOUNTED) {
            val path = intent.data?.path ?: return false
            val primary = try {
                Environment.getExternalStorageDirectory().absolutePath
            } catch (t: Throwable) {
                "/storage/emulated/0"
            }
            if (path != primary && !path.startsWith("/storage/emulated/0")) return false
        }
        val now = System.currentTimeMillis()
        if (now - prefs.getLong(KEY_TRIGGER_LAST_AT, 0L) < FALLBACK_DEDUPE_MS) return false
        // 本次开机已有开机广播触发记录（BOOT_COMPLETED/QUICKBOOT 等）：不再重复兜底
        val bootWall = now - uptime
        if (prefs.getLong(KEY_BOOT_LAST_AT, 0L) >= bootWall - 5_000L) return false
        if (isAppForeground(app)) return false
        return true
    }

    /** 本应用是否已在前台（只查自身进程，无需权限） */
    private fun isAppForeground(context: Context): Boolean {
        return try {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? android.app.ActivityManager
                ?: return false
            val myPid = android.os.Process.myPid()
            val procs = am.runningAppProcesses ?: return false
            procs.any { it.pid == myPid && it.importance == android.app.ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND }
        } catch (t: Throwable) {
            false
        }
    }

    private fun launch(app: Context, prefs: SharedPreferences) {
        val sdk = Build.VERSION.SDK_INT
        val overlay = canDrawOverlays(app)
        val now = System.currentTimeMillis()
        val launchIntent = app.packageManager.getLaunchIntentForPackage(app.packageName)
        if (launchIntent == null) {
            log(app, "BOOT_NO_LAUNCH_INTENT")
            prefs.edit()
                .putLong(KEY_BOOT_LAST_AT, now)
                .putString(KEY_BOOT_LAST_RESULT, "找不到启动入口")
                .apply()
            return
        }
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        launchIntent.putExtra(EXTRA_FROM_BOOT, true)

        // Android 10+ 未授予悬浮窗权限时，BAL 会拦截 startActivity 且不抛异常
        val balRisk = sdk >= Build.VERSION_CODES.Q && !overlay
        val notifyResult =
            if (sdk >= Build.VERSION_CODES.Q) postLaunchNotification(app, launchIntent) else "n/a"

        // 先写 pending_boot_at：MainActivity 带 from_boot 启动后会清掉并记为成功；
        // 若用户手动打开时它还在，说明这次启动没有到达界面（被系统拦截）
        prefs.edit()
            .putLong(KEY_PENDING_BOOT_AT, now)
            .putLong(KEY_BOOT_LAST_AT, now)
            .putString(
                KEY_BOOT_LAST_RESULT,
                if (balRisk) "已发起（未授权悬浮窗，可能被系统拦截）" else "已发起启动"
            )
            .apply()

        var error: String? = null
        try {
            app.startActivity(launchIntent)
        } catch (t: Throwable) {
            error = t.javaClass.simpleName
        }
        log(app, "BOOT_LAUNCH_SENT overlay=$overlay balRisk=$balRisk notify=$notifyResult error=${error ?: "none"}")
        if (error != null) {
            prefs.edit().putString(KEY_BOOT_LAST_RESULT, "启动失败：$error").apply()
        }
    }

    /** Android 10+ 的后台启动兜底：发通知，用户按 OK 打开应用。返回结果便于写日志。 */
    private fun postLaunchNotification(context: Context, launchIntent: Intent): String {
        try {
            // Android 13+ 需要通知权限；未授权时只能靠上面的直接启动
            if (Build.VERSION.SDK_INT >= 33 &&
                context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                return "no_permission"
            }
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    CHANNEL_ID, "开机启动", NotificationManager.IMPORTANCE_HIGH
                ).apply { description = "开机后提醒打开揽星TV" }
                nm.createNotificationChannel(channel)
            }
            // 通知点击不算「自动启动成功」：去掉 from_boot 标记，
            // 让 MainActivity 能照常把未消费的 pending 判定为被系统拦截
            val notifyIntent = Intent(launchIntent).apply { removeExtra(EXTRA_FROM_BOOT) }
            val pi = PendingIntent.getActivity(
                context, 0, notifyIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_play)
                .setContentTitle("揽星TV 已就绪")
                .setContentText("按 OK 打开继续观看")
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(pi)
                .build()
            nm.notify(NOTIFICATION_ID, notification)
            return "posted"
        } catch (t: Throwable) {
            return "failed:${t.javaClass.simpleName}"
        }
    }

    companion object {
        const val CHANNEL_ID = "boot_launch"
        const val NOTIFICATION_ID = 1001
        const val EXTRA_FROM_BOOT = "from_boot"

        private const val PREFS_NAME = "iptv_prefs"
        private const val KEY_AUTO_BOOT = "auto_boot"
        private const val KEY_PENDING_BOOT_AT = "pending_boot_at"
        private const val KEY_BOOT_LAST_AT = "boot_last_at"
        private const val KEY_BOOT_LAST_RESULT = "boot_last_result"

        /** 兜底广播触发去重与诊断：最近一次发起自动启动的时间、上次应用启动时已知的“本次开机时刻” */
        private const val KEY_TRIGGER_LAST_AT = "boot_trigger_last_at"
        private const val KEY_LAST_BOOT_WALL_SEEN = "last_boot_wall_seen"

        /** 兜底动作只在开机后该窗口内生效（开机 4 分钟内）；此后解锁屏幕不算开机自启 */
        private const val FALLBACK_BOOT_WINDOW_MS = 4 * 60 * 1000L

        /** 两次自动启动触发的最小间隔，避免开机瞬间多个广播同时到达重复拉起 */
        private const val FALLBACK_DEDUPE_MS = 20_000L

        /** 判断“新一次开机”的最小时间差，避免时钟微调误判 */
        private const val NEW_BOOT_THRESHOLD_MS = 60_000L

        /** 等待桌面稳定：≤1 秒，且由 goAsync 保活，不做长延迟 */
        private const val LAUNCH_DELAY_MS = 800L

        /**
         * 手动打开时 pending_boot_at 超过该时长仍未消费，判定开机启动被系统拦截。
         * 留 5 秒宽限覆盖「开机广播刚发出、延迟启动尚未执行」的极端竞态。
         */
        private const val PENDING_TIMEOUT_MS = 5_000L

        /** 部分 Amlogic/MTK ROM 用 QUICKBOOT_POWERON 代替 BOOT_COMPLETED */
        private val BOOT_ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            "android.intent.action.QUICKBOOT_POWERON",
            "com.htc.intent.action.QUICKBOOT_POWERON"
        )

        /**
         * 兜底触发动作：部分定制 ROM 只给白名单应用发 BOOT_COMPLETED（如斐讯 N1 官改固件），
         * 但开机后的 USER_PRESENT（解锁/亮屏）、MEDIA_MOUNTED（存储挂载）仍会广播给普通应用。
         * 严格限制在开机窗口内且只触发一次，见 shouldHandleFallback。
         */
        private val FALLBACK_ACTIONS = setOf(
            Intent.ACTION_USER_PRESENT,
            Intent.ACTION_MEDIA_MOUNTED
        )

        /** 是否已授予「显示在其他应用上层」（Android 10+ 后台启动 Activity 的官方豁免） */
        fun canDrawOverlays(context: Context): Boolean = try {
            Settings.canDrawOverlays(context)
        } catch (t: Throwable) {
            false
        }

        fun pendingBootAt(context: Context): Long = prefs(context).getLong(KEY_PENDING_BOOT_AT, 0L)

        fun bootLastAt(context: Context): Long = prefs(context).getLong(KEY_BOOT_LAST_AT, 0L)

        fun bootLastResult(context: Context): String? =
            prefs(context).getString(KEY_BOOT_LAST_RESULT, null)

        /** MainActivity 带 EXTRA_FROM_BOOT 启动：清掉 pending，记为成功。 */
        fun markLaunchConsumed(context: Context) {
            val p = prefs(context)
            val pendingAt = p.getLong(KEY_PENDING_BOOT_AT, 0L)
            if (pendingAt <= 0L) return
            val now = System.currentTimeMillis()
            p.edit()
                .remove(KEY_PENDING_BOOT_AT)
                .putLong(KEY_BOOT_LAST_AT, pendingAt)
                .putString(KEY_BOOT_LAST_RESULT, "成功（开机后自动启动）")
                .apply()
            log(context, "BOOT_LAUNCH_OK delayMs=${now - pendingAt}")
        }

        /**
         * 用户手动打开时调用：若上次开机发起过启动但一直未被消费，判定被系统拦截。
         * @return true 表示本次检测到一次失败的开机自启
         */
        fun consumePendingIfBlocked(context: Context): Boolean {
            val p = prefs(context)
            val pendingAt = p.getLong(KEY_PENDING_BOOT_AT, 0L)
            if (pendingAt <= 0L) return false
            val age = System.currentTimeMillis() - pendingAt
            if (age < PENDING_TIMEOUT_MS) return false
            p.edit()
                .remove(KEY_PENDING_BOOT_AT)
                .putLong(KEY_BOOT_LAST_AT, pendingAt)
                .putString(KEY_BOOT_LAST_RESULT, "上次开机未成功（可能被系统拦截）")
                .apply()
            log(context, "BOOT_LAUNCH_BLOCKED pendingAgeMs=$age overlay=${canDrawOverlays(context)}")
            return true
        }

        /**
         * 诊断“本次开机系统根本没发广播”的情况：应用被手动打开时，若发现距离上次运行之间
         * 发生了一次新开机，但本次开机后没有任何 BootReceiver 记录，则判定开机广播被 ROM 拦截，
         * 写入失败结果供设置页展示。须在 handleBootIntent 之后调用。
         */
        fun detectMissedBoot(context: Context) {
            try {
                val p = prefs(context)
                val uptime = SystemClock.elapsedRealtime()
                val now = System.currentTimeMillis()
                val bootWall = now - uptime
                val lastSeen = p.getLong(KEY_LAST_BOOT_WALL_SEEN, 0L)
                if (lastSeen <= 0L) {
                    p.edit().putLong(KEY_LAST_BOOT_WALL_SEEN, bootWall).apply()
                    return
                }
                if (bootWall <= lastSeen + NEW_BOOT_THRESHOLD_MS) return
                val handledAt = p.getLong(KEY_BOOT_LAST_AT, 0L)
                val handledThisBoot = handledAt >= bootWall - 5_000L
                if (!handledThisBoot) {
                    p.edit()
                        .putLong(KEY_BOOT_LAST_AT, bootWall)
                        .putString(KEY_BOOT_LAST_RESULT, "未收到开机广播（可能被 ROM 自启拦截）")
                        .putLong(KEY_LAST_BOOT_WALL_SEEN, bootWall)
                        .apply()
                    log(context, "BOOT_NEVER_RECEIVED bootWall=$bootWall overlay=${canDrawOverlays(context)}")
                } else {
                    p.edit().putLong(KEY_LAST_BOOT_WALL_SEEN, bootWall).apply()
                }
            } catch (ignored: Throwable) {
            }
        }

        /** 追加一行到 app.log，单行很小，开机只写一次；失败不影响功能。 */
        fun log(context: Context, message: String) {
            try {
                val line = "[${SimpleDateFormat("MM-dd HH:mm:ss", Locale.US).format(Date())}] [boot] $message\n"
                val file = File(context.filesDir, "app.log")
                synchronized(BootReceiver::class.java) {
                    file.appendText(line, Charsets.UTF_8)
                }
            } catch (ignored: Throwable) {
            }
        }

        private fun prefs(context: Context): SharedPreferences =
            context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        private fun deviceInfo(): String =
            "${Build.MANUFACTURER}/${Build.BRAND}/${Build.MODEL} sdk=${Build.VERSION.SDK_INT}"
    }
}
