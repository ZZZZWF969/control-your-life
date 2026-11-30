package com.dailycontrol.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dailycontrol.app.R
import com.dailycontrol.app.data.db.DailyControlDatabase
import com.dailycontrol.app.data.entity.RoutineTask
import com.dailycontrol.app.data.entity.RoutineTaskWithSlots
import com.dailycontrol.app.util.InstalledApps
import com.dailycontrol.app.util.TimeUtil

// 新建任务的标记值（与真实 id 不可能冲突：id 从 1 起自增）
private const val NEW_TASK = -1L

// 设置子页·每日固定任务（0.5.0）：任务列表 + 编辑器。两者都是页内状态切换（与设置页其余子页同模式，
// 不新增导航路由）；编辑器里按返回键先回列表——它的 BackHandler 比设置页自己的更晚注册，优先接管
@Composable
internal fun RoutineSection(onExit: () -> Unit) {
	// null = 任务列表；NEW_TASK = 新建；其余 = 编辑对应 id 的任务
	var editing by remember { mutableStateOf<Long?>(null) }
	BackHandler(enabled = editing != null) { editing = null }

	val current = editing
	if (current == null) {
		RoutineTaskList(onEdit = { editing = it }, onAdd = { editing = NEW_TASK }, onExit = onExit)
	} else {
		RoutineEditor(
			taskId = if (current == NEW_TASK) null else current,
			onDone = { editing = null }
		)
	}
}

// 任务列表：每行任务名 + 规则摘要，点击进入编辑；底部「添加任务」
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RoutineTaskList(onEdit: (Long) -> Unit, onAdd: () -> Unit, onExit: () -> Unit) {
	val context = LocalContext.current
	val db = remember { DailyControlDatabase.get(context) }
	val tasks by remember {
		db.routineDao().observeTasksWithSlots()
	}.collectAsStateWithLifecycle(initialValue = emptyList())
	// 与今日页同一排序：按最早的提醒时刻，没有时刻的排最后
	val sorted = remember(tasks) {
		tasks.sortedBy { it.slots.minOfOrNull { slot -> slot.remindMinute } ?: Int.MAX_VALUE }
	}

	SettingsSubPage(title = stringResource(R.string.settings_section_routine), onBack = onExit) {
		Text(
			text = stringResource(R.string.routine_settings_hint),
			style = MaterialTheme.typography.bodySmall,
			color = MaterialTheme.colorScheme.onSurfaceVariant
		)
		sorted.forEach { entry ->
			Card(onClick = { onEdit(entry.task.id) }, modifier = Modifier.fillMaxWidth()) {
				Row(
					modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
					verticalAlignment = Alignment.CenterVertically
				) {
					Column(modifier = Modifier.weight(1f)) {
						Text(text = entry.task.title, style = MaterialTheme.typography.titleSmall)
						Text(
							text = routineSummary(entry),
							style = MaterialTheme.typography.bodySmall,
							color = MaterialTheme.colorScheme.onSurfaceVariant
						)
					}
					// 「可进入编辑」的通用视觉暗示（与记录卡片一致）
					Icon(
						imageVector = Icons.Filled.KeyboardArrowRight,
						contentDescription = null,
						tint = MaterialTheme.colorScheme.onSurfaceVariant
					)
				}
			}
		}
		Button(onClick = onAdd, modifier = Modifier.fillMaxWidth()) {
			Icon(imageVector = Icons.Filled.AddCircle, contentDescription = null)
			Spacer(modifier = Modifier.width(8.dp))
			Text(stringResource(R.string.routine_add_task))
		}
	}
}

// 规则摘要：各时刻用顿号相连（如「08:30、20:30」），配了跳转应用、自动记录再各接一段
@Composable
private fun routineSummary(entry: RoutineTaskWithSlots): String {
	val times = entry.slots
		.sortedBy { it.remindMinute }
		.joinToString("、") { TimeUtil.formatMinuteOfDay(it.remindMinute) }
		.ifBlank { stringResource(R.string.routine_summary_no_slot) }
	val parts = mutableListOf(times)
	entry.task.targetPackage?.let { packageName ->
		val appName = InstalledApps.labelOf(LocalContext.current, packageName)
		parts += stringResource(R.string.routine_summary_jump, appName ?: packageName)
	}
	if (entry.task.linkKind != RoutineTask.LINK_NONE) {
		parts += stringResource(R.string.routine_summary_link)
	}
	return parts.joinToString(" · ")
}
