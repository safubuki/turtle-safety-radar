package com.turtlesafety.radar.parent.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.turtlesafety.radar.parent.ParentConsoleState
import com.turtlesafety.radar.parent.ParentConsoleViewModel
import com.turtlesafety.radar.parent.Screen
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle

@Composable
fun HomeScreen(state: ParentConsoleState, vm: ParentConsoleViewModel) {
    var showAllApps by rememberSaveable { mutableStateOf(false) }
    val snapshot = state.usageSnapshot
    val lifecycleOwner = LocalLifecycleOwner.current
    val entries = snapshot?.entries.orEmpty()
    val pending = state.recentLogs.count {
        !it.acknowledged && it.score > 0 && it.source != "SYSTEM" && it.appName != "self-test"
    }
    // 画面へ戻ったときと表示中の定期更新で、日付を跨いだ古い集計を残さない。
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                vm.refreshUsage()
                delay(60_000)
            }
        }
    }
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) {
                Text("今日のスマホ利用", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(
                    SimpleDateFormat("M月d日 E曜日", Locale.JAPAN).format(Date()),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = vm::refreshUsage, enabled = !state.usageLoading) {
                Icon(Icons.Default.Refresh, contentDescription = "利用状況を更新")
            }
        }
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        ) {
            Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("アプリ利用時間の合計", style = MaterialTheme.typography.labelLarge)
                Text(
                    when {
                        state.usageLoading -> "確認中…"
                        snapshot == null -> "未取得"
                        !snapshot.accessGranted -> "アクセス未許可"
                        snapshot.errorMessage != null && entries.isEmpty() -> "確認できません"
                        else -> formatUsageDuration(entries.sumOf { it.foregroundMillis })
                    },
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Bold,
                )
                if (snapshot?.accessGranted == true && entries.isNotEmpty() && !state.usageLoading) {
                    Text("${entries.size}個のアプリ · ${SimpleDateFormat("HH:mm", Locale.JAPAN).format(Date(snapshot.queriedAtMillis))} 更新")
                    Text("Androidが記録した前面利用時間の概算です。同時に使うアプリは重複して計上される場合があります。", style = MaterialTheme.typography.bodySmall)
                    snapshot.errorMessage?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                } else {
                    Text(
                        snapshot?.errorMessage ?: "この端末で、今日どのアプリをどのくらい使ったか確認できます。",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (snapshot?.accessGranted != true && !state.usageLoading) {
                        Button(onClick = vm::openUsageSettings) { Text("利用状況へのアクセスを許可") }
                    }
                }
            }
        }
        if (!state.accessibilityEnabled && !state.notificationListenerEnabled) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
            ) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("文章の自動見守りはまだ有効になっていません", fontWeight = FontWeight.SemiBold)
                    Text("入力監視または通知へのアクセスを設定すると、取得できる文章からNGワードを検知できます。", style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = { vm.navigate(Screen.Settings) }) { Text("見守りの設定へ") }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("気になる履歴", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("未確認 $pending 件 · 直近200件以内の検知", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            TextButton(onClick = { vm.navigate(Screen.Logs) }) {
                Text("確認する")
                Icon(Icons.Default.ChevronRight, contentDescription = null)
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("よく使ったアプリ", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            when {
                state.usageLoading -> LinearProgressIndicator(Modifier.fillMaxWidth())
                snapshot?.accessGranted != true -> Text("利用状況へのアクセスを許可すると表示されます。", color = MaterialTheme.colorScheme.onSurfaceVariant)
                snapshot.errorMessage != null && entries.isEmpty() -> Text("記録を確認できていません。時間をおいて更新してください。", color = MaterialTheme.colorScheme.onSurfaceVariant)
                entries.isEmpty() -> Text("取得した記録に今日の利用区間はありません。記録の欠落がある可能性もあります。", color = MaterialTheme.colorScheme.onSurfaceVariant)
                else -> {
                    val maxMillis = entries.maxOf { it.foregroundMillis }.coerceAtLeast(1L)
                    entries.take(if (showAllApps) entries.size else 5).forEach { app ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.size(44.dp)) {
                                Box(contentAlignment = Alignment.Center) { Text(app.label.take(1), fontWeight = FontWeight.Bold) }
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(app.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Text(formatUsageDuration(app.foregroundMillis), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                LinearProgressIndicator(
                                    progress = { app.foregroundMillis.toFloat() / maxMillis.toFloat() },
                                    modifier = Modifier.fillMaxWidth().height(5.dp),
                                )
                            }
                        }
                    }
                    if (entries.size > 5) {
                        TextButton(onClick = { showAllApps = !showAllApps }) {
                            Text(if (showAllApps) "上位5個だけ表示" else "すべてのアプリを見る (${entries.size})")
                        }
                    }
                }
            }
        }
        Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("見守りの範囲", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                ScopeRow("アプリ利用時間", if (snapshot?.accessGranted == true && snapshot.errorMessage == null) "記録を取得" else "要確認")
                ScopeRow("NGワード", when {
                    state.ngWords.isEmpty() -> "未登録"
                    !state.accessibilityEnabled && !state.notificationListenerEnabled && state.safetyImeEnabled -> "手動IMEのみ"
                    !state.accessibilityEnabled && !state.notificationListenerEnabled -> "自動検知未設定"
                    else -> "部分的に検知"
                })
                ScopeRow("サイト・アプリ・電話の制限", "未対応")
                Text("検知がない場合も、すべての利用を確認できたことにはなりません。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick = { vm.navigate(Screen.Rules) }) { Text("家族のルールを確認") }
            }
        }
    }
}

@Composable
private fun ScopeRow(label: String, status: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(status, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

internal fun formatUsageDuration(millis: Long): String {
    if (millis in 1..59_999) return "1分未満"
    val minutes = millis.coerceAtLeast(0) / 60_000
    return if (minutes >= 60) "${minutes / 60}時間 ${minutes % 60}分" else "${minutes}分"
}
