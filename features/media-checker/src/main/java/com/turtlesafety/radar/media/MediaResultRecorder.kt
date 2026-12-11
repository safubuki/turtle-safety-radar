package com.turtlesafety.radar.media

import com.turtlesafety.radar.core.log.DetectionLogRepository
import com.turtlesafety.radar.core.risk.RiskCategory

/** ML Kit の画像取得とは独立して、画像内の NG 一致とリスク検知を記録する。 */
internal class MediaResultRecorder(private val repository: DetectionLogRepository) {
    suspend fun recordIfNeeded(result: MediaScanResult) {
        if (result.score >= MediaChecker.MIN_LOG_SCORE ||
            RiskCategory.CUSTOM_NG_WORD in result.assessment.categories
        ) {
            repository.record(result.assessment, result.source, appName = null)
        }
    }
}
