package com.dailycontrol.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.dailycontrol.app.R
import com.dailycontrol.app.data.entity.ExerciseRecord
import com.dailycontrol.app.ui.components.ConfirmDialog
import com.dailycontrol.app.ui.components.TimePickerDialog
import com.dailycontrol.app.util.TimeUtil
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

// 常见运动类型快选项；「其他」时展开自定义输入
private val quickTypes = listOf(
	R.string.ex_type_run,
	R.string.ex_type_ride,
	R.string.ex_type_strength,
	R.string.ex_type_ball,
	R.string.ex_type_other
)

// 运动录入/编辑表单（底部弹层）：initialRecord 非空即为编辑模式，date 为所属日期
// 校验规则：结束时间必须晚于开始时间（本阶段运动按开始时间归日，不支持跨天时段）
// onDelete：编辑模式下的删除入口（二次确认在表单内完成，2026-10-19 批次2）
// templateMode（0.5.0）：模板模式——给固定任务的「打卡时自动记录」设置记录内容，起止时间换成「时长」，
// 保存回调给出的记录 startAt = 0、endAt = 时长（时间在打卡那一刻才定）
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ExerciseEntrySheet(
	initialRecord: ExerciseRecord?,
	date: LocalDate,
	templateMode: Boolean = false,
	onDismiss: () -> Unit,
	onSave: (ExerciseRecord) -> Unit,
	onDelete: (() -> Unit)? = null
) {
	val isEditing = initialRecord != null
	val zone = ZoneId.systemDefault()
	// 默认时段：过去半小时到现在，多数场景下无需改动
	val defaultEnd = LocalTime.now().truncatedTo(ChronoUnit.MINUTES)
	val defaultStart = defaultEnd.minusMinutes(30)

	var typeText by remember { mutableStateOf(initialRecord?.typeText ?: "") }
	var customTypeText by remember { mutableStateOf("") }
	var startTime by remember {
		mutableStateOf(
			initialRecord?.startAt?.let { java.time.Instant.ofEpochMilli(it).atZone(zone).toLocalTime() } ?: defaultStart
		)
	}
	var endTime by remember {
		mutableStateOf(
			initialRecord?.endAt?.let { java.time.Instant.ofEpochMilli(it).atZone(zone).toLocalTime() } ?: defaultEnd
		)
	}
	var editingStart by remember { mutableStateOf(false) }
	var editingEnd by remember { mutableStateOf(false) }
	var timeError by remember { mutableStateOf(false) }
	// 模板模式的时长（分钟）：从模板记录的起止时间差还原，没有则默认 30 分钟
	var durationMinutes by remember {
		mutableStateOf(
			initialRecord?.let { ((it.endAt - it.startAt) / 60_000L).toInt() }?.takeIf { it > 0 } ?: 30
		)
	}
	var durationError by remember { mutableStateOf(false) }
	var intensityText by remember { mutableStateOf(initialRecord?.intensityText ?: "") }
	var totalText by remember { mutableStateOf(initialRecord?.totalText ?: "") }

	// 「其他」的标签文本提前取好：点击回调里不能调用 stringResource
	val otherLabel = stringResource(R.string.ex_type_other)

	// 选了「其他」且未直接填过类型时，显示自定义输入框
	val isOther = typeText == otherLabel

	ModalBottomSheet(onDismissRequest = onDismiss) {
		Column(
			modifier = Modifier.fillMaxWidth()
				.imePadding()
				.verticalScroll(rememberScrollState())
				.padding(horizontal = 24.dp)
				.padding(bottom = 32.dp),
			verticalArrangement = Arrangement.spacedBy(12.dp)
		) {
			Text(
				// 模板模式（固定任务的自动记录）：标题说明这是在设置模板，不是在记一笔
				text = stringResource(
					when {
						templateMode -> R.string.routine_link_exercise_title
						isEditing -> R.string.ex_edit
						else -> R.string.ex_new
					}
				),
				style = MaterialTheme.typography.titleLarge
			)

			Text(text = stringResource(R.string.ex_field_type), style = MaterialTheme.typography.titleSmall)
			FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
				quickTypes.forEach { res ->
					val label = stringResource(res)
					FilterChip(
						selected = typeText == label,
						onClick = {
							typeText = label
							if (label != otherLabel) {
								customTypeText = ""
							}
						},
						label = { Text(label) }
					)
				}
			}
			if (isOther) {
				OutlinedTextField(
					value = customTypeText,
					onValueChange = { customTypeText = it },
					label = { Text(stringResource(R.string.ex_field_custom_type)) },
					singleLine = true,
					modifier = Modifier.fillMaxWidth()
				)
			}

			if (templateMode) {
				// 模板模式只问「运动多久」：起止时间在打卡那一刻才定（结束 = 打卡时刻，开始往前推时长）
				OutlinedTextField(
					// 清空输入时存 0，由保存前的校验拦下
					value = durationMinutes.takeIf { it > 0 }?.toString() ?: "",
					onValueChange = { value ->
						durationMinutes = value.filter { it.isDigit() }.toIntOrNull() ?: 0
						if (durationMinutes >= 1) {
							durationError = false
						}
					},
					label = { Text(stringResource(R.string.routine_link_exercise_duration)) },
					supportingText = { if (durationError) Text(stringResource(R.string.routine_link_exercise_duration_error)) },
					isError = durationError,
					singleLine = true,
					keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
					modifier = Modifier.fillMaxWidth()
				)
			} else {
				OutlinedButton(
					onClick = { editingStart = true },
					modifier = Modifier.fillMaxWidth()
				) {
					Text(
						text = stringResource(R.string.ex_field_start) + "  " +
							startTime.format(DateTimeFormatter.ofPattern("HH:mm"))
					)
				}
				OutlinedButton(
					onClick = { editingEnd = true },
					modifier = Modifier.fillMaxWidth()
				) {
					Text(
						text = stringResource(R.string.ex_field_end) + "  " +
							endTime.format(DateTimeFormatter.ofPattern("HH:mm"))
					)
				}
				if (timeError) {
					Text(
						text = stringResource(R.string.ex_time_error),
						style = MaterialTheme.typography.bodySmall,
						color = MaterialTheme.colorScheme.error
					)
				}
				// 时长自动计算展示
				Text(
					text = stringResource(R.string.ex_duration) + "  " +
						Duration.between(startTime, endTime).toMinutes() + stringResource(R.string.ex_duration_unit),
					style = MaterialTheme.typography.bodyMedium,
					color = MaterialTheme.colorScheme.onSurfaceVariant
				)
			}

			Text(text = stringResource(R.string.ex_field_intensity), style = MaterialTheme.typography.titleSmall)
			FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
				listOf(R.string.intensity_low, R.string.intensity_mid, R.string.intensity_high).forEach { res ->
					val label = stringResource(res)
					FilterChip(
						selected = intensityText == label,
						onClick = { intensityText = label },
						label = { Text(label) }
					)
				}
			}

			OutlinedTextField(
				value = totalText,
				onValueChange = { totalText = it },
				label = { Text(stringResource(R.string.ex_field_total)) },
				supportingText = { Text(stringResource(R.string.ex_field_total_hint)) },
				singleLine = true,
				modifier = Modifier.fillMaxWidth()
			)

			// 编辑模式才有删除；红色弱化样式 + 二次确认（删除是低频危险操作）
			if (isEditing && onDelete != null) {
				var confirmingDelete by remember { mutableStateOf(false) }
				TextButton(
					onClick = { confirmingDelete = true },
					modifier = Modifier.fillMaxWidth()
				) {
					Text(
						text = stringResource(R.string.action_delete_record),
						color = MaterialTheme.colorScheme.error
					)
				}
				if (confirmingDelete) {
					ConfirmDialog(
						title = stringResource(R.string.confirm_delete_ex_title),
						text = stringResource(R.string.confirm_delete_ex_text),
						onConfirm = {
							confirmingDelete = false
							onDelete()
						},
						onDismiss = { confirmingDelete = false }
					)
				}
			}

			Button(
				onClick = {
					// 校验：模板模式要求时长不少于 1 分钟；普通模式要求结束晚于开始
					if (templateMode && durationMinutes < 1) {
						durationError = true
					} else if (!templateMode && !endTime.isAfter(startTime)) {
						timeError = true
					} else {
						onSave(
							ExerciseRecord(
								id = initialRecord?.id ?: 0L,
								typeText = (if (isOther) customTypeText.trim() else typeText).ifBlank { typeText },
								intensityText = intensityText,
								totalText = totalText.trim(),
								// 模板不存具体时间：startAt = 0、endAt = 时长；打卡时再换算成真实起止
								startAt = if (templateMode) 0L else TimeUtil.combineToMillis(date, startTime),
								endAt = if (templateMode) durationMinutes * 60_000L else TimeUtil.combineToMillis(date, endTime),
								recordedAt = if (templateMode) 0L else initialRecord?.recordedAt ?: System.currentTimeMillis()
							)
						)
					}
				},
				modifier = Modifier.fillMaxWidth()
			) {
				Text(stringResource(R.string.action_save))
			}
		}
	}

	if (editingStart) {
		TimePickerDialog(
			initial = startTime,
			onConfirm = {
				startTime = it
				editingStart = false
				timeError = false
			},
			onDismiss = { editingStart = false }
		)
	}
	if (editingEnd) {
		TimePickerDialog(
			initial = endTime,
			onConfirm = {
				endTime = it
				editingEnd = false
				timeError = false
			},
			onDismiss = { editingEnd = false }
		)
	}
}
