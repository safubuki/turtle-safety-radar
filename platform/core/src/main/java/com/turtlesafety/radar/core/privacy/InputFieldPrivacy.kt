package com.turtlesafety.radar.core.privacy

import android.text.InputType
import java.text.Normalizer

/** 入力欄に公開された型・説明から機密欄を除く。欄の情報が不完全なアプリでは保証できない。 */
object InputFieldPrivacy {
    fun shouldSkip(
        inputType: Int,
        isPassword: Boolean,
        hint: String? = null,
        description: String? = null,
        viewId: String? = null,
    ): Boolean {
        if (isPassword) return true
        val klass = inputType and InputType.TYPE_MASK_CLASS
        val variation = inputType and InputType.TYPE_MASK_VARIATION
        val passwordType = when (klass) {
            InputType.TYPE_CLASS_TEXT -> variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
            InputType.TYPE_CLASS_NUMBER -> variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD
            else -> false
        }
        return passwordType || listOfNotNull(hint, description, viewId).any {
            AUTHENTICATION_FIELD.containsMatchIn(it)
        }
    }

    /** 説明のない一般入力欄でも典型的な短い数字の認証コードを検査しない。 */
    fun looksLikeAuthenticationCode(text: String): Boolean {
        val compact = Normalizer.normalize(text, Normalizer.Form.NFKC)
            .filterNot { it.isWhitespace() || it == '-' }
        return compact.length in 4..8 && compact.all(Char::isDigit)
    }

    private val AUTHENTICATION_FIELD = Regex(
        "otp|one[ _-]?time|verification[ _-]?code|security[ _-]?code|passcode|password|" +
            "2fa|two[ _-]?factor|認証|確認コード|ワンタイム|暗証|パスワード|" +
            "(?:^|[/:_.-])pin(?:$|[/:_.-])",
        RegexOption.IGNORE_CASE,
    )
}
