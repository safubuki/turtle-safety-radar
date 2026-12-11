package com.turtlesafety.radar.parent.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.turtlesafety.radar.ai.LocalAiModeDescriptions
import com.turtlesafety.radar.core.settings.LocalAiMode
import com.turtlesafety.radar.core.settings.Sensitivity
import com.turtlesafety.radar.media.MediaScanResult
import com.turtlesafety.radar.parent.ParentConsoleState
import com.turtlesafety.radar.parent.ParentConsoleViewModel

@Composable
fun SettingsScreen(
    state: ParentConsoleState,
    vm: ParentConsoleViewModel,
) {
    var showDiagnostics by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    if (showDiagnostics) {
        Column(Modifier.fillMaxSize()) {
            TextButton(onClick = { showDiagnostics = false }, modifier = Modifier.padding(horizontal = 16.dp)) {
                Text("設定に戻る")
            }
            Box(Modifier.weight(1f)) { DiagnosticsScreen(state, vm) }
        }
        return
    }
    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
    ) { uri ->
        uri?.let(vm::runMediaCheck)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = "見守りの設定",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
        )

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("見守りを始める", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("必要な機能だけ許可してください。利用状況と検知結果はこの端末内で確認します。", style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = vm::openUsageSettings) {
                    Text(if (state.usageSnapshot?.accessGranted == true) "利用状況へのアクセス · 許可済み" else "利用状況へのアクセスを設定")
                }
                TextButton(onClick = { vm.openAccessibilitySettings(context) }) {
                    Text(if (state.accessibilityEnabled) "入力欄の見守り · 許可済み" else "入力欄の見守りを設定")
                }
                TextButton(onClick = { vm.openNotificationListenerSettings(context) }) {
                    Text(if (state.notificationListenerEnabled) "通知の見守り · 許可済み" else "通知の見守りを設定")
                }
                Text("通知を読み取る対象は現在 ${state.monitoredApps.size} アプリです。入力欄の監視範囲とは異なります。", style = MaterialTheme.typography.bodySmall)
            }
        }

        SensitivitySection(state = state, onSet = vm::setSensitivity)
        MediaCheckerSection(
            state = state,
            onToggle = vm::setMediaCheckerEnabled,
            onAnalyze = { imagePicker.launch("image/*") },
        )
        LocalAiSection(
            currentMode = state.localAiMode,
            onSet = vm::setLocalAiMode,
        )
        TextButton(onClick = { showDiagnostics = true }) { Text("権限の詳細と動作確認") }
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun SensitivitySection(state: ParentConsoleState, onSet: (Sensitivity) -> Unit) {
    Card(colors = CardDefaults.cardColors()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(text = "検知感度", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                text = "危険な文脈への反応を調整します。登録したNGワードは感度に関係なく検知します。",
                style = MaterialTheme.typography.bodySmall,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Sensitivity.entries.forEach { s ->
                    FilterChip(
                        selected = state.sensitivity == s,
                        onClick = { onSet(s) },
                        label = { Text(text = s.label()) },
                    )
                }
            }
        }
    }
}

@Composable
private fun MediaCheckerSection(
    state: ParentConsoleState,
    onToggle: (Boolean) -> Unit,
    onAnalyze: () -> Unit,
) {
    Card(colors = CardDefaults.cardColors()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "画像の見守り",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "選択した画像の文字やQRコードを検査します。自動検査には写真へのアクセス許可とサービス稼働が必要です。",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Switch(checked = state.mediaCheckerEnabled, onCheckedChange = onToggle)
            }

            Button(
                enabled = state.mediaCheckerEnabled && !state.mediaScanInProgress,
                onClick = onAnalyze,
            ) {
                Text(if (state.mediaScanInProgress) "検査中..." else "画像を選んで手動検査")
            }

            if (state.mediaScanInProgress) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            state.mediaScanError?.let {
                Text(
                    text = it,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            state.lastMediaScanResult?.let { result ->
                MediaScanSummary(result)
            }
        }
    }
}

@Composable
private fun MediaScanSummary(result: MediaScanResult) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = "直近の検査結果",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = "score ${result.score} / source ${result.source.name}",
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            text = result.warningMessage,
            style = MaterialTheme.typography.bodySmall,
        )
        if (result.signals.isNotEmpty()) {
            Text(
                text = "検出: ${result.signals.joinToString(separator = " / ") { it.label }}",
                style = MaterialTheme.typography.bodySmall,
            )
        }
        if (result.qrPayloads.isNotEmpty()) {
            Text(
                text = "QR: ${result.qrPayloads.size} 件",
                style = MaterialTheme.typography.bodySmall,
            )
        }
        result.extractedTextPreview?.let {
            Text(
                text = "OCR抜粋: $it",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun LocalAiSection(
    currentMode: LocalAiMode,
    onSet: (LocalAiMode) -> Unit,
) {
    val description = LocalAiModeDescriptions.describe(currentMode)

    Card(colors = CardDefaults.cardColors()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(text = "文章の判定方法", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                text = description.summary,
                style = MaterialTheme.typography.bodySmall,
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(LocalAiMode.BASIC, LocalAiMode.STANDARD).forEach { mode ->
                    FilterChip(
                        selected = currentMode == mode,
                        onClick = { onSet(mode) },
                        label = { Text(LocalAiModeDescriptions.describe(mode).title) },
                    )
                }
            }
            Text(
                text = description.note,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

private fun Sensitivity.label(): String = when (this) {
    Sensitivity.LOW -> "控えめ"
    Sensitivity.NORMAL -> "標準"
    Sensitivity.HIGH -> "敏感"
}
