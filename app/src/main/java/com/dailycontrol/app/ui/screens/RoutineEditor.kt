package com.dailycontrol.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.dailycontrol.app.R
import com.dailycontrol.app.data.db.DailyControlDatabase
import com.dailycontrol.app.data.entity.RoutineSlot
import com.dailycontrol.app.data.entity.RoutineTaskWithSlots
import com.dailycontrol.app.ui.RoutineActions
import com.dailycontrol.app.ui.components.AppPickerDialog
import com.dailycontrol.app.ui.components.ConfirmDialog
import com.dailycontrol.app.ui.components.TimePickerDialog
import com.dailycontrol.app.util.InstalledApps
import com.dailycontrol.app.util.TimeUtil
import kotlinx.coroutines.launch
import java.time.LocalTime

// 编辑器里一个提醒时刻的草稿（保存前只存在于界面状态）
private data class SlotDraft(
	val id: Long = 0, // 0 = 本次新增的时刻
	val mode: String = RoutineSlot.MODE_ONCE,
	val minute: Int = 8 * 60, // 提醒时刻（当日分钟数）；循环模式为起点
	val intervalMinutes: Int = 90,
	val endMinute: Int = 23 * 60
)

// 循环间隔的下限：再短就成了骚扰
private const val MIN_INTERVAL_MINUTES = 15

// 每日固定任务编辑器（0.5.0）：任务名、提醒时刻（可多个，各自选「只提醒一次」或「循环到确认」）、跳转应用。
// 保存走 RoutineActions.saveTask（落库 + 重排闹钟）；编辑模式可删除任务（二次确认）
@Composable
internal fun RoutineEditor(taskId: Long?, onDone: () -> Unit) {
	val context = LocalContext.current
	val scope = rememberCoroutineScope()
	val db = remember { DailyControlDatabase.get(context) }

	var title by remember { mutableStateOf("") }
	var targetPackage by remember { mutableStateOf<String?>(null) }
	var slots by remember { mutableStateOf(listOf(SlotDraft())) }
	var titleError by remember { mutableStateOf(false) }
	// 时刻规则的整体校验提示（名称错误单独显示在输入框下）
	var slotsError by remember { mutableStateOf(false) }
	// 正在选时间的时刻：first = 时刻下标，second = true 表示选的是循环的截止时刻
	var picking by remember { mutableStateOf<Pair<Int, Boolean>?>(null) }
	var showAppPicker by remember { mutableStateOf(false) }
	var confirmingDelete by remember { mutableStateOf(false) }
	// 编辑模式：载入完成前不画表单，避免先用空表单闪一下
	var loadedEntry by remember { mutableStateOf<RoutineTaskWithSlots?>(null) }
	var loaded by remember { mutableStateOf(taskId == null) }

	// 编辑已有任务：把它的名称、跳转应用与时刻载入为草稿（只载一次）
	LaunchedEffect(taskId) {
		if (taskId != null) {
			db.routineDao().getTaskWithSlots(taskId)?.let { entry ->
				title = entry.task.title
				targetPackage = entry.task.targetPackage
				slots = entry.slots
					.sortedWith(compareBy({ it.remindMinute }, { it.id }))
					.map { slot ->
						SlotDraft(slot.id, slot.remindMode, slot.remindMinute, slot.loopIntervalMinutes, slot.loopEndMinute)
					}
				loadedEntry = entry
			}
			loaded = true
		}
	}
	if (!loaded) {
		return
	}

	// 改写某个时刻草稿的快捷方式：按下标取旧值、用 transform 生成新值
	fun updateSlot(index: Int, transform: (SlotDraft) -> SlotDraft) {
		slots = slots.toMutableList().also { it[index] = transform(it[index]) }
	}

	SettingsSubPage(
		title = stringResource(if (taskId == null) R.string.routine_new_task else R.string.routine_edit_task),
		onBack = onDone
	) {
		OutlinedTextField(
			value = title,
			onValueChange = {
				title = it
				if (it.isNotBlank()) {
					titleError = false
				}
			},
			label = { Text(stringResource(R.string.routine_field_title)) },
			supportingText = { if (titleError) Text(stringResource(R.string.routine_error_title)) },
			isError = titleError,
			singleLine = true,
			modifier = Modifier.fillMaxWidth()
		)

		Text(text = stringResource(R.string.routine_section_slots), style = MaterialTheme.typography.titleSmall)
		slots.forEachIndexed { index, draft ->
			SlotDraftCard(
				draft = draft,
				canRemove = slots.size > 1,
				onPickTime = { picking = index to false },
				onPickEnd = { picking = index to true },
				onRemove = { slots = slots.toMutableList().also { it.removeAt(index) } },
				onChange = { transform -> updateSlot(index, transform) }
			)
		}
		OutlinedButton(
			onClick = { slots = slots + SlotDraft() },
			modifier = Modifier.fillMaxWidth()
		) {
			Text(stringResource(R.string.routine_add_slot))
		}
		if (slotsError) {
			Text(
				text = stringResource(R.string.routine_error_slots),
				style = MaterialTheme.typography.bodySmall,
				color = MaterialTheme.colorScheme.error
			)
		}

		// 跳转应用（可选）：从手机已装应用里选，不手填包名
		Text(text = stringResource(R.string.routine_jump_app), style = MaterialTheme.typography.titleSmall)
		Row(
			verticalAlignment = Alignment.CenterVertically,
			horizontalArrangement = Arrangement.spacedBy(8.dp)
		) {
			// 应用已卸载时退回显示包名，至少让用户知道这里配过东西（查应用名是跨进程调用，按包名缓存）
			val appName = remember(targetPackage) {
				targetPackage?.let { InstalledApps.labelOf(context, it) } ?: targetPackage
			}
			OutlinedButton(onClick = { showAppPicker = true }, modifier = Modifier.weight(1f)) {
				Text(
					text = if (appName != null) {
						appName
					} else {
						stringResource(R.string.routine_jump_app_none)
					}
				)
			}
			if (targetPackage != null) {
				TextButton(onClick = { targetPackage = null }) {
					Text(stringResource(R.string.routine_jump_app_clear))
				}
			}
		}

		Button(
			onClick = {
				// 校验：名称非空；至少一个时刻；循环的截止晚于开始且间隔不小于下限
				titleError = title.isBlank()
				val loopInvalid = slots.any {
					it.mode == RoutineSlot.MODE_LOOP &&
						(it.endMinute <= it.minute || it.intervalMinutes < MIN_INTERVAL_MINUTES)
				}
				slotsError = slots.isEmpty() || loopInvalid
				if (!titleError && !slotsError) {
					scope.launch {
						RoutineActions.saveTask(
							context = context,
							taskId = taskId ?: 0L,
							title = title,
							targetPackage = targetPackage,
							slots = slots.map { it.toSlot() }
						)
						onDone()
					}
				}
			},
			modifier = Modifier.fillMaxWidth()
		) {
			Text(stringResource(R.string.action_save))
		}

		// 编辑模式才有删除；红色弱化样式 + 二次确认（删除是低频危险操作）
		if (taskId != null) {
			TextButton(
				onClick = { confirmingDelete = true },
				modifier = Modifier.fillMaxWidth()
			) {
				Text(
					text = stringResource(R.string.routine_delete_task),
					color = MaterialTheme.colorScheme.error
				)
			}
		}
	}

	if (confirmingDelete) {
		ConfirmDialog(
			title = stringResource(R.string.routine_delete_confirm_title),
			text = stringResource(R.string.routine_delete_confirm_text, title),
			onConfirm = {
				confirmingDelete = false
				val entry = loadedEntry
				if (entry != null) {
					scope.launch {
						RoutineActions.deleteTask(context, entry.task, entry.slots)
						onDone()
					}
				} else {
					onDone()
				}
			},
			onDismiss = { confirmingDelete = false }
		)
	}

	if (showAppPicker) {
		AppPickerDialog(
			currentPackage = targetPackage,
			onPick = {
				targetPackage = it
				showAppPicker = false
			},
			onDismiss = { showAppPicker = false }
		)
	}

	// 时刻 / 截止时刻的时间选择弹窗
	picking?.let { (index, isEnd) ->
		val draft = slots.getOrNull(index) ?: return@let
		val minute = if (isEnd) draft.endMinute else draft.minute
		TimePickerDialog(
			initial = LocalTime.of(minute / 60, minute % 60),
			onConfirm = { time ->
				val picked = time.hour * 60 + time.minute
				updateSlot(index) { draftInList ->
					if (isEnd) draftInList.copy(endMinute = picked) else draftInList.copy(minute = picked)
				}
				picking = null
			},
			onDismiss = { picking = null }
		)
	}
}

// 草稿 → 实体（taskId 与打卡状态由保存流程填）。
// id 必须原样带回：带 id 的时刻保存时原位更新，当天的打卡状态与自动记录的关联才不会丢
private fun SlotDraft.toSlot(): RoutineSlot {
	val isLoop = mode == RoutineSlot.MODE_LOOP
	return RoutineSlot(
		id = id,
		taskId = 0L,
		remindMode = mode,
		remindMinute = minute,
		loopIntervalMinutes = if (isLoop) intervalMinutes else 0,
		loopEndMinute = if (isLoop) endMinute else 0
	)
}

// 一个提醒时刻的编辑卡：时刻按钮 + 方式分段按钮；循环模式再显示间隔与截止时刻
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SlotDraftCard(
	draft: SlotDraft,
	canRemove: Boolean,
	onPickTime: () -> Unit,
	onPickEnd: () -> Unit,
	onRemove: () -> Unit,
	onChange: ((SlotDraft) -> SlotDraft) -> Unit
) {
	Card(modifier = Modifier.fillMaxWidth()) {
		Column(
			modifier = Modifier.fillMaxWidth().padding(12.dp),
			verticalArrangement = Arrangement.spacedBy(8.dp)
		) {
			Row(verticalAlignment = Alignment.CenterVertically) {
				OutlinedButton(onClick = onPickTime, modifier = Modifier.weight(1f)) {
					Text(text = TimeUtil.formatMinuteOfDay(draft.minute))
				}
				// 至少保留一个时刻：只剩一个时不显示移除
				if (canRemove) {
					IconButton(onClick = onRemove) {
						Icon(
							imageVector = Icons.Outlined.Close,
							contentDescription = stringResource(R.string.routine_slot_remove),
							tint = MaterialTheme.colorScheme.onSurfaceVariant
						)
					}
				}
			}
			SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
				listOf(
					RoutineSlot.MODE_ONCE to R.string.routine_mode_once,
					RoutineSlot.MODE_LOOP to R.string.routine_mode_loop
				).forEachIndexed { index, (mode, labelRes) ->
					SegmentedButton(
						selected = draft.mode == mode,
						onClick = { onChange { it.copy(mode = mode) } },
						shape = SegmentedButtonDefaults.itemShape(index = index, count = 2),
						label = { Text(stringResource(labelRes)) }
					)
				}
			}
			if (draft.mode == RoutineSlot.MODE_LOOP) {
				Row(
					verticalAlignment = Alignment.CenterVertically,
					horizontalArrangement = Arrangement.spacedBy(8.dp)
				) {
					OutlinedTextField(
						// 清空输入时存 0，由保存前的校验拦下（间隔不得小于下限）
						value = draft.intervalMinutes.takeIf { it > 0 }?.toString() ?: "",
						onValueChange = { value ->
							onChange { it.copy(intervalMinutes = value.filter { ch -> ch.isDigit() }.toIntOrNull() ?: 0) }
						},
						label = { Text(stringResource(R.string.routine_loop_interval)) },
						singleLine = true,
						keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
						modifier = Modifier.weight(1f)
					)
					OutlinedButton(onClick = onPickEnd) {
						Text(text = stringResource(R.string.routine_loop_end, TimeUtil.formatMinuteOfDay(draft.endMinute)))
					}
				}
			}
		}
	}
}
