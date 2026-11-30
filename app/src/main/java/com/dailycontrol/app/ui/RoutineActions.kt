package com.dailycontrol.app.ui

import android.content.Context
import androidx.room.withTransaction
import com.dailycontrol.app.data.db.DailyControlDatabase
import com.dailycontrol.app.data.entity.RoutineSlot
import com.dailycontrol.app.data.entity.RoutineTask
import com.dailycontrol.app.notify.Notifier
import com.dailycontrol.app.schedule.ReminderReason
import com.dailycontrol.app.schedule.ReminderScheduler
import com.dailycontrol.app.schedule.RoutinePlanner

// 每日固定任务的操作编排（0.5.0）：今日页与设置页共用，把「落库 + 闹钟 + 通知」三步收在一处——
// 页面只调用这里，不各自拼事务与排程
object RoutineActions {

	// 打卡：写完成状态 → 把该时刻的提醒排到明天 → 撤下它的通知
	suspend fun markDone(context: Context, slot: RoutineSlot, doneAt: Long = System.currentTimeMillis()) {
		val updated = slot.copy(lastDoneAt = doneAt, lastLinkedRecordId = null)
		writeSlot(context, updated)
		RoutinePlanner.schedule(context, updated)
		Notifier.cancelRoutineNotification(context, updated.id)
	}

	// 取消打卡：清完成状态 → 按剩余时间重排提醒（今天的时刻已过则排到明天）→ 撤下通知
	suspend fun undoDone(context: Context, slot: RoutineSlot) {
		val updated = slot.copy(lastDoneAt = 0L, lastLinkedRecordId = null)
		writeSlot(context, updated)
		RoutinePlanner.schedule(context, updated)
		Notifier.cancelRoutineNotification(context, updated.id)
	}

	// 保存任务（新建或编辑，taskId = 0 即新建）：任务与提醒时刻同一事务落库，随后全量重排闹钟。
	// 时刻草稿带 id 的原位更新（保留当天的打卡状态），不带 id 的新建，不在草稿里的旧时刻删除。
	// 返回保存后的任务 id
	suspend fun saveTask(
		context: Context,
		taskId: Long,
		title: String,
		targetPackage: String?,
		slots: List<RoutineSlot>
	): Long {
		val db = DailyControlDatabase.get(context)
		// 被移出草稿的旧时刻：事务里删除，事务后撤掉它们的闹钟与通知
		val keptIds = slots.map { it.id }.toSet()
		val removedIds = if (taskId == 0L) {
			emptyList()
		} else {
			db.routineDao().getSlotsOfTask(taskId).map { it.id }.filter { it !in keptIds }
		}

		val savedId = db.withTransaction {
			// 注意别写成「if (...) {...} else {...}.also { }」——那会把 .also 只绑到 else 分支上
			val currentId = if (taskId == 0L) {
				db.routineDao().insertTask(
					RoutineTask(
						title = title.trim(),
						targetPackage = targetPackage,
						linkKind = RoutineTask.LINK_NONE,
						linkDietJson = null,
						linkExerciseJson = null,
						createdAt = System.currentTimeMillis()
					)
				)
			} else {
				// 只改名称与跳转应用，其余列保持库里现值
				db.routineDao().getTask(taskId)?.let { existing ->
					db.routineDao().updateTask(existing.copy(title = title.trim(), targetPackage = targetPackage))
				}
				taskId
			}
			slots.forEach { draft ->
				if (draft.id == 0L) {
					db.routineDao().insertSlot(
						draft.copy(taskId = currentId, lastDoneAt = 0L, lastLinkedRecordId = null)
					)
				} else {
					// 以库里现值为底再改规则字段：打卡状态不会被编辑器打开时的旧快照覆盖
					db.routineDao().getSlotById(draft.id)?.let { stored ->
						db.routineDao().updateSlot(
							stored.copy(
								remindMode = draft.remindMode,
								remindMinute = draft.remindMinute,
								loopIntervalMinutes = draft.loopIntervalMinutes,
								loopEndMinute = draft.loopEndMinute
							)
						)
					}
				}
			}
			removedIds.forEach { db.routineDao().deleteSlotById(it) }
			currentId
		}

		removedIds.forEach { removedId ->
			ReminderScheduler.cancel(context, ReminderReason.routineSlotCode(removedId))
			Notifier.cancelRoutineNotification(context, removedId)
		}
		RoutinePlanner.rescheduleAll(context)
		return savedId
	}

	// 删除任务：先撤掉它所有时刻的闹钟与通知，再删任务（提醒时刻由外键级联删除）。
	// 打卡时自动记入的饮食/运动记录属于用户数据，不动
	suspend fun deleteTask(context: Context, task: RoutineTask, slots: List<RoutineSlot>) {
		val db = DailyControlDatabase.get(context)
		db.withTransaction {
			db.routineDao().deleteTask(task)
		}
		slots.forEach { slot ->
			ReminderScheduler.cancel(context, ReminderReason.routineSlotCode(slot.id))
			Notifier.cancelRoutineNotification(context, slot.id)
		}
	}

	private suspend fun writeSlot(context: Context, slot: RoutineSlot) {
		val db = DailyControlDatabase.get(context)
		db.withTransaction {
			db.routineDao().updateSlot(slot)
		}
	}
}
