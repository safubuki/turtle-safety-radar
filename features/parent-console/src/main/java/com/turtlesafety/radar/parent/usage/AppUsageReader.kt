package com.turtlesafety.radar.parent.usage

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Process
import android.os.UserManager
import android.provider.Settings
import java.util.concurrent.ConcurrentHashMap

/** 特別アクセスで許可された、この端末の OS 利用履歴を読み取る。バックグラウンドで呼ぶ。 */
class AppUsageReader(context: Context) {
    private val context = context.applicationContext
    private val labels = ConcurrentHashMap<String, String>()

    fun hasAccess(): Boolean = try {
        val appOps = context.getSystemService(AppOpsManager::class.java)
        @Suppress("DEPRECATION")
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps?.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName,
            )
        } else {
            appOps?.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName,
            )
        }
        mode == AppOpsManager.MODE_ALLOWED
    } catch (_: RuntimeException) {
        false
    }

    fun readToday(nowMillis: Long = System.currentTimeMillis()): UsageSnapshot {
        if (!hasAccess()) return UsageSnapshot(accessGranted = false, queriedAtMillis = nowMillis)
        val userManager = context.getSystemService(UserManager::class.java)
        if (userManager?.isUserUnlocked == false) {
            return failure(nowMillis, "端末のロックを解除してから利用状況を更新してください。")
        }
        return try {
            val manager = context.getSystemService(UsageStatsManager::class.java)
                ?: return failure(nowMillis, "この端末では利用履歴を取得できません。")
            val startMillis = startOfLocalDay(nowMillis)
            // 前日から続く利用を復元する。日次バケットの totalTimeInForeground は使わない。
            val events = manager.queryEvents(startMillis - LOOKBACK_MILLIS, nowMillis)
                ?: return failure(nowMillis, "利用履歴が取得できません。端末のロックと権限を確認してください。")
            val records = mutableListOf<AppUsageEvent>()
            val event = UsageEvents.Event()
            while (events.hasNextEvent()) {
                if (!events.getNextEvent(event)) break
                val type = eventType(event.eventType) ?: continue
                records.add(AppUsageEvent(event.timeStamp, type, event.packageName, event.className))
            }
            val result = UsageEventAggregator.aggregate(
                records, startMillis, nowMillis,
                supportsMultiResume = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q,
            )
            val entries = result.foregroundMillis.map { (name, duration) ->
                AppUsageEntry(name, resolveLabel(name), duration)
            }.sortedWith(compareByDescending<AppUsageEntry> { it.foregroundMillis }.thenBy { it.label })
            val message = when {
                result.historyIncomplete -> "OS の利用履歴に欠けた記録があるため、確認できた時間のみ表示しています。"
                entries.isEmpty() -> "今日の利用記録をまだ確認できません。権限を確認し、少し待って更新してください。"
                else -> null
            }
            // 自分自身の利用も除外しない。空の履歴を「利用なし」や「安全」と断定しない。
            UsageSnapshot(true, entries, nowMillis, message)
        } catch (_: SecurityException) {
            UsageSnapshot(
                accessGranted = hasAccess(), queriedAtMillis = nowMillis,
                errorMessage = "利用履歴を読み取れませんでした。利用状況へのアクセス権限を確認してください。",
            )
        } catch (_: RuntimeException) {
            failure(nowMillis, "利用履歴の読み取りに失敗しました。少し待って更新してください。")
        }
    }

    fun openSettings() {
        val usageSettings = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(usageSettings)
        } catch (_: ActivityNotFoundException) {
            context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    private fun failure(nowMillis: Long, message: String) =
        UsageSnapshot(accessGranted = true, queriedAtMillis = nowMillis, errorMessage = message)

    private fun resolveLabel(packageName: String): String = labels.getOrPut(packageName) {
        try {
            @Suppress("DEPRECATION")
            val info = context.packageManager.getApplicationInfo(packageName, 0)
            context.packageManager.getApplicationLabel(info).toString().ifBlank { packageName }
        } catch (_: android.content.pm.PackageManager.NameNotFoundException) {
            packageName
        } catch (_: RuntimeException) {
            packageName
        }
    }

    @Suppress("DEPRECATION")
    private fun eventType(value: Int): UsageEventType? = when (value) {
        UsageEvents.Event.MOVE_TO_FOREGROUND -> UsageEventType.FOREGROUND
        UsageEvents.Event.MOVE_TO_BACKGROUND -> UsageEventType.BACKGROUND
        else -> when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.P -> when (value) {
                UsageEvents.Event.SCREEN_INTERACTIVE -> UsageEventType.SCREEN_ON
                UsageEvents.Event.SCREEN_NON_INTERACTIVE -> UsageEventType.SCREEN_OFF
                UsageEvents.Event.KEYGUARD_SHOWN -> UsageEventType.LOCKED
                UsageEvents.Event.KEYGUARD_HIDDEN -> UsageEventType.UNLOCKED
                else -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) when (value) {
                    UsageEvents.Event.ACTIVITY_STOPPED -> UsageEventType.STOPPED
                    UsageEvents.Event.DEVICE_SHUTDOWN -> UsageEventType.SHUTDOWN
                    UsageEvents.Event.DEVICE_STARTUP -> UsageEventType.STARTUP
                    else -> null
                } else null
            }
            else -> null
        }
    }

    private companion object {
        const val LOOKBACK_MILLIS = 24L * 60 * 60 * 1_000
    }
}
