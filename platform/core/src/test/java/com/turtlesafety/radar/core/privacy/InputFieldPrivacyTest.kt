package com.turtlesafety.radar.core.privacy

import android.text.InputType
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InputFieldPrivacyTest {
    @Test
    fun `password type is excluded even if accessibility password flag is absent`() {
        assertTrue(InputFieldPrivacy.shouldSkip(
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD,
            isPassword = false,
        ))
        assertTrue(InputFieldPrivacy.shouldSkip(
            InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD,
            isPassword = false,
        ))
    }

    @Test
    fun `one time code hints and view identifiers are excluded`() {
        assertTrue(InputFieldPrivacy.shouldSkip(1, false, hint = "認証コード"))
        assertTrue(InputFieldPrivacy.shouldSkip(1, false, viewId = "com.example:id/otp_code"))
        assertTrue(InputFieldPrivacy.shouldSkip(1, false, description = "Verification code"))
        assertTrue(InputFieldPrivacy.shouldSkip(1, false, viewId = "com.example:id/pin"))
        assertFalse(InputFieldPrivacy.shouldSkip(1, false, hint = "メッセージを入力"))
    }

    @Test
    fun `short numeric codes are excluded but ordinary text is eligible`() {
        assertTrue(InputFieldPrivacy.looksLikeAuthenticationCode("１２３４５６"))
        assertTrue(InputFieldPrivacy.looksLikeAuthenticationCode("123 456"))
        assertFalse(InputFieldPrivacy.looksLikeAuthenticationCode("毒"))
        assertFalse(InputFieldPrivacy.looksLikeAuthenticationCode("2026年"))
        assertFalse(InputFieldPrivacy.looksLikeAuthenticationCode("09012345678"))
    }
}
