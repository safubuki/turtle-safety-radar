package com.turtlesafety.radar.media

import com.turtlesafety.radar.core.log.DetectionLog
import com.turtlesafety.radar.core.log.DetectionLogDao
import com.turtlesafety.radar.core.log.DetectionLogRepository
import com.turtlesafety.radar.core.risk.CustomNgWordRiskEngine
import com.turtlesafety.radar.core.risk.RuleBasedRiskEngine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaResultRecorderTest {
    private class RecordingDao : DetectionLogDao {
        val inserted = mutableListOf<DetectionLog>()
        override suspend fun insert(log: DetectionLog): Long {
            inserted += log
            return inserted.size.toLong()
        }
        override suspend fun get(id: Long): DetectionLog? = null
        override fun observeRecent(limit: Int): Flow<List<DetectionLog>> = emptyFlow()
        override fun observeByMinScore(minScore: Int, limit: Int): Flow<List<DetectionLog>> = emptyFlow()
        override suspend fun acknowledge(id: Long) {}
        override suspend fun pruneOlderThan(maxScoreExclusive: Int, beforeMillis: Long) {}
        override suspend fun clearAll() { inserted.clear() }
        override suspend fun count(): Int = inserted.size
    }

    @Test
    fun `OCR custom NG word is recorded as image with short excerpt`() = runBlocking {
        val dao = RecordingDao()
        val recorder = MediaResultRecorder(DetectionLogRepository(dao))
        val result = MediaSignalAnalyzer.analyze(
            extractedText = "前".repeat(100) + "ＮＧＷＯＲＤ" + "後".repeat(100),
            qrPayloads = emptyList(),
            riskEngine = CustomNgWordRiskEngine(RuleBasedRiskEngine()) { setOf("ngword") },
        )
        assertEquals(3, result.score)
        assertTrue(result.warningMessage.contains("NG ワード"))
        recorder.recordIfNeeded(result)
        val log = dao.inserted.single()
        assertEquals("IMAGE", log.source)
        assertTrue(log.categories.contains("CUSTOM_NG_WORD"))
        assertTrue(log.excerpt!!.contains("ＮＧＷＯＲＤ"))
        assertTrue(log.excerpt!!.length <= CustomNgWordRiskEngine.MAX_EXCERPT_CHARS)
    }

    @Test
    fun `benign OCR text does not create an image log`() = runBlocking {
        val dao = RecordingDao()
        val result = MediaSignalAnalyzer.analyze(
            extractedText = "今日の給食はカレーでした",
            qrPayloads = emptyList(),
            riskEngine = CustomNgWordRiskEngine(RuleBasedRiskEngine()) { setOf("ngword") },
        )
        MediaResultRecorder(DetectionLogRepository(dao)).recordIfNeeded(result)
        assertTrue(dao.inserted.isEmpty())
    }
}
