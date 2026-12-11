package com.turtlesafety.radar.core.risk

import com.turtlesafety.radar.core.settings.Sensitivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CustomNgWordRiskEngineTest {
    @Test
    fun `updated words apply immediately and one character word is detected`() {
        var words = emptySet<String>()
        val engine = CustomNgWordRiskEngine(RuleBasedRiskEngine()) { words }
        assertEquals(RiskAssessment.NONE, engine.assess("毒", DetectionSource.ACCESSIBILITY))
        words = setOf("毒")
        assertEquals(3, engine.assess("毒", DetectionSource.ACCESSIBILITY).score)
        words = emptySet()
        assertEquals(RiskAssessment.NONE, engine.assess("毒", DetectionSource.ACCESSIBILITY))
    }

    @Test
    fun `full width and case variations match without reducing low sensitivity minimum`() {
        val engine = CustomNgWordRiskEngine(
            SensitivityAwareRiskEngine(RuleBasedRiskEngine()) { Sensitivity.LOW },
        ) { setOf("ｎＧＷｏｒｄ") }
        val result = engine.assess("ngword", DetectionSource.NOTIFICATION)
        assertEquals(3, result.score)
        assertTrue(RiskCategory.CUSTOM_NG_WORD in result.categories)
    }

    @Test
    fun `existing risk score categories and matches are preserved`() {
        val delegate = RuleBasedRiskEngine()
        val text = "親には内緒で裸の写真を送って"
        val base = delegate.assess(text, DetectionSource.IME)
        val result = CustomNgWordRiskEngine(delegate) { setOf("写真") }
            .assess(text, DetectionSource.IME)
        assertTrue(base.score >= 4)
        assertEquals(base.score, result.score)
        assertTrue(result.categories.containsAll(base.categories))
        assertTrue(result.matches.containsAll(base.matches))
    }

    @Test
    fun `ligature expansion and kana contraction map back to original text`() {
        val original = "Ａﬃ ｶﾞ パ NGWORD 末尾"
        val engine = CustomNgWordRiskEngine(RuleBasedRiskEngine()) {
            setOf("fi", "ガ", "パ", "ngword")
        }
        val matches = engine.assess(original, DetectionSource.IME).matches
            .filter { it.category == RiskCategory.CUSTOM_NG_WORD }
        val originalHits = matches.associate { it.keyword to original.substring(it.startIndex, it.endIndex) }
        assertEquals("ﬃ", originalHits["fi"])
        assertEquals("ｶﾞ", originalHits["ガ"])
        assertEquals("パ", originalHits["パ"])
        assertEquals("NGWORD", originalHits["ngword"])
    }

    @Test
    fun `excerpt stays short and includes word after large normalization expansion`() {
        val original = "㍿".repeat(100) + "NGWORD" + "後".repeat(100)
        val result = CustomNgWordRiskEngine(RuleBasedRiskEngine()) { setOf("ngword") }
            .assess(original, DetectionSource.ACCESSIBILITY)
        assertTrue(result.excerpt!!.contains("NGWORD"))
        assertTrue(result.excerpt!!.length <= CustomNgWordRiskEngine.MAX_EXCERPT_CHARS)
        assertFalse(result.excerpt == original)
        val match = result.matches.single()
        assertEquals("NGWORD", original.substring(match.startIndex, match.endIndex))
    }

    @Test
    fun `normalization equivalent words do not duplicate matches and empty word is ignored`() {
        val result = CustomNgWordRiskEngine(RuleBasedRiskEngine()) { setOf("", " ", "ＮＧ", "ng") }
            .assess("NG NG NG", DetectionSource.IME)
        assertEquals(1, result.matches.size)
    }

    @Test
    fun `reordered combining mark maps to the original character cluster`() {
        val original = "a\u0301\u0327 NG"
        val result = CustomNgWordRiskEngine(RuleBasedRiskEngine()) { setOf("\u0327") }
            .assess(original, DetectionSource.IME)
        val match = result.matches.single()
        assertEquals("a\u0301\u0327", original.substring(match.startIndex, match.endIndex))
    }
}
