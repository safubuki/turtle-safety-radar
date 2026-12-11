package com.turtlesafety.radar.core.risk

import java.text.BreakIterator
import java.text.Normalizer
import java.util.Locale

/**
 * 家庭の NG ワードを既存の判定へ加える。感度補正の外側に置き、低感度でも一致を記録する。
 * NFKC と英字の大小文字を統一するが、送信操作や文脈の意味までは判定しない。
 */
class CustomNgWordRiskEngine(
    private val delegate: RiskEngine,
    private val currentNgWords: () -> Set<String>,
) : RiskEngine {

    override fun assess(text: String, source: DetectionSource, appName: String?): RiskAssessment {
        val base = delegate.assess(text, source, appName)
        val words = currentNgWords().map { normalize(it.trim()) }.filter(String::isNotEmpty).distinct()
        if (words.isEmpty() || text.isBlank()) return base

        val normalized = normalize(text)
        val offsets by lazy { OriginalOffsets(text, normalized.length) }
        // 各語につき最初の一致を保持する。長文の繰り返しで結果が無制限に膨らむのを避ける。
        val matches = words.mapNotNull { word ->
            val start = normalized.indexOf(word)
            if (start < 0) return@mapNotNull null
            val range = offsets.originalRange(start, start + word.length)
            RiskMatch(
                category = RiskCategory.CUSTOM_NG_WORD,
                keyword = word,
                startIndex = range.first,
                endIndex = range.last + 1,
            )
        }
        if (matches.isEmpty()) return base

        val first = matches.minBy { it.startIndex }
        return base.copy(
            score = maxOf(base.score, MIN_NG_SCORE),
            categories = base.categories + RiskCategory.CUSTOM_NG_WORD,
            matches = base.matches + matches,
            reason = "${base.reason} | 登録 NG ワードとの一致: ${matches.size} 語（送信の確定ではありません）",
            excerpt = excerpt(text, first),
        )
    }

    private fun excerpt(text: String, match: RiskMatch): String {
        val matchLength = match.endIndex - match.startIndex
        val padding = ((MAX_EXCERPT_CHARS - 2 - matchLength) / 2).coerceAtLeast(0)
        var start = (match.startIndex - padding).coerceAtLeast(0)
        var end = (match.endIndex + padding).coerceAtMost(text.length)
            .coerceAtMost(start + MAX_EXCERPT_CHARS - 2)
        // 抜粋端がサロゲートペアを分割しないよう調整する。
        if (start > 0 && text[start].isLowSurrogate()) start++
        if (end < text.length && end > start && text[end - 1].isHighSurrogate()) end--
        return (if (start > 0) "…" else "") + text.substring(start, end) +
            (if (end < text.length) "…" else "")
    }

    /**
     * 正規化で長さが変わるため、正規化後の添字を原文へ直接適用しない。
     * 原文の文字クラスタ境界ごとの正規化済み prefix 長を二分探索する。
     * 結合文字の並べ替えはクラスタ全体へ戻し、合字の部分一致は原文の合字全体へ戻す。
     */
    private class OriginalOffsets(private val original: String, normalizedLength: Int) {
        private val boundaries = buildList {
            add(0)
            val iterator = BreakIterator.getCharacterInstance(Locale.ROOT).apply { setText(original) }
            iterator.first()
            var boundary = iterator.next()
            while (boundary != BreakIterator.DONE) {
                // 一部の Java / Android 実装では半角濁点が別クラスタになる。
                if (boundary == original.length || original[boundary] !in "\uFF9E\uFF9F") {
                    add(boundary)
                }
                boundary = iterator.next()
            }
        }
        private val prefixLengths = mutableMapOf(0 to 0, boundaries.lastIndex to normalizedLength)

        fun originalRange(start: Int, end: Int): IntRange {
            val startBoundary = (firstLongerThan(start) - 1).coerceAtLeast(0)
            val endBoundary = (firstLongerThan(end) - 1)
                .coerceAtLeast(startBoundary + 1).coerceAtMost(boundaries.lastIndex)
            return boundaries[startBoundary] until boundaries[endBoundary]
        }

        private fun firstLongerThan(length: Int): Int {
            var low = 0
            var high = boundaries.size
            while (low < high) {
                val mid = low + (high - low) / 2
                val prefixLength = prefixLengths.getOrPut(mid) {
                    normalize(original.substring(0, boundaries[mid])).length
                }
                if (prefixLength <= length) low = mid + 1 else high = mid
            }
            return low
        }
    }

    companion object {
        const val MIN_NG_SCORE = 3
        const val MAX_EXCERPT_CHARS = 80

        private fun normalize(text: String): String =
            Normalizer.normalize(text, Normalizer.Form.NFKC).lowercase(Locale.ROOT)
    }
}
