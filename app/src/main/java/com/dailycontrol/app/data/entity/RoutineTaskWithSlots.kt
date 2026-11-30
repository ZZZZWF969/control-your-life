package com.dailycontrol.app.data.entity

import androidx.room.Embedded
import androidx.room.Relation

// 任务 + 它的全部提醒时刻：今日页与设置页一次查询拿齐（分开查会闪烁）
data class RoutineTaskWithSlots(
	@Embedded val task: RoutineTask,
	@Relation(parentColumn = "id", entityColumn = "taskId")
	val slots: List<RoutineSlot>
)

// 提醒时刻 + 所属任务：闹钟到点时反查——发通知要任务名与跳转应用，续排要时刻规则
data class RoutineSlotWithTask(
	@Embedded val slot: RoutineSlot,
	@Relation(parentColumn = "taskId", entityColumn = "id")
	val task: RoutineTask
)
