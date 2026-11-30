package com.dailycontrol.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.dailycontrol.app.R
import com.dailycontrol.app.data.entity.RoutineLink
import com.dailycontrol.app.data.entity.RoutineSlot
import com.dailycontrol.app.data.entity.RoutineTask
import com.dailycontrol.app.data.entity.RoutineTaskWithSlots
import com.dailycontrol.app.ui.RoutineActions
import com.dailycontrol.app.ui.components.ConfirmDialog
import com.dailycontrol.app.util.TimeUtil
import kotlinx.coroutines.launch
import java.time.LocalDate

// 今日页的每日固定任务区（0.5.0，取代背单词专用的 TodayVocabCard）：每个任务一张卡，按最早的提醒时刻排序。
// 单时刻任务 = 原背单词卡的单行样式（一句话状态 + 完成按钮 + 跳转按钮）；
// 多时刻任务 = 卡内每个时刻一行（时间 + 状态 + 按钮），跳转按钮放卡头。
// 打卡与取消走 RoutineActions（落库 + 闹钟 + 通知三步收口）；已完成的时刻变淡并可取消。
// 一条任务都没有时显示空状态，并给一个直达设置页固定任务子页的入口（onGoToRoutines）。
// 任务配了「完成时自动记录」时，打卡会顺手落一条饮食/运动记录，并用 Snackbar 点明记了什么
@Composable
fun TodayRoutineSection(
	tasksWithSlots: List<RoutineTaskWithSlots>,
	today: LocalDate,
	onGoToRoutines: () -> Unit,
	snackbarHostState: SnackbarHostState
) {
	// 没有提醒时刻的任务无处打卡，不显示；按最早时刻排序，时刻相同按创建先后
	val visible = remember(tasksWithSlots) {
		tasksWithSlots.filter { it.slots.isNotEmpty() }
			.sortedBy { it.slots.minOf { slot -> slot.remindMinute } }
	}

	Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
		Text(
			text = stringResource(R.string.today_section_routine),
			style = MaterialTheme.typography.titleMedium
		)
		if (visible.isEmpty()) {
			// 空状态：一句引导文案 + 去设置添加
			Card(modifier = Modifier.fillMaxWidth()) {
				Column(
					modifier = Modifier.fillMaxWidth().padding(16.dp),
					verticalArrangement = Arrangement.spacedBy(8.dp)
				) {
					Text(
						text = stringResource(R.string.today_routine_empty),
						style = MaterialTheme.typography.bodyMedium,
						color = MaterialTheme.colorScheme.onSurfaceVariant
					)
					TextButton(onClick = onGoToRoutines) {
						Text(stringResource(R.string.today_routine_add))
					}
				}
			}
		}
		visible.forEach { entry ->
			RoutineTaskCard(entry, today, snackbarHostState)
		}
	}
}

// 单个任务的卡：按提醒时刻数量决定单行样式还是多行样式
@Composable
private fun RoutineTaskCard(entry: RoutineTaskWithSlots, today: LocalDate, snackbarHostState: SnackbarHostState) {
	val context = LocalContext.current
	val task = entry.task
	val slots = remember(entry) {
		entry.slots.sortedWith(compareBy({ it.remindMinute }, { it.id }))
	}
	// 跳转按钮：配了包名且设备上存在该应用时才显示
	val jumpIntent = remember(task.targetPackage) {
		task.targetPackage?.let { context.packageManager.getLaunchIntentForPackage(it) }
	}

	Card(modifier = Modifier.fillMaxWidth()) {
		if (slots.size == 1) {
			// 单时刻：保持原背单词卡的单行样式
			Row(
				modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
				horizontalArrangement = Arrangement.spacedBy(8.dp),
				verticalAlignment = Alignment.CenterVertically
			) {
				RoutineStatusText(
					title = task.title,
					done = slots.first().isDoneOn(today),
					modifier = Modifier.weight(1f)
				)
				SlotAction(task, slots.first(), today, snackbarHostState)
				JumpButton(task.title, jumpIntent)
			}
		} else {
			// 多时刻：卡头放任务名与跳转按钮，卡内每个时刻一行
			Column(
				modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
				verticalArrangement = Arrangement.spacedBy(8.dp)
			) {
				Row(verticalAlignment = Alignment.CenterVertically) {
					Text(
						text = task.title,
						style = MaterialTheme.typography.titleSmall,
						modifier = Modifier.weight(1f)
					)
					JumpButton(task.title, jumpIntent)
				}
				slots.forEach { slot ->
					Row(
						verticalAlignment = Alignment.CenterVertically,
						horizontalArrangement = Arrangement.spacedBy(8.dp)
					) {
					SlotStatusText(slot, today, Modifier.weight(1f))
					SlotAction(task, slot, today, snackbarHostState)
				}
				}
			}
		}
	}
}

// 单时刻任务的一句话状态：今天还没{任务名} / 今天已{任务名} ✓（与原背单词卡文案一致）；已完成调浅
@Composable
private fun RoutineStatusText(title: String, done: Boolean, modifier: Modifier) {
	Text(
		text = stringResource(if (done) R.string.routine_status_done else R.string.routine_status_undone, title),
		style = MaterialTheme.typography.titleSmall,
		color = if (done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
		modifier = modifier
	)
}

// 多时刻任务里某一时刻的状态：时刻 + 还没完成 / 已完成 ✓；已完成调浅
@Composable
private fun SlotStatusText(slot: RoutineSlot, today: LocalDate, modifier: Modifier) {
	val done = slot.isDoneOn(today)
	Text(
		text = TimeUtil.formatMinuteOfDay(slot.remindMinute) + "  " +
			stringResource(if (done) R.string.routine_slot_done else R.string.routine_slot_undone),
		style = MaterialTheme.typography.bodyMedium,
		color = if (done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
		modifier = modifier
	)
}

// 某时刻的操作：未完成显示「已完成」；已完成显示「取消完成」（二次确认——可能连带删除自动记录）
@Composable
private fun SlotAction(
	task: RoutineTask,
	slot: RoutineSlot,
	today: LocalDate,
	snackbarHostState: SnackbarHostState
) {
	val context = LocalContext.current
	val scope = rememberCoroutineScope()
	var confirmingUndo by remember { mutableStateOf(false) }

	if (!slot.isDoneOn(today)) {
		Button(onClick = {
			scope.launch {
				// 任务配了自动记录时，这一下会顺手落一条饮食/运动记录；提示里点明记了什么
				val link = RoutineActions.markDone(context, task, slot)
				if (link !is RoutineLink.None) {
					snackbarHostState.showSnackbar(
						context.getString(R.string.routine_done_with_record, linkedName(link))
					)
				}
			}
		}) {
			Text(stringResource(R.string.routine_action_done))
		}
	} else {
		TextButton(onClick = { confirmingUndo = true }) {
			Text(stringResource(R.string.routine_action_undo))
		}
	}
	if (confirmingUndo) {
		ConfirmDialog(
			title = stringResource(R.string.routine_undo_confirm_title),
			text = stringResource(
				if (slot.lastLinkedRecordId != null) R.string.routine_undo_text_linked else R.string.routine_undo_text
			),
			onConfirm = {
				confirmingUndo = false
				scope.launch { RoutineActions.undoDone(context, task, slot) }
			},
			onDismiss = { confirmingUndo = false }
		)
	}
}

// 自动记录的名称（提示用）：饮食取食物名，运动取类型
private fun linkedName(link: RoutineLink): String {
	return when (link) {
		is RoutineLink.None -> ""
		is RoutineLink.Diet -> link.record.foodText
		is RoutineLink.Exercise -> link.record.typeText
	}
}

// 跳转按钮「去{任务名}」：没配跳转应用或该应用已卸载时不显示
@Composable
private fun JumpButton(title: String, jumpIntent: android.content.Intent?) {
	if (jumpIntent != null) {
		val context = LocalContext.current
		OutlinedButton(onClick = { context.startActivity(jumpIntent) }) {
			Text(stringResource(R.string.routine_action_go, title))
		}
	}
}
