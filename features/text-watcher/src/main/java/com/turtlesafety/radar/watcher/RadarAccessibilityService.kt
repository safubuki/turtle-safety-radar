package com.turtlesafety.radar.watcher

import android.accessibilityservice.AccessibilityService
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import com.turtlesafety.radar.core.Radar
import com.turtlesafety.radar.core.log.DetectionLogRepository
import com.turtlesafety.radar.core.risk.DetectionSource
import com.turtlesafety.radar.core.risk.RiskEngine
import com.turtlesafety.radar.core.privacy.InputDuplicateTracker
import com.turtlesafety.radar.core.privacy.InputFieldPrivacy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * ユーザー補助へ公開される編集可能な入力欄の変更をリスク判定する。
 *
 * 仕様書 §5.3 の Safety IME 「送信前の文章を端末内で安全チェックする」目的を、
 * AccessibilityService 経由で補助する。アプリが公開しない入力は取得できず、
 * 入力途中の検知であって送信された文章を確認するものではない。
 *
 * - typeViewTextChanged を契機にフォーカス中入力フィールドのテキストを取得
 * - 同一テキストの連続検出はデバウンスで間引く
 * - 自分自身のアプリ、パスワード型、認証欄らしき説明、典型的な数字コードは除外
 * - 通知の監視対象アプリ設定とは独立し、上記以外の公開入力欄を対象にする
 * - 高リスクのみ最小限ログを保存(全文ログ化はしない)
 */
class RadarAccessibilityService : AccessibilityService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val debounceJobs = mutableMapOf<String, Job>()

    private var riskEngine: RiskEngine? = null
    private var repository: DetectionLogRepository? = null
    private var initError: String? = null

    /** 同一テキストの再判定を防ぐ短期メモリ(プロセスメモリのみ、永続化しない)。 */
    private val duplicateTracker = InputDuplicateTracker()

    override fun onCreate() {
        super.onCreate()
        try {
            val services = Radar.services()
            riskEngine = services.riskEngine
            repository = services.detectionLogRepository
        } catch (t: Throwable) {
            Log.e(TAG, "Radar.services() failed in accessibility service", t)
            initError = t.message ?: t::class.java.simpleName
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        Log.i(TAG, "RadarAccessibilityService connected; initError=$initError")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        if (riskEngine == null || repository == null) return
        if (event.eventType != AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED) return

        val pkg = event.packageName?.toString() ?: return
        if (pkg == applicationContext.packageName) return

        val source = event.source ?: return
        try {
            if (!source.isEditable) return
            if (InputFieldPrivacy.shouldSkip(
                    inputType = source.inputType,
                    isPassword = source.isPassword,
                    hint = source.hintText?.toString(),
                    description = source.contentDescription?.toString(),
                    viewId = source.viewIdResourceName,
                )) return
            val text = source.text?.toString().orEmpty().trim()
            if (text.isEmpty()) return
            if (InputFieldPrivacy.looksLikeAuthenticationCode(text)) return
            scheduleEvaluate(text, pkg)
        } finally {
            // AccessibilityNodeInfo はリサイクルが推奨。
            runCatching { source.recycle() }
        }
    }

    private fun scheduleEvaluate(text: String, packageName: String) {
        // 別アプリの入力で、すでに待機中の判定を取り消さない。
        debounceJobs.remove(packageName)?.cancel()
        debounceJobs[packageName] = scope.launch {
            try {
                delay(DEBOUNCE_MS)
                if (!duplicateTracker.shouldEvaluate(packageName, text, SystemClock.elapsedRealtime())) return@launch

                val engine = riskEngine ?: return@launch
                val repo = repository ?: return@launch

                val assessment = runCatching {
                    withContext(Dispatchers.Default) {
                        engine.assess(text = text, source = DetectionSource.ACCESSIBILITY, appName = packageName)
                    }
                }.getOrNull() ?: return@launch

                if (assessment.score >= MIN_LOG_SCORE) {
                    runCatching {
                        repo.record(
                            assessment = assessment,
                            source = DetectionSource.ACCESSIBILITY,
                            appName = packageName,
                        )
                    }
                }
            } finally {
                // 完了した Job から入力文への参照を残さない。新しい Job は取り除かない。
                if (debounceJobs[packageName] === coroutineContext[Job]) debounceJobs.remove(packageName)
            }
        }
    }

    override fun onInterrupt() {
        debounceJobs.values.toList().forEach { it.cancel() }
        debounceJobs.clear()
        duplicateTracker.clear()
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
        debounceJobs.clear()
        duplicateTracker.clear()
    }

    companion object {
        private const val TAG = "RadarA11yService"

        /** 連続入力中の判定間引き。子どもがタイプ中に毎打鍵で走らせない。 */
        private const val DEBOUNCE_MS = 700L

        /** ログ保存閾値(仕様書 §11: 高リスクのみ最小限ログ)。 */
        private const val MIN_LOG_SCORE = 3
    }
}
