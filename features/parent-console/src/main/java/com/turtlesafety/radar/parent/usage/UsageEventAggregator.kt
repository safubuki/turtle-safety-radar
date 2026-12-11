package com.turtlesafety.radar.parent.usage

import java.time.Instant
import java.time.ZoneId

internal enum class UsageEventType {
    FOREGROUND, BACKGROUND, STOPPED, SCREEN_ON, SCREEN_OFF,
    LOCKED, UNLOCKED, SHUTDOWN, STARTUP,
}

internal data class AppUsageEvent(
    val timestampMillis: Long,
    val type: UsageEventType,
    val packageName: String? = null,
    val className: String? = null,
)

internal data class UsageAggregation(
    val foregroundMillis: Map<String, Long>,
    val historyIncomplete: Boolean,
)

internal fun startOfLocalDay(nowMillis: Long, zone: ZoneId = ZoneId.systemDefault()): Long =
    Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
        .atStartOfDay(zone).toInstant().toEpochMilli()

/**
 * Android への依存を持たない区間集計。
 *
 * startMillis より前のイベントは開始時点の状態復元に使い、時間は対象区間へ切り詰める。
 * 同じアプリの複数 Activity の重複は一度だけ数える。Android 10 以降の同時 RESUMED は
 * アプリごとに数えるため、アプリ合計は端末の画面時間と一致するとは限らない。
 * Android 8 に画面イベントはないので、BACKGROUND による終了が計測の根拠になる。
 */
internal object UsageEventAggregator {
    fun aggregate(
        events: List<AppUsageEvent>,
        startMillis: Long,
        endMillis: Long,
        supportsMultiResume: Boolean,
    ): UsageAggregation {
        require(endMillis >= startMillis)
        val packages = mutableMapOf<String, PackageSession>()
        val totals = mutableMapOf<String, Long>()
        var screenOn = true
        var locked = false
        var shutdown = false
        var incomplete = false

        fun close(packageName: String, session: PackageSession, timestamp: Long) {
            val openedAt = session.openedAt ?: return
            val duration = (minOf(timestamp, endMillis) - maxOf(openedAt, startMillis))
                .coerceAtLeast(0L)
            if (duration > 0L) totals[packageName] = (totals[packageName] ?: 0L) + duration
            session.openedAt = null
        }

        fun open(session: PackageSession, timestamp: Long) {
            if (session.activities.isNotEmpty() && screenOn && !locked && !shutdown &&
                session.openedAt == null
            ) session.openedAt = timestamp
        }

        fun closeAll(timestamp: Long) {
            packages.forEach { (name, session) -> close(name, session, timestamp) }
        }

        fun openAll(timestamp: Long) {
            packages.values.forEach { open(it, timestamp) }
        }

        // sortedBy は安定ソート。同一時刻のイベントは OS が返した順序を維持する。
        for (event in events.sortedBy { it.timestampMillis }) {
            val timestamp = event.timestampMillis
            if (timestamp > endMillis) continue
            when (event.type) {
                UsageEventType.FOREGROUND -> {
                    if (shutdown) continue
                    val name = event.packageName?.takeIf { it.isNotBlank() } ?: continue
                    if (!supportsMultiResume) {
                        packages.filterKeys { it != name }.forEach { (otherName, other) ->
                            close(otherName, other, timestamp)
                            other.activities.clear()
                        }
                    }
                    val session = packages.getOrPut(name) { PackageSession() }
                    val activity = event.className.orEmpty()
                    session.knownActivities.add(activity)
                    session.activities.add(activity)
                    open(session, timestamp)
                }
                UsageEventType.BACKGROUND, UsageEventType.STOPPED -> {
                    if (shutdown) continue
                    val name = event.packageName?.takeIf { it.isNotBlank() } ?: continue
                    val session = packages.getOrPut(name) { PackageSession() }
                    val activity = event.className.orEmpty()
                    // className のない旧端末のイベントはパッケージ全体の終了として扱う。
                    if (activity.isEmpty()) {
                        if (session.knownActivities.isEmpty() && timestamp >= startMillis) {
                            incomplete = true
                        }
                        session.activities.clear()
                    } else {
                        if (activity !in session.knownActivities &&
                            "" !in session.knownActivities && timestamp >= startMillis
                        ) {
                            incomplete = true
                        }
                        session.activities.remove(activity)
                        // 先行する RESUMED の className が欠けている場合の終了。
                        session.activities.remove("")
                    }
                    session.knownActivities.add(activity)
                    if (session.activities.isEmpty()) close(name, session, timestamp)
                }
                UsageEventType.SCREEN_OFF -> {
                    closeAll(timestamp)
                    screenOn = false
                }
                UsageEventType.SCREEN_ON -> {
                    screenOn = true
                    openAll(timestamp)
                }
                UsageEventType.LOCKED -> {
                    closeAll(timestamp)
                    locked = true
                }
                UsageEventType.UNLOCKED -> {
                    locked = false
                    openAll(timestamp)
                }
                UsageEventType.SHUTDOWN -> {
                    closeAll(timestamp)
                    packages.clear()
                    shutdown = true
                }
                UsageEventType.STARTUP -> {
                    // SHUTDOWN が欠けた再起動の直前の終了時刻は不明。開いた区間は捨てる。
                    if (packages.values.any { it.openedAt != null } && timestamp >= startMillis) {
                        incomplete = true
                    }
                    packages.clear()
                    shutdown = false
                    screenOn = true
                    locked = false
                }
            }
        }
        closeAll(endMillis)
        return UsageAggregation(totals.toMap(), incomplete)
    }

    private class PackageSession {
        val activities = mutableSetOf<String>()
        val knownActivities = mutableSetOf<String>()
        var openedAt: Long? = null
    }
}
