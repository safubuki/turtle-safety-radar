package com.turtlesafety.radar.parent.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.turtlesafety.radar.parent.ParentConsoleState
import com.turtlesafety.radar.parent.ParentConsoleViewModel

@Composable
fun RulesScreen(state: ParentConsoleState, vm: ParentConsoleViewModel) {
    var draft by rememberSaveable { mutableStateOf("") }
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Text("家族のルール", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text("使い方を家族で決めて、この端末で確認します。", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("気をつけたいNGワード", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("通知と取得できる入力欄・選択した画像で検知します。受信した言葉も含むため、本人が送信したかどうかは分かりません。", style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    label = { Text("NGワードを追加") },
                    supportingText = { Text(state.ngWordError ?: "1語50文字以内 · 最大100件") },
                    isError = state.ngWordError != null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = { vm.addNgWord(draft) },
                    enabled = draft.isNotBlank(),
                ) { Text("登録する") }
                LaunchedEffect(state.ngWords) {
                    if (draft.trim() in state.ngWords) draft = ""
                }
                if (state.ngWords.isEmpty()) {
                    Text("まだ登録されていません。家庭で決めた言葉を追加してください。", color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    Text("登録済み ${state.ngWords.size}件", style = MaterialTheme.typography.labelLarge)
                    state.ngWords.sorted().forEach { word ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(word, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                            IconButton(onClick = { vm.removeNgWord(word) }) {
                                Icon(Icons.Default.Close, contentDescription = "$word を削除")
                            }
                        }
                    }
                }
                Text("NGワードを検知しても送信を止める機能はありません。パスワードや認証コードらしい入力は対象から除外します。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Text("利用を制限する機能", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("管理専用端末での利用を計画", fontWeight = FontWeight.SemiBold)
                Text(
                    if (state.deviceOwnerEnabled) "Androidの管理権限は有効です。ただし、このAPKの制限機能はまだ未実装です。"
                    else "端末の初期化と保護者管理の登録が必要です。APKをインストールするだけでは強い制限は有効になりません。",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        PlannedRule("禁止サイト", "未対応", "専用ブラウザでアクセスを記録・遮断する設計です。他のブラウザやアプリ内ブラウザは別途制限する必要があります。")
        PlannedRule("使ってよいアプリ", "未対応", "保護者が選んだアプリだけ使えるホーム画面と、Androidの管理機能による制限を追加する設計です。")
        PlannedRule("電話してよい相手", "未対応", "通常の電話発信を許可番号で判定する設計です。緊急通報は許可し、LINEなどのアプリ内通話は対象外です。")
    }
}

@Composable
private fun PlannedRule(title: String, status: String, description: String) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(status, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        HorizontalDivider(modifier = Modifier.padding(top = 8.dp))
    }
}
