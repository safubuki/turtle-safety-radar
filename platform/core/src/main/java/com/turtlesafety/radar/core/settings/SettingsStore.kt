package com.turtlesafety.radar.core.settings

import android.content.Context
import android.content.SharedPreferences

/**
 * 保護者が変更する非機微な設定の永続化。
 *
 * - 機密情報 (PIN等) は [com.turtlesafety.radar.core.security.PinManager] が保持。
 * - 監視対象アプリは package name の集合として保存する。表示名は実行時に
 *   [android.content.pm.PackageManager] から解決する想定 (保存しない)。
 */
class SettingsStore(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var sensitivity: Sensitivity
        get() = Sensitivity.fromName(prefs.getString(KEY_SENSITIVITY, null))
        set(value) {
            prefs.edit().putString(KEY_SENSITIVITY, value.name).apply()
        }

    var monitoredApps: Set<String>
        get() = prefs.getStringSet(KEY_MONITORED_APPS, DEFAULT_MONITORED_APPS) ?: DEFAULT_MONITORED_APPS
        set(value) {
            prefs.edit().putStringSet(KEY_MONITORED_APPS, value).apply()
        }

    /** 家庭で指定した NG ワード。空文字を除き、保存前に件数と長さを検証する。 */
    var ngWords: Set<String>
        get() = prefs.getStringSet(KEY_NG_WORDS, emptySet())?.toSet().orEmpty()
        set(value) {
            val cleaned = value.map(String::trim).filter(String::isNotEmpty).toSet()
            require(cleaned.size <= MAX_NG_WORDS) { "NG ワードは $MAX_NG_WORDS 語まで登録できます" }
            require(cleaned.all { it.length <= MAX_NG_WORD_LENGTH }) {
                "NG ワードは 1 語 $MAX_NG_WORD_LENGTH 文字以内で入力してください"
            }
            prefs.edit().putStringSet(KEY_NG_WORDS, cleaned).apply()
        }

    var mediaCheckerEnabled: Boolean
        get() = prefs.getBoolean(KEY_MEDIA_CHECKER_ENABLED, true)
        set(value) {
            prefs.edit().putBoolean(KEY_MEDIA_CHECKER_ENABLED, value).apply()
        }

    var localAiMode: LocalAiMode
        get() = LocalAiMode.fromName(prefs.getString(KEY_LOCAL_AI_MODE, null))
        set(value) {
            prefs.edit().putString(KEY_LOCAL_AI_MODE, value.name).apply()
        }

    fun addMonitoredApp(packageName: String) {
        monitoredApps = monitoredApps + packageName
    }

    fun removeMonitoredApp(packageName: String) {
        monitoredApps = monitoredApps - packageName
    }

    fun isMonitored(packageName: String): Boolean =
        packageName in monitoredApps

    companion object {
        private const val PREFS_NAME = "radar_settings"
        private const val KEY_SENSITIVITY = "sensitivity"
        private const val KEY_MONITORED_APPS = "monitored_apps"
        private const val KEY_NG_WORDS = "ng_words"
        private const val KEY_MEDIA_CHECKER_ENABLED = "media_checker_enabled"
        private const val KEY_LOCAL_AI_MODE = "local_ai_mode"

        const val MAX_NG_WORDS = 100
        const val MAX_NG_WORD_LENGTH = 50

        /** 仕様書 §5.2 の主要対象。インストール未確認でも安全に保持できる。 */
        val DEFAULT_MONITORED_APPS: Set<String> = setOf(
            "jp.naver.line.android",
            "com.google.android.gm",
            "com.google.android.apps.messaging",
            "com.discord",
            "com.instagram.android",
            "com.twitter.android",
            "com.zhiliaoapp.musically", // TikTok
        )
    }
}
