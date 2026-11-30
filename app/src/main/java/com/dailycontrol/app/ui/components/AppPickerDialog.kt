package com.dailycontrol.app.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.dailycontrol.app.R
import com.dailycontrol.app.util.InstalledApps
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// 应用选择弹窗（0.5.0）：列出手机上可启动的应用（图标 + 名称），可按名称或包名过滤；点选即回调包名。
// 取代旧设置页里手填包名的输入框——对非开发者来说包名不可见也不可猜
@Composable
fun AppPickerDialog(
	currentPackage: String?,
	onPick: (String) -> Unit,
	onDismiss: () -> Unit
) {
	val context = LocalContext.current
	// null = 清单还在加载（读取全部应用名与图标要几百毫秒，放后台线程）
	var apps by remember { mutableStateOf<List<InstalledApps.AppEntry>?>(null) }
	var keyword by remember { mutableStateOf("") }

	LaunchedEffect(Unit) {
		apps = withContext(Dispatchers.IO) { InstalledApps.listLaunchable(context) }
	}
	val filtered = remember(apps, keyword) {
		val all = apps ?: emptyList()
		if (keyword.isBlank()) {
			all
		} else {
			all.filter { it.label.contains(keyword, ignoreCase = true) || it.packageName.contains(keyword, true) }
		}
	}

	AlertDialog(
		onDismissRequest = onDismiss,
		title = { Text(stringResource(R.string.routine_pick_app_title)) },
		text = {
			Column(modifier = Modifier.fillMaxWidth()) {
				OutlinedTextField(
					value = keyword,
					onValueChange = { keyword = it },
					label = { Text(stringResource(R.string.routine_pick_app_search)) },
					singleLine = true,
					modifier = Modifier.fillMaxWidth()
				)
				Spacer(modifier = Modifier.height(8.dp))
				when {
					// 清单未就绪或没有任何可选项时给一句说明，不留空白
					apps == null -> Text(
						text = stringResource(R.string.routine_pick_app_loading),
						style = MaterialTheme.typography.bodySmall,
						color = MaterialTheme.colorScheme.onSurfaceVariant
					)
					filtered.isEmpty() -> Text(
						text = stringResource(R.string.routine_pick_app_empty),
						style = MaterialTheme.typography.bodySmall,
						color = MaterialTheme.colorScheme.onSurfaceVariant
					)
					else -> LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
						items(filtered, key = { it.packageName }) { app ->
							AppPickerRow(app = app, selected = app.packageName == currentPackage) {
								onPick(app.packageName)
							}
						}
					}
				}
			}
		},
		confirmButton = {},
		dismissButton = {
			TextButton(onClick = onDismiss) {
				Text(stringResource(R.string.action_cancel))
			}
		}
	)
}

// 清单里的一行：图标 + 应用名（小字包名），当前已选的加对勾标记
@Composable
private fun AppPickerRow(app: InstalledApps.AppEntry, selected: Boolean, onClick: () -> Unit) {
	// 图标转位图只做一次（按包名缓存于组合）
	val icon = remember(app.packageName) {
		app.icon.toBitmap(96, 96).asImageBitmap()
	}
	Row(
		modifier = Modifier.fillMaxWidth()
			.clickable(onClick = onClick)
			.padding(horizontal = 4.dp, vertical = 10.dp),
		verticalAlignment = Alignment.CenterVertically
	) {
		Image(bitmap = icon, contentDescription = null, modifier = Modifier.size(40.dp))
		Spacer(modifier = Modifier.width(12.dp))
		Column(modifier = Modifier.weight(1f)) {
			Text(text = app.label, style = MaterialTheme.typography.bodyLarge)
			Text(
				text = app.packageName,
				style = MaterialTheme.typography.bodySmall,
				color = MaterialTheme.colorScheme.onSurfaceVariant
			)
		}
		if (selected) {
			Text(
				text = stringResource(R.string.routine_pick_app_selected),
				style = MaterialTheme.typography.labelMedium,
				color = MaterialTheme.colorScheme.primary
			)
		}
	}
}
