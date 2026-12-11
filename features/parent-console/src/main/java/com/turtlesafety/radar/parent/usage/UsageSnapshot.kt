package com.turtlesafety.radar.parent.usage

data class AppUsageEntry(
    val packageName: String,
    val label: String,
    val foregroundMillis: Long,
)

/** OS が保持するイベントから求めたアプリ利用時間の概算。端末の画面時間ではない。 */
data class UsageSnapshot(
    val accessGranted: Boolean,
    val entries: List<AppUsageEntry> = emptyList(),
    val queriedAtMillis: Long = System.currentTimeMillis(),
    val errorMessage: String? = null,
)
