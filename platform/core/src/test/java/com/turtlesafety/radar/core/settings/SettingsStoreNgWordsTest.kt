package com.turtlesafety.radar.core.settings

import android.content.Context
import android.content.SharedPreferences
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsStoreNgWordsTest {
    private val prefs = mockk<SharedPreferences>(relaxed = true)
    private val editor = mockk<SharedPreferences.Editor>(relaxed = true)
    private val context = mockk<Context> {
        every { applicationContext } returns this
        every { getSharedPreferences(any(), any()) } returns prefs
    }
    private val store = SettingsStore(context)

    @Test
    fun `stored words are trimmed with empty values and duplicates removed`() {
        val saved = slot<Set<String>>()
        every { prefs.edit() } returns editor
        every { editor.putStringSet("ng_words", capture(saved)) } returns editor
        store.ngWords = setOf(" 毒 ", "毒", " ", "")
        assertEquals(setOf("毒"), saved.captured)
        verify(exactly = 1) { editor.apply() }
    }

    @Test
    fun `over limit values are rejected before preferences are edited`() {
        assertTrue(runCatching {
            store.ngWords = (0..SettingsStore.MAX_NG_WORDS).map { "word$it" }.toSet()
        }.exceptionOrNull() is IllegalArgumentException)
        assertTrue(runCatching {
            store.ngWords = setOf("x".repeat(SettingsStore.MAX_NG_WORD_LENGTH + 1))
        }.exceptionOrNull() is IllegalArgumentException)
        verify(exactly = 0) { prefs.edit() }
    }

    @Test
    fun `reading words does not expose the mutable preferences set`() {
        val persisted = mutableSetOf("毒", "NG")
        every { prefs.getStringSet("ng_words", any()) } returns persisted
        val read = store.ngWords
        persisted.remove("毒")
        assertEquals(setOf("毒", "NG"), read)
        assertEquals(setOf("NG"), store.ngWords)
    }
}
