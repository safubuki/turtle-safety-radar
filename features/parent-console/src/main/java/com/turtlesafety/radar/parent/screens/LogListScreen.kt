package com.turtlesafety.radar.parent.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.turtlesafety.radar.core.log.DetectionLog
import com.turtlesafety.radar.parent.ParentConsoleState
import com.turtlesafety.radar.parent.ParentConsoleViewModel
import com.turtlesafety.radar.parent.system.LogExportFormatter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun LogListScreen(
    state: ParentConsoleState,
    vm: ParentConsoleViewModel,
) {
    var confirmClear by remember { mutableStateOf(false) }
    var onlyPending by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val visibleLogs = state.recentLogs.filter {
        !onlyPending || (!it.acknowledged && it.score > 0 && it.source != "SYSTEM" && it.appName != "self-test")
    }

    Column(modifier = Modifier.fillMaxSize().padding(20.dp)) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "見守りの履歴",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.weight(1f))
            if (state.recentLogs.isNotEmpty()) {
                TextButton(onClick = { LogExportFormatter.share(context, state.recentLogs) }) {
                    Text("共有")
                }
            }
            TextButton(onClick = { confirmClear = true }, enabled = state.recentLogs.isNotEmpty()) {
                Text("全削除")
            }
            }
        }
        Text("直近${state.recentLogs.size}件（最大200件）。入力の検知は送信済みとは限りません。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = !onlyPending, onClick = { onlyPending = false }, label = { Text("すべて") })
            FilterChip(selected = onlyPending, onClick = { onlyPending = true }, label = { Text("未確認") })
        }

        if (visibleLogs.isEmpty()) {
            Text(
                text = if (onlyPending) "この範囲に未確認の履歴はありません。" else "まだ検知された履歴はありません。検知できない入力や通知もあります。",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 24.dp),
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(visibleLogs, key = { it.id }) { log ->
                    val appLabel = state.usageSnapshot?.entries?.find { it.packageName == log.appName }?.label
                    LogCard(log = log, appLabel = appLabel, onAcknowledge = { vm.acknowledge(log.id) })
                }
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("保存されている履歴を全削除しますか？") },
            text = { Text("この操作は取り消せません。") },
            confirmButton = {
                TextButton(onClick = {
                    vm.clearAllLogs()
                    confirmClear = false
                }) { Text("削除") }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text("キャンセル") }
            },
        )
    }
}

@Composable
private fun LogCard(log: DetectionLog, appLabel: String?, onAcknowledge: () -> Unit) {
    val accent = when {
        log.score >= 4 -> MaterialTheme.colorScheme.error
        log.score >= 1 -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(),
    ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = when {
                        log.source == "SYSTEM" -> "設定の変更"
                        log.appName == "self-test" -> "動作確認"
                        log.score >= 4 -> "早めに確認"
                        log.score >= 1 -> "要確認"
                        else -> "内容取得なし"
                    },
                    color = accent,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(end = 12.dp),
                )
                Text(text = formatTimestamp(log.timestamp), style = MaterialTheme.typography.bodySmall)
            }
            Text(
                text = "${sourceLabel(log.source)}${log.appName?.let { " · ${appLabel ?: it}" }.orEmpty()}",
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                text = if (log.categories.isBlank()) {
                    if (log.source == "SYSTEM") log.reason else "本文や分類を取得できない履歴です"
                } else log.categories.split(',').joinToString(" · ") { categoryLabel(it) },
                style = MaterialTheme.typography.bodyMedium,
            )
            log.excerpt?.let { excerpt ->
                Text(
                    text = excerpt,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            if (!log.acknowledged) {
                TextButton(onClick = onAcknowledge) { Text("確認済みにする") }
            } else {
                Text("確認済み", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

private fun sourceLabel(source: String): String = when (source) {
    "ACCESSIBILITY" -> "入力欄の検知"
    "IME" -> "文章チェック"
    "NOTIFICATION" -> "通知の検知"
    "IMAGE" -> "画像の検査"
    "QR" -> "QRコードの検査"
    "SYSTEM" -> "端末の状態"
    else -> source
}

private fun categoryLabel(category: String): String = when (category) {
    "CUSTOM_NG_WORD" -> "登録したNGワード"
    "CONTACT_EXCHANGE" -> "連絡先の交換"
    "SECRECY" -> "秘密にする誘導"
    "MEETUP" -> "会う約束"
    "SEXUAL_REQUEST" -> "性的な要求"
    "COERCION" -> "脅し・強要"
    "IDENTITY_UNKNOWN" -> "身元が分からない相手"
    else -> category
}

private fun formatTimestamp(millis: Long): String {
    val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.JAPAN)
    return fmt.format(Date(millis))
}
