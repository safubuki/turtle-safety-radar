package com.turtlesafety.radar.core.privacy

/** アプリ単位で短期の同一入力を間引く。保持内容はプロセスメモリ内だけで、件数と時間を制限する。 */
class InputDuplicateTracker(
    private val suppressionMillis: Long = 5_000L,
    private val maxEntries: Int = 64,
) {
    private data class Key(val packageName: String, val text: String)
    private val lastSeen = linkedMapOf<Key, Long>()

    @Synchronized
    fun shouldEvaluate(packageName: String, text: String, nowElapsed: Long): Boolean {
        lastSeen.entries.removeAll { (_, at) -> nowElapsed < at || nowElapsed - at >= suppressionMillis }
        val key = Key(packageName, text)
        if (key in lastSeen) return false
        lastSeen[key] = nowElapsed
        while (lastSeen.size > maxEntries) lastSeen.remove(lastSeen.keys.first())
        return true
    }

    @Synchronized
    fun clear() = lastSeen.clear()
}
